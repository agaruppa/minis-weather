package com.minis.weather.theme;

/** Контраст текста по WCAG (DESIGN.md 4.4): цвет текста выбирается по яркости фона. */
public final class Contrast {

    private Contrast() {
    }

    public static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int red(int c) {
        return (c >> 16) & 0xFF;
    }

    public static int green(int c) {
        return (c >> 8) & 0xFF;
    }

    public static int blue(int c) {
        return c & 0xFF;
    }

    public static double luminance(int color) {
        double r = channel(red(color));
        double g = channel(green(color));
        double b = channel(blue(color));
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /** Коэффициент контраста 1..21. */
    public static double ratio(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    /** Из двух цветов выбирает тот, что контрастнее к фону. */
    public static int pick(int bg, int a, int b) {
        return ratio(bg, a) >= ratio(bg, b) ? a : b;
    }

    public static int pickInk(int bg) {
        return pick(bg, 0xFFFFFFFF, 0xFF000000);
    }

    public static int blend(int a, int b, float t) {
        int ar = red(a), ag = green(a), ab = blue(a);
        int br = red(b), bg2 = green(b), bb = blue(b);
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg2 - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return argb(0xFF, r, g, bl);
    }

    /** Текст-«вторичный»: смешиваем основной цвет с фоном, пока контраст >= 4.5. */
    public static int muted(int bg, int ink) {
        int c = ink;
        for (int i = 0; i < 10 && ratio(bg, c) < 4.5; i++) {
            c = blend(bg, c, 0.18f * (i + 1) / 2f);
            if (ratio(bg, c) >= 4.5) break;
        }
        return c;
    }

    public static boolean isDark(int color) {
        return luminance(color) < 0.42;
    }
}
