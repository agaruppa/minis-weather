package com.minis.weather.data;

import com.minis.weather.R;

/** Таблица кодов WMO (DESIGN.md 3.10): строка ru/en + группа иконки + короткая форма. */
public final class Wmo {

    public static final int ICON_SUN = 0;
    public static final int ICON_SUN_CLOUD = 1;
    public static final int ICON_CLOUD = 2;
    public static final int ICON_FOG = 3;
    public static final int ICON_DRIZZLE = 4;
    public static final int ICON_DRIZZLE_ICE = 5;
    public static final int ICON_RAIN = 6;
    public static final int ICON_RAIN_ICE = 7;
    public static final int ICON_SNOW = 8;
    public static final int ICON_STORM = 9;

    private Wmo() {
    }

    /** Имя строкового ресурса полного описания. */
    public static String key(int code) {
        switch (code) {
            case 0: return "wmo_0";
            case 1: return "wmo_1";
            case 2: return "wmo_2";
            case 3: return "wmo_3";
            case 45: return "wmo_45";
            case 48: return "wmo_48";
            case 51: return "wmo_51";
            case 53: return "wmo_53";
            case 55: return "wmo_55";
            case 56: return "wmo_56";
            case 57: return "wmo_57";
            case 61: return "wmo_61";
            case 63: return "wmo_63";
            case 65: return "wmo_65";
            case 66: return "wmo_66";
            case 67: return "wmo_67";
            case 71: return "wmo_71";
            case 73: return "wmo_73";
            case 75: return "wmo_75";
            case 77: return "wmo_77";
            case 80: return "wmo_80";
            case 81: return "wmo_81";
            case 82: return "wmo_82";
            case 85: return "wmo_85";
            case 86: return "wmo_86";
            case 95: return "wmo_95";
            case 96: return "wmo_96";
            case 99: return "wmo_99";
            default: return "wmo_3";
        }
    }

    /** Имя строкового ресурса короткой формы (виджет). */
    public static String shortKey(int code) {
        switch (code) {
            case 0: case 1: return "wmo_short_clear";
            case 2: case 3: return "wmo_short_cloud";
            case 45: case 48: return "wmo_short_fog";
            case 51: case 53: case 55: case 56: case 57: return "wmo_short_drizzle";
            case 61: case 63: case 65: case 66: case 67: return "wmo_short_rain";
            case 71: case 73: case 75: case 77: case 85: case 86: return "wmo_short_snow";
            case 80: case 81: case 82: return "wmo_short_shower";
            case 95: return "wmo_short_storm";
            case 96: case 99: return "wmo_short_hail";
            default: return "wmo_short_cloud";
        }
    }

    public static int textRes(int code) {
        return resOf(key(code));
    }

    public static int shortRes(int code) {
        return resOf(shortKey(code));
    }

    private static int resOf(String key) {
        if ("wmo_0".equals(key)) return R.string.wmo_0;
        if ("wmo_1".equals(key)) return R.string.wmo_1;
        if ("wmo_2".equals(key)) return R.string.wmo_2;
        if ("wmo_3".equals(key)) return R.string.wmo_3;
        if ("wmo_45".equals(key)) return R.string.wmo_45;
        if ("wmo_48".equals(key)) return R.string.wmo_48;
        if ("wmo_51".equals(key)) return R.string.wmo_51;
        if ("wmo_53".equals(key)) return R.string.wmo_53;
        if ("wmo_55".equals(key)) return R.string.wmo_55;
        if ("wmo_56".equals(key)) return R.string.wmo_56;
        if ("wmo_57".equals(key)) return R.string.wmo_57;
        if ("wmo_61".equals(key)) return R.string.wmo_61;
        if ("wmo_63".equals(key)) return R.string.wmo_63;
        if ("wmo_65".equals(key)) return R.string.wmo_65;
        if ("wmo_66".equals(key)) return R.string.wmo_66;
        if ("wmo_67".equals(key)) return R.string.wmo_67;
        if ("wmo_71".equals(key)) return R.string.wmo_71;
        if ("wmo_73".equals(key)) return R.string.wmo_73;
        if ("wmo_75".equals(key)) return R.string.wmo_75;
        if ("wmo_77".equals(key)) return R.string.wmo_77;
        if ("wmo_80".equals(key)) return R.string.wmo_80;
        if ("wmo_81".equals(key)) return R.string.wmo_81;
        if ("wmo_82".equals(key)) return R.string.wmo_82;
        if ("wmo_85".equals(key)) return R.string.wmo_85;
        if ("wmo_86".equals(key)) return R.string.wmo_86;
        if ("wmo_95".equals(key)) return R.string.wmo_95;
        if ("wmo_96".equals(key)) return R.string.wmo_96;
        if ("wmo_99".equals(key)) return R.string.wmo_99;
        if ("wmo_short_clear".equals(key)) return R.string.wmo_short_clear;
        if ("wmo_short_cloud".equals(key)) return R.string.wmo_short_cloud;
        if ("wmo_short_rain".equals(key)) return R.string.wmo_short_rain;
        if ("wmo_short_snow".equals(key)) return R.string.wmo_short_snow;
        if ("wmo_short_storm".equals(key)) return R.string.wmo_short_storm;
        if ("wmo_short_fog".equals(key)) return R.string.wmo_short_fog;
        if ("wmo_short_drizzle".equals(key)) return R.string.wmo_short_drizzle;
        if ("wmo_short_shower".equals(key)) return R.string.wmo_short_shower;
        if ("wmo_short_hail".equals(key)) return R.string.wmo_short_hail;
        return R.string.wmo_3;
    }

    public static int icon(int code) {
        switch (code) {
            case 0: return ICON_SUN;
            case 1: case 2: return ICON_SUN_CLOUD;
            case 3: return ICON_CLOUD;
            case 45: case 48: return ICON_FOG;
            case 51: case 53: case 55: return ICON_DRIZZLE;
            case 56: case 57: return ICON_DRIZZLE_ICE;
            case 61: case 63: case 65: return ICON_RAIN;
            case 66: case 67: return ICON_RAIN_ICE;
            case 71: case 73: case 75: case 77: case 85: case 86: return ICON_SNOW;
            case 80: case 81: case 82: return ICON_RAIN;
            case 95: case 96: case 99: return ICON_STORM;
            default: return ICON_CLOUD;
        }
    }

    /** Осадки в виде снега (для текста уведомления «скоро снег»). */
    public static boolean isSnow(int code) {
        return (code >= 71 && code <= 77) || code == 85 || code == 86;
    }

    /** Имя PNG-значка текущей погоды для группы WMO (файл res/drawable-*\/cond_<...>.png). */
    public static String condIconName(int code) {
        return condIconName(code, true);
    }

    /**
     * 1.0.19: имя значка с учётом дня и ночи. Ночью (is_day = 0) ясная погода — clear_night,
     * малооблачная — cloudy_night; остальные группы выглядят одинаково днём и ночью.
     * Знание о ночи есть только у текущей погоды (WeatherNow.isDay): у почасовых точек и
     * дней is_day не хранится, там всегда дневной вариант.
     */
    public static String condIconName(int code, boolean isDay) {
        switch (icon(code)) {
            case ICON_SUN: return isDay ? "cond_sun" : "cond_clear_night";
            case ICON_SUN_CLOUD: return isDay ? "cond_sun_cloud" : "cond_cloudy_night";
            case ICON_FOG: return "cond_fog";
            case ICON_DRIZZLE: return "cond_drizzle";
            case ICON_DRIZZLE_ICE: return "cond_drizzle_ice";
            case ICON_RAIN: return "cond_rain";
            case ICON_RAIN_ICE: return "cond_rain_ice";
            case ICON_SNOW: return "cond_snow";
            case ICON_STORM: return "cond_storm";
            case ICON_CLOUD:
            default: return "cond_cloud";
        }
    }

    /** Ресурс значка текущей погоды для виджета и превью в настройках (дневной вариант). */
    public static int condDrawable(int code) {
        return condDrawable(code, true);
    }

    /** 1.0.19: ресурс значка с учётом дня и ночи (см. condIconName(code, isDay)). */
    public static int condDrawable(int code, boolean isDay) {
        return condDrawableForGroup(icon(code), isDay);
    }

    /**
     * 1.0.19: ресурс значка по группе WMO (для Canvas-отрисовки, где кода WMO уже нет).
     * Набор — цветные PNG владельца из tools/icons-manila2 (см. tools/make_cond_icons.py).
     */
    public static int condDrawableForGroup(int group, boolean isDay) {
        switch (group) {
            case ICON_SUN: return isDay ? R.drawable.cond_sun : R.drawable.cond_clear_night;
            case ICON_SUN_CLOUD: return isDay ? R.drawable.cond_sun_cloud : R.drawable.cond_cloudy_night;
            case ICON_FOG: return R.drawable.cond_fog;
            case ICON_DRIZZLE: return R.drawable.cond_drizzle;
            case ICON_DRIZZLE_ICE: return R.drawable.cond_drizzle_ice;
            case ICON_RAIN: return R.drawable.cond_rain;
            case ICON_RAIN_ICE: return R.drawable.cond_rain_ice;
            case ICON_SNOW: return R.drawable.cond_snow;
            case ICON_STORM: return R.drawable.cond_storm;
            case ICON_CLOUD:
            default: return R.drawable.cond_cloud;
        }
    }
}
