package com.minis.weather;

/**
 * Скорость анимации радара (1.0.8): хранится в prefs как проценты 50|100|150|200
 * (ключ radar_speed). Влияет ТОЛЬКО на шаг анимации кадров, не на загрузку тайлов.
 *
 * 1× = 1200 мс на кадр (прежний темп 600 мс теперь соответствует 2×).
 */
public final class RadarSpeed {

    /** Допустимые значения, проценты. */
    public static final int[] ALLOWED = new int[]{50, 100, 150, 200};
    /** Шаг анимации при 1× (мс). Прежний интервал (600 мс) = 2×. */
    public static final int BASE_MS = 1200;
    public static final int DEFAULT = 100;

    private RadarSpeed() {
    }

    /** Нормализация: только 50|100|150|200, иначе 100. */
    public static int normalize(int percent) {
        for (int v : ALLOWED) if (v == percent) return v;
        return DEFAULT;
    }

    /** Шаг анимации в миллисекундах для процента скорости (50 → 2400, 200 → 600). */
    public static int intervalMs(int percent) {
        int p = normalize(percent);
        return (int) Math.round(BASE_MS * 100.0 / p);
    }

    /** Подпись сегмента: 50 → "0.5×", 100 → "1×", 150 → "1.5×", 200 → "2×". */
    public static String label(int percent) {
        int p = normalize(percent);
        if (p % 100 == 0) return (p / 100) + "×";
        return (p / 100) + "." + ((p % 100) / 10) + "×";
    }

    /** Индекс в массиве ALLOWED (0..3). */
    public static int indexOf(int percent) {
        int p = normalize(percent);
        for (int i = 0; i < ALLOWED.length; i++) if (ALLOWED[i] == p) return i;
        return 1;
    }
}
