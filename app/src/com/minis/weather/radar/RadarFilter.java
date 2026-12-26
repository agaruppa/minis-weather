package com.minis.weather.radar;

/**
 * 1.0.24: порог интенсивности радара — скрывать слабые отражения (вирга, «шум» вокруг
 * радара: снег на высоте испаряется в сухом воздухе и до земли не доходит).
 *
 * <p>Фильтр работает на клиенте (assets/map/map.js): картинка GetMap со штатным стилем
 * Radar-Rain / Radar-Snow рисуется в canvas, у пикселей ниже порога обнуляется альфа.
 * Значение пикселя восстанавливается по цвету — ближайший цвет палитры легенды GeoMet
 * (палитра одна и та же у дождя и снега, отличаются только подписи шкалы). Порог задан
 * индексом в этой палитре: индекс 0 — нижний край шкалы (0.1), 364 — верхний (200 мм/ч
 * / 20 см/ч). Опорные точки шкалы стоят через ~28 индексов.
 *
 * <p>Почему не SLD_BODY: GeoMet (MapServer) принимает SLD, но ColorMap type="ramp"
 * отрисовывает ступенями — штатную плавную палитру так не повторить.
 */
public final class RadarFilter {

    /** Уровни фильтра: 0 — выкл., 1..3 — всё ниже порога скрыто. */
    public static final int OFF = 0;
    public static final int MAX_LEVEL = 3;
    /** По умолчанию — самые слабые отражения скрыты (< 0.2 см/ч, < 1 мм/ч). */
    public static final int DEFAULT = 1;

    /**
     * Индекс палитры, ниже которого пиксель скрывается. Опорные точки шкалы — 26 (0.2 см/ч
     * | 1 мм/ч), 54 (0.35 | 2), 82 (0.5 | 4); +1, потому что данные квантованы и значения
     * чуть ниже опорной точки дают тот же цвет (проверено на кадре GeoMet: 0 ложных).
     */
    private static final int[] MIN_INDEX = {0, 28, 55, 83};
    /** Пороги в единицах шкалы: снег, см/ч. */
    private static final double[] SNOW_CM_H = {0, 0.2, 0.35, 0.5};
    /** Пороги в единицах шкалы: дождь, мм/ч. */
    private static final double[] RAIN_MM_H = {0, 1, 2, 4};

    private RadarFilter() {
    }

    public static int normalize(int level) {
        if (level < OFF) return OFF;
        if (level > MAX_LEVEL) return MAX_LEVEL;
        return level;
    }

    /** Индекс палитры для JS (0 — фильтр выключен). */
    public static int minIndex(int level) {
        return MIN_INDEX[normalize(level)];
    }

    /** Порог в единицах шкалы радара (снег см/ч, дождь мм/ч); 0 — выключен. */
    public static double threshold(int level, boolean snow) {
        int l = normalize(level);
        return snow ? SNOW_CM_H[l] : RAIN_MM_H[l];
    }

    /** «0.2 cm/h · 1 mm/h» — подпись уровня в настройках (оба типа осадков). */
    public static String bothLabel(int level) {
        int l = normalize(level);
        if (l == OFF) return "";
        return "< " + num(SNOW_CM_H[l]) + " " + RadarUrls.UNITS_SNOW
                + " \u00b7 < " + num(RAIN_MM_H[l]) + " " + RadarUrls.UNITS_RAIN;
    }

    /** «≥ 0.2 cm/h» — подпись к статусу карты (текущий тип осадков); "" — выключен. */
    public static String statusLabel(int level, boolean snow) {
        int l = normalize(level);
        if (l == OFF) return "";
        return "\u2265 " + num(threshold(l, snow)) + " "
                + (snow ? RadarUrls.UNITS_SNOW : RadarUrls.UNITS_RAIN);
    }

    static String num(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return Double.toString(v);
    }
}
