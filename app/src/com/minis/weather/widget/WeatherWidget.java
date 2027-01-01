package com.minis.weather.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.RemoteViews;

import com.minis.weather.MainActivity;
import com.minis.weather.R;
import com.minis.weather.SettingsActivity;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Models;
import com.minis.weather.data.Store;
import com.minis.weather.data.Wmo;
import com.minis.weather.notify.Schedule;
import com.minis.weather.theme.AlertColors;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;

/**
 * Виджет Minis Weather — порт плоского виджета SysLine (DESIGN.md 4.8).
 * Геометрия: minHeight 56dp, padding 8/2/2/2, 15sp, maxLines 2.
 */
public class WeatherWidget extends AppWidgetProvider {

    public static final String ACTION_REFRESH = "com.minis.weather.action.WIDGET_REFRESH";
    public static final String ACTION_TAP = "com.minis.weather.action.WIDGET_TAP";

    /** Один фоновый поток на все обновления виджета (сеть только вне главного потока). */
    private static final java.util.concurrent.Executor BG =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    /** Бюджет ожидания сети в goAsync() (ниже 10-секундного лимита BroadcastReceiver ANR). */
    private static final long GO_ASYNC_BUDGET_MS = 7000L;

    /**
     * Параллельная загрузка прогноза/алертов/AQHI в App.pool() с жёстким лимитом ожидания,
     * чтобы goAsync() не переходил 10-секундный порог ANR на медленной сети.
     */
    private static void fetchAndUpdateBounded(final Context app, final Store store,
                                              final Models.City city,
                                              final boolean needForce,
                                              final boolean forceExtra,
                                              final boolean checkRain) {
        final boolean doRain = checkRain && store.rainEnabled();
        final java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(doRain ? 4 : 3);
        final java.util.concurrent.atomic.AtomicReference<Models.Forecast> rf =
                new java.util.concurrent.atomic.AtomicReference<Models.Forecast>();
        final java.util.concurrent.atomic.AtomicReference<Models.Alerts> ra =
                new java.util.concurrent.atomic.AtomicReference<Models.Alerts>();
        final java.util.concurrent.atomic.AtomicReference<Models.Aqhi> rq =
                new java.util.concurrent.atomic.AtomicReference<Models.Aqhi>();
        com.minis.weather.App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    rf.set(Fetchers.forecast(store, city, needForce));
                } catch (RuntimeException ignored) {
                } finally {
                    latch.countDown();
                }
            }
        });
        com.minis.weather.App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    ra.set(Fetchers.alerts(store, city, forceExtra));
                } catch (RuntimeException ignored) {
                } finally {
                    latch.countDown();
                }
            }
        });
        com.minis.weather.App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    rq.set(Fetchers.aqhi(store, city, forceExtra));
                } catch (RuntimeException ignored) {
                } finally {
                    latch.countDown();
                }
            }
        });
        if (doRain) {
            // Выполняем до возврата из fetchAndUpdateBounded (и до pr.finish()),
            // чтобы Android не заморозил процесс до завершения сетевого запроса minutely_15.
            com.minis.weather.App.pool().execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        com.minis.weather.notify.RainNotifier.check(app, store, city, false);
                    } catch (RuntimeException ignored) {
                    } finally {
                        latch.countDown();
                    }
                }
            });
        }
        try {
            latch.await(GO_ASYNC_BUDGET_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        Models.Forecast f = rf.get();
        if (f == null) f = Fetchers.forecastCached(store, city);
        Models.Alerts a = ra.get();
        if (a == null) a = Fetchers.alertsCached(store, city);
        Models.Aqhi aq = rq.get();
        if (aq == null) aq = Fetchers.aqhiCached(store, city);
        updateAll(app, f, a, aq);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        final Context app = ctx.getApplicationContext();
        final Store store = new Store(app);
        final Models.City city = store.activeCity();
        // 1) сразу рисуем из кэша — сеть в главном потоке запрещена (NetworkOnMainThreadException)
        Models.Forecast fc = Fetchers.forecastCached(store, city);
        Models.Alerts ac = Fetchers.alertsCached(store, city);
        Models.Aqhi qc = Fetchers.aqhiCached(store, city);
        for (int id : ids) render(app, mgr, id, fc, ac, qc);
        // сверка шрифта с лончером при каждом обновлении виджета
        AppFont.syncAsync(app, new AppFont.SyncDone() {
            @Override
            public void onSynced(boolean changed) {
                if (changed) updateAll(app);
            }
        });
        Schedule.sync(app);
        // 2) фоновая загрузка через goAsync(): результат применяется тем же updateAll.
        // 1.0.8: если кэш пуст или испорчен (нет current/NaN) — тянем С ПРИНУДИТЕЛЬНЫМ
        // обновлением, иначе виджет навсегда оставался бы с прочерком «—».
        final PendingResult pr = goAsync();
        final boolean needForce = !WidgetRender.isUsable(fc);
        BG.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    fetchAndUpdateBounded(app, store, city, needForce, false, true);
                } catch (RuntimeException e) {
                    android.util.Log.w("MinisWeather", "widget update: " + e);
                } finally {
                    pr.finish();
                }
            }
        });
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String act = intent == null ? null : intent.getAction();
        if (ACTION_TAP.equals(act)) {
            // одиночный тап идёт напрямую через PendingIntent.getActivity (см. render);
            // сюда попадаем только от старых виджетов, оставшихся с прошлой установки
            Intent m = new Intent(ctx.getApplicationContext(), MainActivity.class);
            // 1.0.14: тот же набор флагов, что и в PendingIntent тапа — всегда главный экран
            m.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ctx.getApplicationContext().startActivity(m);
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(act)
                || "android.intent.action.QUICKBOOT_POWERON".equals(act)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)) {
            // 1.0.8: после перезагрузки и после обновления/переустановки приложения
            // виджет не должен висеть с прочерком — перерисовываем из кэша и обновляем.
            final Context app = ctx.getApplicationContext();
            updateAll(app);
            Schedule.sync(app);
            final PendingResult pr = goAsync();
            BG.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Store store = new Store(app);
                        Models.City city = store.activeCity();
                        fetchAndUpdateBounded(app, store, city, true, false, false);
                    } catch (RuntimeException e) {
                        android.util.Log.w("MinisWeather", "widget boot/replace: " + e);
                    } finally {
                        pr.finish();
                    }
                }
            });
            return;
        }
        if (ACTION_REFRESH.equals(act)) {
            final Context app = ctx.getApplicationContext();
            final PendingResult pr = goAsync();
            BG.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Store store = new Store(app);
                        Models.City city = store.activeCity();
                        fetchAndUpdateBounded(app, store, city, true, true, true);
                    } catch (RuntimeException e) {
                        android.util.Log.w("MinisWeather", "widget refresh: " + e);
                    } finally {
                        pr.finish();
                    }
                }
            });
            return;
        }
        super.onReceive(ctx, intent);
    }

    /** Ширина/высота виджета изменилась — перерисовываем (текст в Bitmap зависит от ширины). */
    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(ctx, mgr, id, newOptions);
        try {
            Context app = ctx.getApplicationContext();
            Store store = new Store(app);
            Models.City city = store.activeCity();
            Models.Forecast f = Fetchers.forecastCached(store, city);
            Models.Alerts a = Fetchers.alertsCached(store, city);
            Models.Aqhi aq = Fetchers.aqhiCached(store, city);
            render(app, mgr, id, f, a, aq);
            if (!WidgetRender.isUsable(f)) refreshIfStale(app);
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onEnabled(Context ctx) {
        Schedule.sync(ctx);
    }

    @Override
    public void onDisabled(Context ctx) {
        Schedule.sync(ctx);
    }

    /**
     * 1.0.8: виджет сам инициирует обновление, если кэш прогноза пуст или испорчен.
     * Работает в фоне (BG), не чаще раза в 30 с и не больше одного раза одновременно.
     */
    private static volatile long sLastAuto = 0L;
    private static volatile boolean sAutoBusy = false;

    public static void refreshIfStale(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        long now = System.currentTimeMillis();
        if (sAutoBusy || now - sLastAuto < 30L * 1000L) return;
        sLastAuto = now;
        sAutoBusy = true;
        try {
            BG.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Store store = new Store(app);
                        Models.City city = store.activeCity();
                        Models.Forecast f = Fetchers.forecast(store, city, true);
                        Models.Alerts a = Fetchers.alerts(store, city, false);
                        Models.Aqhi aq = Fetchers.aqhi(store, city, false);
                        if (f != null) updateAll(app, f, a, aq);
                    } catch (RuntimeException e) {
                        android.util.Log.w("MinisWeather", "widget auto-refresh: " + e);
                    } finally {
                        sAutoBusy = false;
                    }
                }
            });
        } catch (RuntimeException e) {
            sAutoBusy = false;
        }
    }

    /** Перерисовать все виджеты из кэша — безопасно для главного потока. */
    public static void updateAll(Context ctx) {
        Store store = new Store(ctx);
        Models.City city = store.activeCity();
        updateAll(ctx,
                Fetchers.forecastCached(store, city),
                Fetchers.alertsCached(store, city),
                Fetchers.aqhiCached(store, city));
    }

    public static void updateAll(Context ctx, Models.Forecast f, Models.Alerts a, Models.Aqhi aq) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, WeatherWidget.class));
        if (ids == null || ids.length == 0) return;
        // никакой сети здесь: updateAll вызывается и из главного потока (кэш-only)
        for (int id : ids) render(ctx, mgr, id, f, a, aq);
    }

    private static void render(Context ctx, AppWidgetManager mgr, int id,
                               Models.Forecast f, Models.Alerts a, Models.Aqhi aq) {
        Store store = new Store(ctx);
        Palette p = ThemeManager.resolve(ctx, store);
        // Гарнитура: из Minis Launcher (кэшированный TTF) либо системная.
        // RemoteViews не умеет setTypeface(Typeface), поэтому при кастомном шрифте
        // текст рисуется в Bitmap нужным Typeface (см. textBitmap) и кладётся в ImageView.
        boolean custom = AppFont.hasCustom(ctx);
        RemoteViews rv = new RemoteViews(ctx.getPackageName(),
                custom ? R.layout.widget_weather_img : R.layout.widget_weather);

        boolean[] on = store.widgetFields();
        String text = WidgetRender.build(f, aq, a, store.units(), on, new WidgetRender.Labels() {
            @Override
            public String get(int resId) {
                return ctx.getString(resId);
            }
        });
        // 1.0.8: «—» и пустая строка больше не показываются. Если данных нет
        // (кэш пуст/протух/без current) — пишем имя города, а не прочерк.
        if (!WidgetRender.hasContent(text)) {
            Models.City ac = store.activeCity();
            String fb = ac != null && ac.name != null ? ac.name : "";
            if (fb.length() == 0) fb = ctx.getString(R.string.app_name);
            text = fb;
        }
        // Цвет текста обязан читаться на фоне палитры (тёмная полярность → белый).
        // 1.0.9: правило вынесено в ThemeRules.widgetInk (проверяется в SelfTest):
        // контраст < 3.0 → pickInk, иначе текст палитры.
        int ink = p.text;
        int widgetBg = 0;
        try {
            // 1.0.11: пара {подложка, ink} из WidgetRender.widgetColors (проверяется в SelfTest).
            // С палитрой лончера подложка прозрачная (0), без снимка лончера — цвет p.bg,
            // иначе тёмный текст лёг бы на тёмные обои лончера и пропал.
            int[] wc = WidgetRender.widgetColors(p.bg, p.text, ThemeManager.launcherOk(ctx, store));
            widgetBg = wc[0];
            ink = wc[1];
        } catch (RuntimeException ignored) {
        }
        if (widgetBg != 0) {
            // View.setBackgroundColor — штатный RemoteViews-метод, доходит до лончера
            rv.setInt(R.id.root, "setBackgroundColor", widgetBg);
        }
        int sizeSp = store.getInt("w_size", 15);
        String align = store.get("w_align", "left");
        Bitmap bm = null;
        if (custom) {
            try {
                bm = textBitmap(ctx, mgr, id, text, p, ink, sizeSp, align, on, store);
            } catch (RuntimeException e) {
                bm = null;
            }
            // Bitmap не собрался — падаем на обычный TextView: текст важнее гарнитуры
            if (bm == null) {
                custom = false;
                rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_weather);
                if (widgetBg != 0) {
                    rv.setInt(R.id.root, "setBackgroundColor", widgetBg);
                }
            }
        }
        if (custom) {
            rv.setImageViewBitmap(R.id.lineImg, bm);
            rv.setViewVisibility(R.id.lineImg, View.VISIBLE);
        } else {
            rv.setTextViewText(R.id.line, text);
        }

        // значок текущей погоды (PNG, по WMO-коду): поле «cond» (индекс 2) включает и значок, и текст
        // 1.0.19: цветной растровый набор владельца (res/drawable-*/cond_*.png) вместо векторного
        // глифа wicon_*.xml; ночью (is_day = 0) — clear_night / cloudy_night. Битмап рисуется
        // ровно в пикселях экрана (44 dp x density x масштаб иконки) и в ImageView ложится 1:1.
        Bitmap cond = null;
        if (on[2] && f != null && f.now != null) {
            try {
                cond = WidgetIconDraw.render(ctx, f.now.weatherCode, f.now.isDay,
                        WidgetIconDraw.pxFor(ICON_DP, ctx.getResources().getDisplayMetrics().density,
                                WidgetIcon.scale(store.widgetIconSize())));
            } catch (RuntimeException e) {
                cond = null;
            }
        }
        // null в setImageViewBitmap — пустая картинка на месте значка: не ставим её вовсе
        if (cond != null) {
            rv.setImageViewBitmap(R.id.conditionIcon, cond);
            rv.setViewVisibility(R.id.conditionIcon, View.VISIBLE);
        } else {
            rv.setViewVisibility(R.id.conditionIcon, View.GONE);
        }

        // Значок предупреждения: треугольник «▲» в TextView, цвет — по важности
        // (AlertColors: statement/watch — жёлтый/оранжевый, warning — красный).
        // Цвет задаётся setTextColor: это штатный RemoteViews-метод и он доходит до лончера,
        // тогда как цветной Bitmap лончер обесцвечивает вместе с остальными картинками виджета.
        int sev = com.minis.weather.data.Parse.severity(a);
        float iconScale = WidgetIcon.scale(store.widgetIconSize());
        if (on[8] && sev > 0) {
            rv.setTextViewText(R.id.alertIcon, "\u25B2");
            // 1.0.20: бейдж ▲ растёт вместе с иконкой (10sp × масштаб)
            rv.setTextViewTextSize(R.id.alertIcon, TypedValue.COMPLEX_UNIT_SP,
                    ALERT_GLYPH_SP * iconScale);
            rv.setTextColor(R.id.alertIcon, AlertColors.forSeverity(sev));
            rv.setViewVisibility(R.id.alertIcon, View.VISIBLE);
        } else {
            rv.setViewVisibility(R.id.alertIcon, View.GONE);
        }
        // 1.0.13: контейнер значка (погода + бейдж) виден, только если показан хотя бы один
        rv.setViewVisibility(R.id.iconCol, (cond != null || (on[8] && sev > 0)) ? View.VISIBLE : View.GONE);

        // 1.0.16: крупная иконка состояния (как в HTC Manila) — три настройки:
        // размер (масштаб вокруг центра), прозрачность и выступ за верхний-левый край
        // карточки (отрицательное смещение). setFloat — штатный метод RemoteViews
        // (вызывает метод view по имени), работает на API 26+, поэтому размер меняется
        // без подмены layout-размера (методы setViewLayout* есть только с API 31).
        // Слот iconCol при этом не меняется,
        // поэтому текст и шестерёнка не съезжают ни при выступе 0, ни при 32 (1.0.22:
        // так теперь на всех API — растущий слот 1.0.20–1.0.21 убран).
        float iconAlpha = WidgetIcon.alpha(store.widgetIconAlpha());
        // 1.0.17: выступ влево и смещение по вертикали — две отдельные настройки
        float iconOutX = dp(ctx, WidgetIcon.clampOutX(store.widgetIconOutX()));
        float iconOutY = dp(ctx, WidgetIcon.clampOutY(store.widgetIconOutY()));
        // 1.0.22: слот иконки НЕ растёт (было 1.0.20–1.0.21: layout-размер iconCol и
        // conditionIcon растягивался до 44dp × масштаб на API 31+). Владелец: из-за растущего
        // слота на 250 % иконка вылезала за ячейку лончера и обрезалась краем виджета —
        // «место в лончере маловато». Теперь всегда только масштаб картинки вокруг её
        // центра (setScaleX/setScaleY): слот iconCol фиксированный 44dp, текст, шестерёнка
        // и размеры виджета не меняются, а иконка накладывается поверх содержимого и может
        // выходить за границы карточки (clipChildren=false в разметке).
        rv.setFloat(R.id.conditionIcon, "setScaleX", iconScale);
        rv.setFloat(R.id.conditionIcon, "setScaleY", iconScale);
        rv.setFloat(R.id.conditionIcon, "setAlpha", iconAlpha);
        rv.setFloat(R.id.conditionIcon, "setTranslationX", -iconOutX);
        rv.setFloat(R.id.conditionIcon, "setTranslationY", -iconOutY);
        // 1.0.20/1.0.21: бейдж предупреждения едет вместе с иконкой и растёт вместе с ней
        // (10sp × WidgetIcon.scale, см. ALERT_GLYPH_SP выше)
        rv.setFloat(R.id.alertIcon, "setTranslationX", -iconOutX);
        rv.setFloat(R.id.alertIcon, "setTranslationY", -iconOutY);

        // размер / сдвиг / выравнивание
        int shift = store.getInt("w_shift", 0);
        if (!custom) {
            rv.setTextViewTextSize(R.id.line, TypedValue.COMPLEX_UNIT_SP, sizeSp);
            int g = "center".equals(align) ? Gravity.CENTER_HORIZONTAL
                    : "right".equals(align) ? Gravity.END : Gravity.START;
            rv.setInt(R.id.line, "setGravity", g | Gravity.TOP);
            rv.setTextColor(R.id.line, ink);
        }
        rv.setViewPadding(R.id.root, dp(ctx, PAD_START_DP + shift), dp(ctx, PAD_TOP_DP),
                dp(ctx, PAD_END_DP), dp(ctx, PAD_BOTTOM_DP));

        // 1.0.17: горизонтальный сдвиг текстового блока относительно иконки (иконка стоит на месте).
        // Вправо — внутренним отступом слева: текст сам сужает доступную ширину и не вылезает
        // за карточку. Влево — translationX: текст заходит в зазор к иконке, до края карточки
        // остаётся запас (PAD_START_DP + ICON_DP + ICON_GAP против TEXT_MIN).
        int textShift = WidgetIcon.clampText(store.widgetTextShift());
        int textView = custom ? R.id.lineImg : R.id.line;
        if (textShift > 0) {
            rv.setViewPadding(textView, dp(ctx, textShift), 0, 0, 0);
        } else if (textShift < 0) {
            rv.setFloat(textView, "setTranslationX", dp(ctx, textShift));
        }

        // тап: сразу открываем приложение (без отложенного Handler и без трансляции)
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        // 1.0.14: тап по виджету всегда открывает главный экран. Раньше возвращало на тот
        // экран, где владелец остановился (радар, день, настройки) — «это не менеджер задач,
        // а виджет». CLEAR_TOP снимает всё, что лежит поверх MainActivity в его задаче
        // (MainActivity — singleTop, остальные экраны обычные, launchMode не мешает),
        // SINGLE_TOP отдаёт интент уже существующему MainActivity (onNewIntent), а не
        // создаёт второй. Тап по шестерёнке и по дню в 10-дневке не трогаем.
        Intent open = new Intent(ctx, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tapApp = PendingIntent.getActivity(ctx, 0, open, flags);
        rv.setOnClickPendingIntent(R.id.root, tapApp);
        rv.setOnClickPendingIntent(custom ? R.id.lineImg : R.id.line, tapApp);
        rv.setOnClickPendingIntent(R.id.alertIcon, tapApp);
        rv.setOnClickPendingIntent(R.id.conditionIcon, tapApp);

        // правая кромка (шестерёнка) — настройки виджета
        Intent set = new Intent(ctx, SettingsActivity.class);
        set.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        set.putExtra(SettingsActivity.EXTRA_WIDGET, true);
        PendingIntent tapSettings = PendingIntent.getActivity(ctx, 1, set, flags);
        rv.setOnClickPendingIntent(R.id.gear, tapSettings);

        mgr.updateAppWidget(id, rv);

        // 1.0.8: кэш прогноза пуст или испорчен — сами запускаем обновление в фоне
        if (!WidgetRender.isUsable(f)) refreshIfStale(ctx);
    }

    /** 1.0.16: сторона слота иконки в dp — контейнер iconCol (и вычет в textBitmap). */
    private static final int ICON_DP = 44;
    /** Зазор между иконкой и текстом, dp. */
    private static final int ICON_GAP = 6;
    /** 1.0.16: внутренние отступы карточки виджета, dp (левый растёт на сдвиг w_shift). */
    private static final int PAD_START_DP = 10, PAD_TOP_DP = 8, PAD_END_DP = 2, PAD_BOTTOM_DP = 4;
    /** Размер глифа треугольника-бейджа в sp: бокс 12dp, глиф ~10sp. */
    private static final float ALERT_GLYPH_SP = 10f;

    /**
     * Текст виджета в Bitmap нужным Typeface (кастомный шрифт из лончера).
     * Ширина — доступное место в строке виджета по текущему размеру (AppWidgetManager options),
     * до 2 строк с эллипсисом; ImageView растянут по весу 1 и scaleType=fitStart.
     */
    private static Bitmap textBitmap(Context ctx, AppWidgetManager mgr, int id, String text,
                                     Palette p, int ink, int sizeSp, String align, boolean[] on, Store store) {
        if (text == null) return null;
        int widthDp = 250;
        try {
            Bundle opt = mgr.getAppWidgetOptions(id);
            if (opt != null) {
                int w = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                if (w > 0) widthDp = w;
            }
        } catch (RuntimeException e) {
            // размеры недоступны — берём минимальную ширину виджета
        }
        int shift = store.getInt("w_shift", 0);
        // 1.0.13: значок один (24dp) в контейнере iconCol, бейдж предупреждения лежит поверх него
        // и ширину не занимает → вычитаем один слот ICON_DP + ICON_GAP при любом из полей 2/8
        // 1.0.16: паддинги карточки — PAD_START_DP/PAD_END_DP, слот иконки — ICON_DP
        // 1.0.17: при сдвиге текста вправо битмап уже — тот же отступ слева, что у ImageView
        int textShiftPad = Math.max(0, WidgetIcon.clampText(store.widgetTextShift()));
        int used = PAD_START_DP + shift + PAD_END_DP + 24 + textShiftPad
                + ((on[2] || on[8]) ? ICON_DP + ICON_GAP : 0);
        // запас 2dp: страховка от обрезки правого края при другом паддинге лончера
        int availPx = dp(ctx, Math.max(60, widthDp - used - 2));
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(AppFont.typeface(ctx));
        tp.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp,
                ctx.getResources().getDisplayMetrics()));
        tp.setColor(ink);
        Layout.Alignment la = "center".equals(align) ? Layout.Alignment.ALIGN_CENTER
                : "right".equals(align) ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL;
        StaticLayout sl = StaticLayout.Builder
                .obtain(text, 0, text.length(), tp, availPx)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setAlignment(la)
                .setIncludePad(false)
                .setLineSpacing(dp(ctx, 1), 1f)
                .build();
        int h = Math.max(1, sl.getHeight());
        // 1.0.13: диагностика шрифта — после установки APK снимаем logcat -d | grep MWWidget
        Log.i("MWWidget", "font custom=true hash=" + AppFont.appliedHash()
                + " bm=" + availPx + "x" + h + " avail=" + availPx + " used=" + used
                + " w=" + widthDp + " sizeSp=" + sizeSp + " text=" + text);
        Bitmap bm = Bitmap.createBitmap(availPx, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        sl.draw(c);
        return bm;
    }

    private static int dp(Context c, int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

}
