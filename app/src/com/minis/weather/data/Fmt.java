package com.minis.weather.data;

import java.util.Locale;

/**
 * Единицы измерения (дополнение владельца): данные храним в единицах API
 * (°C, км/ч, мм, гПа, м, см), конвертация — только при отображении.
 * metric = канадская (по умолчанию), imperial = США.
 */
public final class Fmt {

    public static final String METRIC = "metric";
    public static final String IMPERIAL = "imperial";

    private Fmt() {
    }

    public static boolean imperial(String units) {
        return IMPERIAL.equals(units);
    }

    public static String norm(String units) {
        return IMPERIAL.equals(units) ? IMPERIAL : METRIC;
    }

    // ------------------------------------------------------------ температура

    /** Значение в выбранной шкале. */
    public static double tempValue(double c, String units) {
        if (Double.isNaN(c)) return Double.NaN;
        return imperial(units) ? c * 9.0 / 5.0 + 32.0 : c;
    }

    public static String tempUnit(String units) {
        return imperial(units) ? "°F" : "°C";
    }

    /** "-2°" — без буквы шкалы (крупная цифра на экране). */
    /** #RRGGBB */
    public static String hex(int color) {
        return String.format(Locale.US, "#%06X", color & 0xFFFFFF);
    }

    public static String temp(double c, String units) {
        if (Double.isNaN(c)) return "—";
        return Math.round(tempValue(c, units)) + "°";
    }

    /** "-2°C" */
    public static String tempFull(double c, String units) {
        if (Double.isNaN(c)) return "—";
        return Math.round(tempValue(c, units)) + tempUnit(units);
    }

    // ------------------------------------------------------------ скорость

    public static double windValue(double kmh, String units) {
        return imperial(units) ? kmh / 1.609344 : kmh;
    }

    public static String windUnit(String units) {
        return imperial(units) ? "mph" : "km/h";
    }

    public static String wind(double kmh, String units) {
        if (Double.isNaN(kmh)) return "—";
        return Math.round(windValue(kmh, units)) + " " + windUnit(units);
    }

    // ------------------------------------------------------------ осадки

    public static double precipValue(double mm, String units) {
        return imperial(units) ? mm / 25.4 : mm;
    }

    public static String precip(double mm, String units) {
        if (Double.isNaN(mm)) return "—";
        if (imperial(units)) return String.format(Locale.US, "%.2f", mm / 25.4) + " in";
        return trim(mm, 1) + " mm";
    }

    public static String snow(double cm, String units) {
        if (Double.isNaN(cm)) return "—";
        if (imperial(units)) return String.format(Locale.US, "%.1f", cm / 2.54) + " in";
        return trim(cm, 1) + " cm";
    }

    // ------------------------------------------------------------ давление

    /** В API давление в гПа (hPa); metric → кПа (как в citypage ECCC), imperial → inHg. */
    public static String pressure(double hpa, String units) {
        if (Double.isNaN(hpa)) return "—";
        if (imperial(units)) return trim(hpa * 0.0295299831, 2) + " inHg";
        return trim(hpa / 10.0, 1) + " kPa";
    }

    /** Давление, уже пришедшее в кПа (citypage ECCC). */
    public static String pressureKpa(double kpa, String units) {
        if (Double.isNaN(kpa)) return "—";
        if (imperial(units)) return trim(kpa * 0.295299831, 2) + " inHg";
        return trim(kpa, 1) + " kPa";
    }

    // ------------------------------------------------------------ расстояние

    public static String visibility(double meters, String units) {
        if (Double.isNaN(meters)) return "—";
        if (imperial(units)) return trim(meters / 1609.344, 1) + " mi";
        double km = meters / 1000.0;
        if (km >= 10) return Math.round(km) + " km";
        return trim(km, 1) + " km";
    }

    public static String distance(double km, String units) {
        if (imperial(units)) return trim(km / 1.609344, 1) + " mi";
        return trim(km, 1) + " km";
    }

    // ------------------------------------------------------------ прочее

    public static String percent(int v) {
        return v + "%";
    }

    public static String num1(double v) {
        return trim(v, 1);
    }

    public static String num0(double v) {
        return String.valueOf(Math.round(v));
    }

    /** Число с фиксированной точностью и '.' (без локали-зависимой запятой). */
    public static String trim(double v, int decimals) {
        if (Double.isNaN(v)) return "—";
        String s = String.format(Locale.US, "%." + decimals + "f", v);
        if (s.indexOf('.') >= 0) {
            int end = s.length();
            while (end > 0 && s.charAt(end - 1) == '0') end--;
            if (end > 0 && s.charAt(end - 1) == '.') end--;
            s = s.substring(0, end);
        }
        if ("-0".equals(s)) s = "0";
        return s;
    }

    /** Роза ветра по градусам → 8 румбов (латиницей, чтобы не зависеть от локали). */
    public static String compass(int deg) {
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int i = (int) Math.round(((deg % 360 + 360) % 360) / 45.0) % 8;
        return dirs[i];
    }

    /**
     * 1.0.16: возраст данных «обновлено N мин назад» — корзина текста.
     * 0 — только что (меньше минуты), 1 — минуты, 2 — часы. Чистая функция.
     */
    public static int ageBucket(long ageMs) {
        if (ageMs < 60000L) return 0;
        return ageMs < 3600000L ? 1 : 2;
    }

    /** 1.0.16: число для корзины возраста: минуты (1) или часы (2), 0 — для «только что». */
    public static long ageValue(long ageMs) {
        if (ageMs < 60000L) return 0L;
        return ageMs < 3600000L ? ageMs / 60000L : ageMs / 3600000L;
    }
}
