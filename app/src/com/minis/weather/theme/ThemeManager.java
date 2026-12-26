package com.minis.weather.theme;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.minis.weather.App;
import com.minis.weather.data.Store;

/**
 * Тема приложения (DESIGN.md 4.4, 9.2): авто-режим читает цвета из
 * ContentProvider лончера Minis Launcher (content://io.github.agaruppa.minislauncher.theme/v1/theme),
 * при недоступности — откат на системную полярность + пресет Minis.
 * Пресеты — Palette (8 штук), цвет текста — по контрасту.
 */
public final class ThemeManager {

    public static final String AUTHORITY = "io.github.agaruppa.minislauncher.theme";
    public static final Uri URI = Uri.parse("content://" + AUTHORITY + "/v1/theme");

    private ThemeManager() {
    }

    public static final class Snapshot {
        public boolean ok;
        public int bg, surface, accent, text;
        public boolean dark;
        /** Колонка updatedAt провайдера лончера: по ней видно, что тема переписана. */
        public long updatedAt;
    }

    /** Кэш темы лончера живёт 12 часов (N5). */
    public static final long CACHE_TTL_MS = 12L * 60 * 60 * 1000L;
    /** Жёсткий таймаут запроса к провайдеру, мс. */
    public static final long QUERY_TIMEOUT_MS = 1500L;

    private static final java.util.concurrent.ExecutorService BG =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    /**
     * Палитра лончера с кэшем в prefs (launcher_theme / launcher_theme_at).
     * Свежий кэш (< 12 ч) — отдаём сразу, без запроса. Устаревший — отдаём его же
     * и обновляем в фоне. Кэша нет — на главном потоке НЕ ждём провайдер: отдаём пустой
     * снимок и спрашиваем в фоне (результат приходит через notifyChanged); в фоновом
     * потоке — прямой запрос без ожидания.
     */
    public static Snapshot launcher(Context ctx, Store st) {
        long now = System.currentTimeMillis();
        long at = 0L;
        int cachedMask = -1;
        Snapshot cached = null;
        if (st != null) {
            at = st.prefs().getLong(Store.K_LAUNCHER_THEME_AT, 0L);
            cachedMask = st.prefs().getInt(Store.K_LAUNCHER_THEME_NIGHT, -1);
            cached = parseCache(st.get(Store.K_LAUNCHER_THEME, ""));
        }
        // снимок устарел, если вышел TTL ИЛИ сменилась маска ночи (лончер не шлёт notifyChange)
        boolean stale = ThemeRules.cacheStale(at, now, CACHE_TTL_MS, cachedMask, nightMask(ctx));
        if (cached != null && !stale) {
            // TTL/маска в порядке, но лончер мог переписать тему молча (updatedAt в провайдере)
            verifyAsync(ctx, st, cached);
            return cached;
        }
        if (cached != null) {
            // устарел: показываем старый, обновляем в фоне (главный поток не ждём)
            final Context app = ctx.getApplicationContext();
            final Store store = st;
            BG.execute(new Runnable() {
                @Override
                public void run() {
                    // уже в фоновом потоке: queryBlocking здесь дал бы самоблокировку
                    Snapshot s = query(app);
                    if (s != null && s.ok) {
                        writeCache(store, s);
                        notifyChanged();
                    }
                }
            });
            return cached;
        }
        if (!isMainThread()) {
            // фоновый вызов (виджет, пул приложения): можно спросить провайдер здесь же
            Snapshot s = query(ctx);
            if (s.ok) writeCache(st, s);
            return s;
        }
        // Кэша нет, а мы на главном потоке: НЕ блокируем UI на queryBlocking (до 1.5 с).
        // Отдаём «пустой» снимок (ok=false → откат на системную полярность), а провайдер
        // спрашиваем в фоне; готовый результат сам разбудит виджет и экраны (notifyChanged).
        final Context app = ctx.getApplicationContext();
        final Store store = st;
        BG.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Snapshot s = query(app);
                    if (s != null && s.ok) {
                        writeCache(store, s);
                        notifyChanged();
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        return new Snapshot();
    }

    /** Короткий кэш снимка в памяти на время жизни экрана, мс (1.0.10). */
    public static final long MEM_TTL_MS = 15000L;
    private static volatile Snapshot sMem = null;
    private static volatile long sMemAt = 0L;

    static void remember(Snapshot s) {
        if (s == null || !s.ok) return;
        sMem = s;
        sMemAt = System.currentTimeMillis();
    }

    /** Сброс короткого кэша в памяти (1.0.10): после notifyChange от лончера. */
    public static void forgetMem() {
        sMem = null;
        sMemAt = 0L;
    }

    /**
     * 1.0.10: снимок лончера для resolve() БЕЗ блокировки главного потока.
     *
     * 1.0.9 спрашивал провайдера синхронно с таймаутом (до 400 мс на главном потоке
     * в onCreate/onResume — до 400 мс при недоступном провайдере). Теперь порядок такой:
     *  1) свежий снимок в памяти (< MEM_TTL_MS) — отдаём сразу;
     *  2) снимок из prefs (провайдер отвечал ранее) — отдаём его, а не системную ночь,
     *     чтобы не мигала полярность; в фоне сверяемся с провайдером (refreshAsync);
     *  3) кэша нет и мы НЕ на главном потоке (виджет, пул) — спрашиваем провайдер сразу;
     *  4) кэша нет и мы на главном потоке — пустой снимок (resolve уходит на системную
     *     ночь) и фоновый запрос: ответ придёт через notifyChanged и экран перерисуется.
     */
    public static Snapshot launcherCached(Context ctx, Store st) {
        long now = System.currentTimeMillis();
        Snapshot mem = sMem;
        if (mem != null && mem.ok && now - sMemAt < MEM_TTL_MS) {
            refreshAsync(ctx, st, mem);
            return mem;
        }
        Snapshot cached = st == null ? null : parseCache(st.get(Store.K_LAUNCHER_THEME, ""));
        if (cached != null) {
            remember(cached);
            refreshAsync(ctx, st, cached);
            return cached;
        }
        if (ctx != null && !isMainThread()) {
            Snapshot s = query(ctx);
            if (s != null && s.ok) {
                writeCache(st, s);
                return s;
            }
            return new Snapshot();
        }
        refreshAsync(ctx, st, null);
        return new Snapshot();
    }

    /**
     * 1.0.10: фоновая сверка снимка с провайдером. Главный поток НЕ ждёт.
     * Кэш переписывается всегда, когда провайдер ответил; UI будим (notifyChanged)
     * только если снимок реально изменился — иначе экран не перерисовывается зря.
     */
    static void refreshAsync(final Context ctx, final Store st, final Snapshot cached) {
        if (ctx == null) return;
        // 1.0.11: троттл «не чаще раза в минуту» убран — из-за него ПЕРВЫЙ удачный
        // снимок (когда в prefs ещё пусто) не запрашивался до истечения минуты, и
        // экран/виджет оставались на системной полярности. Остался только флаг
        // «запрос уже в полёте» (sVerifying) — параллельные вызовы не плодят запросы.
        if (sVerifying) return;
        // 1.0.17: TTL 20 с — только когда снимок уже есть. Раньше провайдера дергали на
        // КАЖДЫЙ resolve() (onCreate/onResume каждого экрана, виджет, превью настроек):
        // ContentResolver.query — binder-вызов в процесс лончера на каждом входе в экран.
        // Первый снимок (cached == null) по-прежнему запрашивается сразу.
        if (cached != null && sLastOkMs != 0
                && android.os.SystemClock.uptimeMillis() - sLastOkMs < VERIFY_TTL_MS) return;
        sVerifying = true;
        final Context app = ctx.getApplicationContext();
        BG.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Snapshot s = query(app);
                    if (s == null || !s.ok) return;
                    sLastOkMs = android.os.SystemClock.uptimeMillis();
                    boolean changed = cached == null
                            || ThemeRules.providerChanged(cached.updatedAt, s.updatedAt)
                            || cached.bg != s.bg || cached.surface != s.surface
                            || cached.accent != s.accent || cached.text != s.text
                            || cached.dark != s.dark;
                    writeCache(st, s);
                    if (changed) notifyChanged();
                } catch (Throwable ignored) {
                } finally {
                    sVerifying = false;
                }
            }
        });
    }

    /** Главный ли это поток (на нём queryBlocking запрещён: до 1.5 с ожидания). */
    static boolean isMainThread() {
        try {
            Looper main = Looper.getMainLooper();
            return main != null && Looper.myLooper() == main;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Запрос к провайдеру в отдельном потоке с таймаутом 1.5 с.
     * Только для ФОНОВЫХ вызывающих: с главного потока не зовём — launcher() там
     * не ждёт провайдера вовсе, а спрашивает его в фоне (см. isMainThread()).
     */
    public static Snapshot queryBlocking(final Context ctx) {
        java.util.concurrent.Future<Snapshot> fut =
                BG.submit(new java.util.concurrent.Callable<Snapshot>() {
                    @Override
                    public Snapshot call() {
                        return query(ctx);
                    }
                });
        try {
            Snapshot s = fut.get(QUERY_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
            return s == null ? new Snapshot() : s;
        } catch (Throwable t) {
            fut.cancel(true);
            return new Snapshot();
        }
    }

    static Snapshot parseCache(String v) {
        if (v == null || v.length() == 0) return null;
        String[] p = v.split(",");
        if (p.length < 5) return null;
        try {
            Snapshot s = new Snapshot();
            s.bg = (int) Long.parseLong(p[0]);
            s.surface = (int) Long.parseLong(p[1]);
            s.accent = (int) Long.parseLong(p[2]);
            s.text = (int) Long.parseLong(p[3]);
            s.dark = "1".equals(p[4]);
            // 6-е поле — updatedAt провайдера; в старом кэше его нет → 0 (считаем устаревшим)
            s.updatedAt = p.length > 5 ? Long.parseLong(p[5]) : 0L;
            s.ok = true;
            return s;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String formatCache(Snapshot s) {
        return s.bg + "," + s.surface + "," + s.accent + "," + s.text + "," + (s.dark ? "1" : "0")
                + "," + s.updatedAt;
    }

    static void writeCache(Store st, Snapshot s) {
        if (st == null || s == null || !s.ok) return;
        remember(s);
        st.set(Store.K_LAUNCHER_THEME, formatCache(s));
        st.prefs().edit()
                .putLong(Store.K_LAUNCHER_THEME_AT, System.currentTimeMillis())
                .putInt(Store.K_LAUNCHER_THEME_NIGHT, nightMask(st.context()))
                .apply();
    }

    /** Чтение палитры лончера. Любая ошибка/отсутствие провайдера → ok=false. */
    public static Snapshot query(Context ctx) {
        Snapshot s = new Snapshot();
        Cursor c = null;
        try {
            ContentResolver cr = ctx.getContentResolver();
            c = cr.query(URI, null, null, null, null);
            if (c == null || !c.moveToFirst()) return s;
            int bg = 0, surface = 0, accent = 0, text = 0;
            long updatedAt = 0L;
            boolean dark = false, haveBg = false, haveAccent = false;
            for (int i = 0; i < c.getColumnCount(); i++) {
                String name = c.getColumnName(i).toLowerCase();
                String v = c.getString(i);
                if (v == null) continue;
                if (name.equals("updatedat") || name.equals("updated_at") || name.equals("updated")) {
                    try {
                        updatedAt = Long.parseLong(v.trim());
                    } catch (NumberFormatException ignored) {
                    }
                } else if (name.equals("bg") || name.equals("background") || name.equals("background_color")
                        || name.equals("surface_background") || name.equals("color_background")) {
                    bg = Palette.parseHex(v, bg);
                    haveBg = true;
                } else if (name.equals("surface") || name.equals("surface_color")) {
                    surface = Palette.parseHex(v, surface);
                } else if (name.equals("accent") || name.equals("primary") || name.equals("accent_color")) {
                    accent = Palette.parseHex(v, accent);
                    haveAccent = true;
                } else if (name.equals("text") || name.equals("on_background") || name.equals("on_surface")
                        || name.equals("text_color") || name.equals("textcolor")
                        || name.equals("onbackground") || name.equals("onsurface")
                        || name.equals("textprimary")) {
                    // 1.0.11: провайдер отдаёт колонку textColor (верблюжий регистр) —
                    // после toLowerCase() это "textcolor"; раньше она не совпадала ни с
                    // одним условием и цвет текста лончера терялся.
                    text = Palette.parseHex(v, text);
                } else if (name.equals("is_dark") || name.equals("dark") || name.equals("isdark")) {
                    dark = "1".equals(v) || "true".equalsIgnoreCase(v);
                }
            }
            if (!haveBg || !haveAccent) return s;
            s.ok = true;
            s.bg = bg;
            s.surface = surface == 0 ? Contrast.blend(bg, 0xFFFFFFFF, 0.08f) : surface;
            s.accent = accent;
            s.text = text == 0 ? Contrast.pickInk(bg) : text;
            s.dark = dark || Contrast.isDark(bg);
            s.updatedAt = updatedAt;
            return s;
        } catch (Throwable t) {
            return s;
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static boolean systemDark(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Текущая маска ночи (Configuration.UI_MODE_NIGHT_MASK) — часть ключа кэша лончера. */
    public static int nightMask(Context ctx) {
        try {
            return ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        } catch (Throwable t) {
            return Configuration.UI_MODE_NIGHT_UNDEFINED;
        }
    }

    /** Итоговая палитра для всего UI. */
    public static Palette resolve(Context ctx, Store st) {
        String mode = st.themeMode();
        boolean sysDark = systemDark(ctx);
        String night = ThemeRules.normNight(st.themeNight());
        if ("auto".equals(mode)) {
            // 1.0.10: снимок лончера без блокировки главного потока (кэш prefs + фоновая сверка)
            Snapshot s = launcherCached(ctx, st);
            if (s.ok) {
                // 1.0.8: полярность применяется и в «Авто» (раньше theme_night игнорировался).
                boolean dark = ThemeRules.darkFor(night, s.dark, true, sysDark);
                if (dark == s.dark) return Palette.custom("launcher", s.bg, s.accent, s.text);
                // Полярность не совпала со снимком лончера — производная палитра:
                // тот же акцент, фон уводим в нужную сторону, текст по Contrast-правилу.
                return derivedLauncher(s, dark);
            }
            // лончера нет: палитра Minis, полярность — по выбору (launcher → системная ночь)
            return Palette.of("minis",
                    ThemeRules.darkFor(night, false, false, sysDark), st.customBg(), st.customAccent());
        }
        // Реальный снимок лончера: ok = «лончер ответил», а не «настройка = launcher».
        // Без лончера (ok=false) darkFor падает на системную ночь (как в 1.0.4).
        Snapshot ls = ThemeRules.NIGHT_LAUNCHER.equals(night) ? launcherCached(ctx, st) : null;
        boolean launcherAvailable = ls != null && ls.ok;
        boolean dark = ThemeRules.darkForSnapshot(night, launcherAvailable, ls != null && ls.dark, sysDark);
        if ("custom".equals(mode)) {
            return Palette.of("custom", dark, st.customBg(), st.customAccent());
        }
        if (Palette.isPreset(mode)) {
            return Palette.of(mode, dark, st.customBg(), st.customAccent());
        }
        // режим "preset" или неизвестное значение
        return Palette.of(st.themePreset(), dark, st.customBg(), st.customAccent());
    }

    /**
     * 1.0.11: есть ли вообще снимок лончера (в памяти или в prefs). Нужен виджету:
     * с палитрой лончера он прозрачный, без неё — рисует свою подложку (ThemeRules.widgetBg).
     */
    public static boolean launcherOk(Context ctx, Store st) {
        Snapshot mem = sMem;
        if (mem != null && mem.ok) return true;
        return st != null && parseCache(st.get(Store.K_LAUNCHER_THEME, "")) != null;
    }

    /** Тег диагностики темы в logcat: adb logcat -d -s MWTheme */
    public static final String LOG_TAG = "MWTheme";

    /**
     * 1.0.11: итог выбора темы на старте приложения в logcat (тег MWTheme):
     * night=… launcherOk=… launcherDark=… sysDark=… dark=… preset=…
     * Ничего не блокирует: launcherCached спрашивает провайдер только в фоне.
     */
    public static String logStart(Context ctx, Store st) {
        String line;
        try {
            boolean sysDark = systemDark(ctx);
            String night = ThemeRules.normNight(st.themeNight());
            Snapshot s = launcherCached(ctx, st);
            boolean ok = s != null && s.ok;
            boolean ldark = ok && s.dark;
            boolean dark = ThemeRules.darkForSnapshot(night, ok, ldark, sysDark);
            String preset = "auto".equals(st.themeMode()) ? "launcher" : st.themeMode();
            line = ThemeRules.diagLine(night, ok, ldark, sysDark, dark, preset);
        } catch (Throwable t) {
            line = "diag failed: " + t;
        }
        try {
            android.util.Log.i(LOG_TAG, line);
        } catch (Throwable ignored) {
        }
        return line;
    }

    /**
     * Производная палитра лончера, когда выбранная полярность не совпадает со снимком:
     * акцент тот же, фон уводится в нужную сторону, текст — по Contrast-правилу.
     */
    public static Palette derivedLauncher(Snapshot s, boolean dark) {
        return ThemeRules.derivedLauncher(s.bg, s.accent, dark);
    }

    /**
     * Сброс кэша палитры: снимаем троттлинг фоновой сверки и будим слушателей
     * (App перерисует экраны и виджет). Снимок лончера в prefs не выбрасываем —
     * иначе до ответа провайдера экран мигал бы чужой палитрой.
     */
    public static void invalidatePalette() {
        sLastVerify = 0L;
        forgetMem();
        notifyChanged();
    }

    /** Не чаще одной фоновой сверки updatedAt в минуту. */
    public static final long VERIFY_MIN_INTERVAL_MS = 60L * 1000L;
    private static volatile long sLastVerify = 0L;
    private static volatile boolean sVerifying = false;
    /** 1.0.17: когда провайдер последний раз успешно ответил (uptimeMillis). */
    private static volatile long sLastOkMs = 0;
    /** 1.0.17: не чаще раза в 20 с, если снимок уже есть. */
    private static final long VERIFY_TTL_MS = 20000L;
    /** Слушатель смены палитры (App: виджет + перерисовка экранов). */
    private static volatile Runnable sOnChanged;

    public static void setOnChanged(Runnable r) {
        sOnChanged = r;
    }

    /** Сообщить всем, что палитра сменилась (из любого потока). */
    public static void notifyChanged() {
        final Runnable r = sOnChanged;
        if (r == null) return;
        try {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    try {
                        r.run();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Дешёвая фоновая сверка: спрашиваем у провайдера только updatedAt (тот же локальный
     * content-запрос), и если метка не та, что в кэше — перезаписываем кэш и будим UI.
     */
    static void verifyAsync(final Context ctx, final Store st, final Snapshot cached) {
        if (ctx == null || st == null || cached == null) return;
        if (sVerifying) return;
        sVerifying = true;
        final Context app = ctx.getApplicationContext();
        BG.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Snapshot s = query(app);
                    if (s != null && s.ok && ThemeRules.providerChanged(cached.updatedAt, s.updatedAt)) {
                        writeCache(st, s);
                        notifyChanged();
                    }
                } catch (Throwable ignored) {
                } finally {
                    sVerifying = false;
                }
            }
        });
    }

    /**
     * Синхронная сверка снимка с провайдером по updatedAt (старт приложения, наблюдатель,
     * смена дня/ночи). Возвращает true, если кэш перезаписан свежими данными.
     * Вызывать НЕ из главного потока, кроме как через queryBlocking-подобный путь.
     */
    public static boolean syncNow(Context ctx, Store st) {
        if (ctx == null || st == null) return false;
        try {
            Snapshot s = query(ctx);
            if (s == null || !s.ok) return false;
            Snapshot cached = parseCache(st.get(Store.K_LAUNCHER_THEME, ""));
            if (cached != null && cached.updatedAt == s.updatedAt && cached.bg == s.bg
                    && cached.surface == s.surface && cached.accent == s.accent
                    && cached.text == s.text && cached.dark == s.dark) {
                return false;
            }
            writeCache(st, s);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Наблюдатель за темой лончера (DESIGN.md 9.2). */
    public static void observe(Context ctx, final Runnable onChange) {
        try {
            final Context app = ctx.getApplicationContext();
            final ContentResolver cr = app.getContentResolver();
            final Handler main = new Handler(Looper.getMainLooper());
            final ContentObserver obs = new ContentObserver(main) {
                @Override
                public void onChange(boolean selfChange) {
                    // Лончер сменил тему: помечаем кэш устаревшим (launcher_theme_at = 0),
                    // перечитываем провайдер в фоне и только потом обновляем виджет.
                    // 1.0.11: сам снимок (K_LAUNCHER_THEME) НЕ удаляем — последний удачный
                    // снимок хранится бессрочно, иначе на время запроса полярность
                    // подменялась системной (мигание темы и «светлая при тёмном лончере»).
                    forgetMem();
                    try {
                        android.content.SharedPreferences.Editor e = new Store(app).prefs().edit();
                        e.putLong(Store.K_LAUNCHER_THEME_AT, 0L);
                        e.apply();
                    } catch (Throwable ignored) {
                    }
                    App.pool().execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Snapshot s = query(app);
                                if (s != null && s.ok) writeCache(new Store(app), s);
                            } catch (Throwable ignored) {
                            }
                            main.post(onChange);
                        }
                    });
                }
            };
            cr.registerContentObserver(URI, true, obs);
        } catch (Throwable ignored) {
        }
    }
}
