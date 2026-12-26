package com.minis.weather;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import com.minis.weather.data.Store;
import com.minis.weather.notify.RainNotifier;
import com.minis.weather.notify.Schedule;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.ThemeManager;

import java.util.WeakHashMap;

/**
 * Точка входа: канал уведомлений, наблюдение за темой и шрифтом лончера, расписание.
 */
public class App extends Application {

    /** Слушатели смены гарнитуры по активити (weak, чтобы не течь). */
    private final WeakHashMap<Activity, Runnable> fontListeners = new WeakHashMap<Activity, Runnable>();

    /** Активити на переднем плане — её перерисовываем при смене палитры. */
    private java.lang.ref.WeakReference<Activity> resumed = null;

    /** Последняя виденная маска ночи: кэш темы сбрасываем только при её смене. */
    private volatile int lastNightMask = android.content.res.Configuration.UI_MODE_NIGHT_UNDEFINED;

    /**
     * Палитра сменилась (кэш темы лончера переписан): перерисовать виджет и открытый экран,
     * чтобы он получил новые цвета (ThemeManager.resolve читается в onCreate).
     */
    private void refreshTheme() {
        com.minis.weather.widget.WeatherWidget.updateAll(this);
        Activity a = resumed == null ? null : resumed.get();
        if (a != null && !a.isFinishing() && !a.isDestroyed()) {
            try {
                a.recreate();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Общий пул фоновых задач приложения (4 потока) — вместо new Thread в активити. */
    private static final java.util.concurrent.ExecutorService POOL =
            java.util.concurrent.Executors.newFixedThreadPool(4);

    public static java.util.concurrent.ExecutorService pool() {
        return POOL;
    }

    /** Фоновая задача с проверкой, что активити ещё жива, перед выходом в UI-поток. */
    public static void runUi(final android.app.Activity a, final Runnable r) {
        if (a == null || r == null) return;
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (a.isFinishing() || a.isDestroyed()) return;
                r.run();
            }
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // 1.0.17: в debug-сборке — StrictMode (detectAll + лог), чтобы «тормоза» и любая
        // работа с диском/сетью/SharedPreferences в UI-потоке были видны в logcat сразу.
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            try {
                android.os.StrictMode.setThreadPolicy(new android.os.StrictMode.ThreadPolicy.Builder()
                        .detectAll().penaltyLog().build());
                android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder()
                        .detectAll().penaltyLog().build());
            } catch (Throwable ignored) {
            }
        }
        RainNotifier.createChannel(this);
        // 1.0.19: значки погоды — растровый набор владельца (res/drawable-*/cond_*.png);
        // WeatherIcon рисует их на Canvas, ресурсы ему нужны до первого экрана
        com.minis.weather.ui.WeatherIcon.init(this);
        Store store = new Store(this);
        // 1.0.13: радиусы кнопок из настроек — до первого экрана
        com.minis.weather.ui.Radii.sync(store);
        if (store.prefs().getString("first_run", null) == null) {
            store.prefs().edit().putString("first_run", String.valueOf(System.currentTimeMillis())).apply();
        }
        ThemeManager.observe(this, new Runnable() {
            @Override
            public void run() {
                refreshTheme();
            }
        });
        ThemeManager.setOnChanged(new Runnable() {
            @Override
            public void run() {
                refreshTheme();
            }
        });

        // 1.0.11: итог выбора темы на старте в logcat (adb logcat -d -s MWTheme):
        // night=… launcherOk=… launcherDark=… sysDark=… dark=… preset=…
        ThemeManager.logStart(this, store);

        // старт приложения: сверяем updatedAt кэша темы с провайдером лончера (в фоне)
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (ThemeManager.syncNow(App.this, new Store(App.this))) ThemeManager.notifyChanged();
                } catch (Throwable ignored) {
                }
            }
        });

        // смена дня/ночи: лончер не шлёт notifyChange, поэтому ловим сами
        lastNightMask = ThemeManager.nightMask(this);
        registerComponentCallbacks(new android.content.ComponentCallbacks() {
            @Override
            public void onConfigurationChanged(android.content.res.Configuration cfg) {
                // Поворот, клавиатура, локаль — НЕ повод сбрасывать кэш темы:
                // реагируем только на смену маски ночи (UI_MODE_NIGHT_MASK).
                int mask = cfg == null ? ThemeManager.nightMask(App.this)
                        : (cfg.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK);
                if (mask == lastNightMask) return;
                lastNightMask = mask;
                ThemeManager.forgetMem();
                final Store st = new Store(App.this);
                try {
                    // 1.0.11: снимок лончера (K_LAUNCHER_THEME) НЕ удаляем — он хранится
                    // бессрочно; сбрасываем только метку TTL, чтобы перечитать провайдер.
                    st.prefs().edit()
                            .putLong(Store.K_LAUNCHER_THEME_AT, 0L)
                            .apply();
                } catch (Throwable ignored) {
                }
                com.minis.weather.widget.WeatherWidget.updateAll(App.this);
                if ("auto".equals(st.themeMode())) {
                    // режим auto: перечитываем провайдер в фоне и обновляем виджет/экраны
                    POOL.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (ThemeManager.syncNow(App.this, st)) ThemeManager.notifyChanged();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            }

            @Override
            public void onLowMemory() {
            }
        });

        // шрифт лончера: старт приложения + notifyChange от провайдера
        AppFont.syncAsync(this, new AppFont.SyncDone() {
            @Override
            public void onSynced(boolean changed) {
                if (changed) com.minis.weather.widget.WeatherWidget.updateAll(App.this);
            }
        });
        AppFont.observe(this, new AppFont.SyncDone() {
            @Override
            public void onSynced(boolean changed) {
                if (changed) com.minis.weather.widget.WeatherWidget.updateAll(App.this);
            }
        });

        // каждая активити при открытии: сверка шрифта с лончером и применение к её текстам
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
            }

            @Override
            public void onActivityStarted(Activity a) {
            }

            @Override
            public void onActivityResumed(final Activity a) {
                resumed = new java.lang.ref.WeakReference<Activity>(a);
                AppFont.applyAll(a.getWindow().getDecorView());
                Runnable prev = fontListeners.remove(a);
                if (prev != null) AppFont.removeListener(prev);
                Runnable r = new Runnable() {
                    @Override
                    public void run() {
                        if (a.getWindow() != null) AppFont.applyAll(a.getWindow().getDecorView());
                    }
                };
                fontListeners.put(a, r);
                AppFont.addListener(r);
                AppFont.syncAsync(a, new AppFont.SyncDone() {
                    @Override
                    public void onSynced(boolean changed) {
                        if (changed) com.minis.weather.widget.WeatherWidget.updateAll(App.this);
                    }
                });
            }

            @Override
            public void onActivityPaused(Activity a) {
                Runnable r = fontListeners.remove(a);
                if (r != null) AppFont.removeListener(r);
                Activity cur = resumed == null ? null : resumed.get();
                if (cur == a) resumed = null;
            }

            @Override
            public void onActivityStopped(Activity a) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle b) {
            }

            @Override
            public void onActivityDestroyed(Activity a) {
                Runnable r = fontListeners.remove(a);
                if (r != null) AppFont.removeListener(r);
            }
        });

        Schedule.sync(this);

        // уборка кэша: раз за запуск удаляем файлы старше 7 суток (в фоне, UI не ждёт)
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    new Store(App.this).cachePurgeOld(7L * 24L * 60L * 60L * 1000L);
                } catch (RuntimeException ignored) {
                }
            }
        });
    }
}
