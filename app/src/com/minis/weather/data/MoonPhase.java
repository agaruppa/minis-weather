package com.minis.weather.data;

/**
 * Чисто математический расчёт фазы Луны по синодическому месяцу (29.53058867 суток).
 * Без внешних зависимостей и сетевых запросов (чистая Java).
 */
public final class MoonPhase {

    private static final double SYNODIC_DAYS = 29.53058867;
    /** Известное новолуние: 6 января 2000, 18:14 UTC (epoch ms). */
    private static final long REF_NEW_MOON_MS = 947182440000L;

    private MoonPhase() {
    }

    /** Возраст фазы от 0.0 (новолуние) до 1.0 (следующее новолуние); 0.5 = полнолуние. */
    public static double phase(long utcMs) {
        double days = (utcMs - REF_NEW_MOON_MS) / 86400000.0;
        double p = (days % SYNODIC_DAYS) / SYNODIC_DAYS;
        if (p < 0) p += 1.0;
        return p;
    }

    /** Доля освещённой поверхности диска (0.0 .. 1.0). */
    public static double illumination(long utcMs) {
        double p = phase(utcMs);
        return 0.5 * (1.0 - Math.cos(2.0 * Math.PI * p));
    }

    /** Индекс названия фазы 0..7. */
    public static int phaseIndex(long utcMs) {
        double p = phase(utcMs);
        int idx = (int) Math.floor((p * 8.0) + 0.5) % 8;
        return idx < 0 ? 0 : idx;
    }
}
