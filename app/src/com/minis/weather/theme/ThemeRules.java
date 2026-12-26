package com.minis.weather.theme;

/**
 * Правила темы без android-зависимостей: полярность (день/ночь) и устаревание кэша
 * палитры лончера. Вынесено из ThemeManager, чтобы проверяться в SelfTest на JVM.
 */
public final class ThemeRules {

    /** Полярность: как в лончере (по умолчанию). */
    public static final String NIGHT_LAUNCHER = "launcher";
    /** Полярность: как в системе (Android). */
    public static final String NIGHT_SYSTEM = "system";
    /** Полярность: всегда светлая (ручной выбор). */
    public static final String NIGHT_LIGHT = "light";
    /** Полярность: всегда тёмная (ручной выбор). */
    public static final String NIGHT_DARK = "dark";

    private ThemeRules() {
    }

    /**
     * Производная палитра лончера, когда выбранная полярность не совпадает со снимком
     * (1.0.8): акцент тот же, фон уводится в нужную сторону, текст — по Contrast-правилу.
     */
    public static Palette derivedLauncher(int bg, int accent, boolean dark) {
        int nb = dark ? Contrast.blend(bg, 0xFF000000, 0.86f)
                : Contrast.blend(bg, 0xFFFFFFFF, 0.88f);
        return Palette.custom("launcher", nb, accent, Contrast.pickInk(nb));
    }

    /** Ручной выбор («Вручную» в настройках): light или dark. */
    public static boolean isManual(String v) {
        return NIGHT_LIGHT.equals(v) || NIGHT_DARK.equals(v);
    }

    /** Нормализация ключа theme_night: launcher | system | light | dark, всё незнакомое → launcher. */
    public static String normNight(String v) {
        if (NIGHT_LIGHT.equals(v) || NIGHT_DARK.equals(v) || NIGHT_SYSTEM.equals(v)) return v;
        return NIGHT_LAUNCHER;
    }

    /**
     * Тёмная ли палитра. light → false, dark → true, system → системная ночь Android,
     * launcher → колонка dark провайдера лончера, а если лончера нет (launcherOk=false) —
     * системная ночь. launcherOk — именно ДОСТУПНОСТЬ лончера (снимок получен), а не
     * «настройка = launcher».
     */
    public static boolean darkFor(String night, boolean launcherDark, boolean launcherOk, boolean systemDark) {
        String n = normNight(night);
        if (NIGHT_LIGHT.equals(n)) return false;
        if (NIGHT_DARK.equals(n)) return true;
        if (NIGHT_SYSTEM.equals(n)) return systemDark;
        return launcherOk ? launcherDark : systemDark;
    }

    /**
     * Та же полярность, но на входе — «что вернул лончер»: available = снимок получен
     * (launcher(...) != null && ok), launcherDark — его колонка dark. Именно эту связку
     * вызывает ThemeManager.resolve для preset/custom (регрессия 1.0.5: в darkFor вторым
     * и третьим аргументом уходило «настройка = launcher» вместо доступности лончера,
     * и без лончера тема становилась светлой даже в системной ночи).
     */
    public static boolean darkForSnapshot(String night, boolean available, boolean launcherDark, boolean systemDark) {
        return darkFor(night, available && launcherDark, available, systemDark);
    }

    /**
     * 1.0.9: цвет текста виджета. Берём текст палитры, только если контраст к фону
     * не ниже 3.0, иначе — Contrast.pickInk(фон): в тёмной теме текст белый, в светлой
     * тёмный, и устаревший цвет текста контраст не ломает.
     */
    public static int widgetInk(int bg, int text) {
        if (text != 0 && Contrast.ratio(text, bg) >= 3.0) return text;
        return Contrast.pickInk(bg);
    }

    /** Минимальный контраст текста/глифа к своему фону (N5). */
    public static final double MIN_CONTRAST = 3.0;

    /**
     * 1.0.11: акцент как ЦВЕТ ТЕКСТА на конкретном фоне. Акцент лончера может не
     * проходить порог 3.0 на surfaceVariant (реальный снимок: primary #FFA2561E на
     * surfaceVariant #FF353438 = 2.29 — активная вкладка и кнопки не читались).
     * Порядок: акцент → акцент, подмешанный к pickInk (шаги 0.25…1.0) → pickInk.
     * Гарантия: возвращённый цвет всегда даёт Contrast.ratio(цвет, bg) >= 3.0.
     */
    public static int accentOn(int bg, int accent) {
        if (accent != 0 && Contrast.ratio(accent, bg) >= MIN_CONTRAST) return accent;
        int ink = Contrast.pickInk(bg);
        for (int i = 1; i <= 4; i++) {
            int c = Contrast.blend(accent, ink, 0.25f * i);
            if (Contrast.ratio(c, bg) >= MIN_CONTRAST) return c;
        }
        return ink;
    }

    /**
     * 1.0.11: фон виджета. Виджет прозрачный и лежит на обоях лончера, поэтому
     * контраст текста к «фону» гарантирован только тогда, когда палитра взята у
     * лончера (его bg и есть фон, на котором стоит виджет). Без снимка лончера
     * (пресет/системная полярность) рисуем свою подложку цветом bg → текст виден
     * всегда, в любой полярности.
     */
    public static int widgetBg(int bg, boolean launcherOk) {
        return launcherOk ? 0 : bg;
    }

    /**
     * 1.0.11: строка диагностики для logcat (тег MWTheme): итог выбора темы на старте.
     * Формат: night=… launcherOk=… launcherDark=… sysDark=… dark=… preset=…
     */
    public static String diagLine(String night, boolean launcherOk, boolean launcherDark,
                                 boolean sysDark, boolean dark, String preset) {
        return "night=" + normNight(night)
                + " launcherOk=" + launcherOk
                + " launcherDark=" + launcherDark
                + " sysDark=" + sysDark
                + " dark=" + dark
                + " preset=" + (preset == null ? "" : preset);
    }

    /**
     * Устарел ли снимок палитры лончера: метки нет, вышел TTL или маска ночи
     * (Configuration.UI_MODE_NIGHT_MASK) не совпадает с текущей.
     */
    public static boolean cacheStale(long at, long now, long ttlMs, int cachedMask, int curMask) {
        if (at <= 0L) return true;
        if (cachedMask != curMask) return true;
        return now - at >= ttlMs;
    }

    /**
     * Провайдер лончера переписал тему: updatedAt из провайдера не совпадает с сохранённым
     * (в том числе когда в старом кэше метки нет вовсе — cachedUpdatedAt = 0).
     * Если провайдер метку не отдал (providerUpdatedAt <= 0) — судить не по чему, не трогаем.
     */
    public static boolean providerChanged(long cachedUpdatedAt, long providerUpdatedAt) {
        if (providerUpdatedAt <= 0L) return false;
        return cachedUpdatedAt != providerUpdatedAt;
    }
}
