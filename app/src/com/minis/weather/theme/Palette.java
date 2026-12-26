package com.minis.weather.theme;

/**
 * 8 пресетов темы (DESIGN.md 4.4): minis, graphite, midnight, oled, warm, cool,
 * dynamic, custom. У каждого тёмный и светлый вариант; текст подбирается по
 * контрасту (Contrast.pickInk).
 */
public final class Palette {

    public static final String[] IDS = {
            "minis", "graphite", "midnight", "oled", "warm", "cool", "dynamic", "custom"};

    public final String id;
    public final boolean dark;
    public final int bg, surface, surfaceVariant, accent, onAccent, text, muted, divider;
    /** 1.0.21 (ревизия №17): цвет осадков — токен палитры (акцент, подмешанный к дождевому тону). */
    public final int precip;

    private Palette(String id, boolean dark, int bg, int surface, int surfaceVariant, int accent) {
        this(id, dark, bg, surface, surfaceVariant, accent, 0);
    }

    private Palette(String id, boolean dark, int bg, int surface, int surfaceVariant, int accent, int ink) {
        this.id = id;
        this.dark = dark;
        this.bg = bg;
        this.surface = surface;
        this.surfaceVariant = surfaceVariant;
        this.accent = accent;
        this.onAccent = Contrast.pickInk(accent);
        this.text = ink != 0 ? ink : Contrast.pickInk(bg);
        this.muted = Contrast.muted(bg, this.text);
        this.divider = Contrast.blend(bg, this.text, dark ? 0.16f : 0.12f);
        this.precip = Contrast.blend(this.accent, 0xFF7FB2FF, 0.7f);
    }

    public static boolean isPreset(String id) {
        for (String s : IDS) if (s.equals(id)) return true;
        return false;
    }

    /** Светлые/тёмные пары фонов и акцентов пресетов. */
    public static Palette of(String id, boolean dark, int customBg, int customAccent) {
        if (id == null || !isPreset(id)) id = "minis";
        if ("custom".equals(id)) {
            boolean d = Contrast.isDark(customBg);
            return new Palette("custom", d, customBg, Contrast.blend(customBg, d ? 0xFFFFFFFF : 0xFF000000, 0.08f),
                    Contrast.blend(customBg, d ? 0xFFFFFFFF : 0xFF000000, 0.14f), customAccent);
        }
        if ("graphite".equals(id)) {
            return dark
                    ? new Palette(id, true, 0xFF1B1B1D, 0xFF26262A, 0xFF303036, 0xFFB0B4BC)
                    : new Palette(id, false, 0xFFF2F2F4, 0xFFFFFFFF, 0xFFE6E6EA, 0xFF5A5F6B);
        }
        if ("midnight".equals(id)) {
            return dark
                    ? new Palette(id, true, 0xFF0B1220, 0xFF141C2C, 0xFF1D283B, 0xFF6FA8FF)
                    : new Palette(id, false, 0xFFEEF3FC, 0xFFFFFFFF, 0xFFDFE8F7, 0xFF2A5DB0);
        }
        if ("oled".equals(id)) {
            return dark
                    ? new Palette(id, true, 0xFF000000, 0xFF0D0D0D, 0xFF181818, 0xFF7FD1FF)
                    : new Palette(id, false, 0xFFFFFFFF, 0xFFF7F7F7, 0xFFEDEDED, 0xFF0A7EA4);
        }
        if ("warm".equals(id)) {
            return dark
                    ? new Palette(id, true, 0xFF1A1410, 0xFF261D16, 0xFF32261D, 0xFFFFB74D)
                    : new Palette(id, false, 0xFFFFF7EE, 0xFFFFFFFF, 0xFFF6E9D8, 0xFFB26A00);
        }
        if ("cool".equals(id)) {
            return dark
                    ? new Palette(id, true, 0xFF0E1A1A, 0xFF162626, 0xFF1E3333, 0xFF4DD0C4)
                    : new Palette(id, false, 0xFFEDF7F6, 0xFFFFFFFF, 0xFFDBEEEC, 0xFF00796B);
        }
        if ("dynamic".equals(id)) {
            return dark
                    ? new Palette(id, true, 0xFF101418, 0xFF1A2026, 0xFF232B33, 0xFF9CCAFF)
                    : new Palette(id, false, 0xFFF6F8FB, 0xFFFFFFFF, 0xFFE6ECF3, 0xFF386A9E);
        }
        // minis
        return dark
                ? new Palette(id, true, 0xFF12131A, 0xFF1C1E28, 0xFF262935, 0xFFB388FF)
                : new Palette(id, false, 0xFFF5F3FB, 0xFFFFFFFF, 0xFFE7E2F5, 0xFF6750A4);
    }

    /** Палитра из готовых цветов (например, от лончера). */
    public static Palette custom(String id, int bg, int accent) {
        return custom(id, bg, accent, 0);
    }

    /**
     * То же, но с текстом от провайдера темы: используем его, только если контраст
     * к фону не ниже 3.0 (N5), иначе пересчитываем по контрасту сами.
     */
    public static Palette custom(String id, int bg, int accent, int text) {
        boolean d = Contrast.isDark(bg);
        int step = d ? 0xFFFFFFFF : 0xFF000000;
        int ink = text != 0 && Contrast.ratio(text, bg) >= 3.0 ? text : 0;
        return new Palette(id, d, bg, Contrast.blend(bg, step, 0.08f), Contrast.blend(bg, step, 0.14f),
                accent, ink);
    }

    /**
     * 1.0.11: акцент как цвет ТЕКСТА на заданном фоне. Акцент лончера может не давать
     * контраста 3.0 на surfaceVariant (реальный снимок: #FFA2561E на #FF353438 = 2.29) —
     * тогда берётся осветлённый/затемнённый акцент либо pickInk (ThemeRules.accentOn).
     */
    public int accentOn(int bg) {
        return ThemeRules.accentOn(bg, accent);
    }

    public static int parseHex(String s, int def) {
        if (s == null) return def;
        String t = s.trim();
        if (t.startsWith("#")) t = t.substring(1);
        if (t.length() == 6) t = "FF" + t;
        if (t.length() != 8) return def;
        try {
            long v = Long.parseLong(t, 16);
            return (int) v;
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
