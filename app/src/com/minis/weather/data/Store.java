package com.minis.weather.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.minis.weather.data.Models.City;
import com.minis.weather.widget.WidgetRender;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Единая точка доступа к настройкам и файловому кэшу (DESIGN.md 4.5, 5.2). */
public final class Store {

    public static final String PREF = "mw";

    public static final String K_UNITS = "units";
    public static final String K_CITIES = "cities";
    public static final String K_USE_LOCATION = "use_location";
    public static final String K_CURRENT_NAME = "current_name";
    public static final String K_THEME_MODE = "theme_mode";
    public static final String K_THEME_PRESET = "theme_preset";
    /** Ручная полярность: launcher | light | dark. */
    public static final String K_THEME_NIGHT = "theme_night";
    public static final String K_CUSTOM_BG = "custom_bg";
    public static final String K_CUSTOM_ACCENT = "custom_accent";
    public static final String K_RAIN_ON = "rain_notify";
    public static final String K_RAIN_THRESHOLD = "rain_threshold";
    public static final String K_RAIN_EVENT = "rain_event";
    public static final String K_REFRESH_MIN = "refresh_min";
    public static final String K_LAST_LAT = "last_lat";
    public static final String K_LAST_LON = "last_lon";
    public static final String K_LAST_TAP = "last_tap";
    public static final String K_LAUNCHER_THEME = "launcher_theme";
    public static final String K_LAUNCHER_THEME_AT = "launcher_theme_at";
    /** Маска ночи (Configuration.UI_MODE_NIGHT_MASK), при которой снят снимок лончера. */
    public static final String K_LAUNCHER_THEME_NIGHT = "launcher_theme_night";
    public static final String K_RAIN_LAST_NOTIFY = "rain_last_notify";
    public static final String K_RAIN_LAST_CHECK = "rain_last_check";
    public static final String K_RAIN_LAST_STATUS = "rain_last_status";
    /** Скорость анимации радара, проценты 50|100|150|200 (1.0.8). */
    public static final String K_RADAR_SPEED = "radar_speed";
    /** 1.0.13: радиус скругления кнопок (dp), 0..24 с шагом 4. */
    public static final String K_BTN_RADIUS = "btn_radius";
    /** 1.0.15: контур покрытия радаров (серым залито то, что вне покрытия). По умолчанию вкл. */
    public static final String K_RADAR_COVERAGE = "radar_coverage";
    /** 1.0.24: порог интенсивности радара (RadarFilter: 0 — выкл., 1..3). */
    public static final String K_RADAR_MIN = "radar_min_level";
    /** 1.0.16: выбранный слой карты (radar|wind|gust|precip|lightning|alerts). */
    public static final String K_MAP_LAYER = "map_layer";

    /** 1.0.16: порог порывов для окна работы на улице, км/ч (почасовой wind_gusts_10m). */
    public static final String K_ROOF_GUST = "roof_gust_kmh";
    /** 1.0.16: порог вероятности осадков для окна работы на улице, % (почасовой precipitation_probability). */
    public static final String K_ROOF_PRECIP = "roof_precip_pct";
    /** Минимальная температура для работы на улице, °C (почасовой temperature_2m). */
    public static final String K_ROOF_TEMP_MIN = "roof_temp_min_c";
    /** Максимальная температура для работы на улице, °C (почасовой temperature_2m). */
    public static final String K_ROOF_TEMP_MAX = "roof_temp_max_c";
    /** Минимальная ощущаемая температура для работы на улице, °C (почасовой apparent_temperature). */
    public static final String K_ROOF_FEELS_MIN = "roof_feels_min_c";
    /** Максимальная ощущаемая температура для работы на улице, °C (почасовой apparent_temperature). */
    public static final String K_ROOF_FEELS_MAX = "roof_feels_max_c";
    /** 1.0.28: начало рабочего дня для поиска окна, час 0..23 (дефолт 7). */
    public static final String K_ROOF_START_H = "roof_work_start_h";
    /** 1.0.28: конец рабочего дня для поиска окна, час 1..24 (дефолт 19). */
    public static final String K_ROOF_END_H = "roof_work_end_h";
    /** 1.0.16: размер иконки виджета, % (100..250, дефолт 115). */
    public static final String K_WICON_SIZE = "w_icon_size";
    /** 1.0.16: выступ иконки виджета за край карточки, dp (0..32, дефолт 16). */
    public static final String K_WICON_OUT = "w_icon_out";
    /** 1.0.17: выступ иконки виджета влево, dp (0..32, дефолт 16; фолбэк — K_WICON_OUT). */
    public static final String K_WICON_OUT_X = "w_icon_out_x";
    /** 1.0.17: смещение иконки виджета по вертикали, dp (-16..+32, плюс — вверх; фолбэк — K_WICON_OUT). */
    public static final String K_WICON_OUT_Y = "w_icon_out_y";
    /** 1.0.17: горизонтальный сдвиг текстового блока виджета, dp (-16..+32, шаг 4, дефолт 0). */
    public static final String K_WTEXT_SHIFT = "w_text_shift";
    /** 1.0.16: прозрачность иконки виджета, % (50..100, дефолт 85). */
    public static final String K_WICON_ALPHA = "w_icon_alpha";
    /** Единый стиль Minis: полноэкранный режим (скрывать системные панели, сворачивать нижнюю капсулу). */
    public static final String K_FULLSCREEN = "fullscreen";
    /** Масштаб шрифта интерфейса приложения, % (80..150, шаг 5, дефолт 100). */
    public static final String K_APP_FONT_SCALE = "app_font_scale";

    private final Context ctx;
    private final SharedPreferences sp;

    public Store(Context c) {
        this.ctx = c.getApplicationContext();
        this.sp = this.ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public SharedPreferences prefs() {
        return sp;
    }

    public Context context() {
        return ctx;
    }

    public String get(String k, String d) {
        return sp.getString(k, d);
    }

    public void set(String k, String v) {
        sp.edit().putString(k, v).apply();
    }

    public boolean getBool(String k, boolean d) {
        return sp.getBoolean(k, d);
    }

    public void setBool(String k, boolean v) {
        sp.edit().putBoolean(k, v).apply();
    }

    public int getInt(String k, int d) {
        return sp.getInt(k, d);
    }

    public void setInt(String k, int v) {
        sp.edit().putInt(k, v).apply();
    }

    // ------------------------------------------------------------ единицы

    public String units() {
        return Fmt.norm(sp.getString(K_UNITS, Fmt.METRIC));
    }

    public void setUnits(String u) {
        sp.edit().putString(K_UNITS, Fmt.norm(u)).apply();
    }

    // ------------------------------------------------------------ города

    public List<City> cities() {
        List<City> out = new ArrayList<City>();
        String raw = sp.getString(K_CITIES, "");
        if (raw != null && raw.length() > 0) {
            for (String line : raw.split("\n")) {
                City c = City.decode(line);
                if (c != null) out.add(c);
            }
        }
        return out;
    }

    public void setCities(List<City> list) {
        StringBuilder b = new StringBuilder();
        for (City c : list) {
            if (b.length() > 0) b.append('\n');
            b.append(c.encode());
        }
        sp.edit().putString(K_CITIES, b.toString()).apply();
    }

    public boolean useLocation() {
        return sp.getBoolean(K_USE_LOCATION, true);
    }

    public void setUseLocation(boolean v) {
        sp.edit().putBoolean(K_USE_LOCATION, v).apply();
    }

    /** Активный город: текущее местоположение или первый добавленный город. */
    public City activeCity() {
        if (useLocation()) {
            double[] ll = lastLocation();
            if (ll != null) {
                City c = new City();
                c.current = true;
                c.id = 0;
                c.name = sp.getString(K_CURRENT_NAME, ctx.getString(com.minis.weather.R.string.city_current));
                c.lat = ll[0];
                c.lon = ll[1];
                return c;
            }
        }
        List<City> l = cities();
        if (!l.isEmpty()) return l.get(0);
        if (useLocation()) {
            City c = new City();
            c.current = true;
            c.id = 0;
            c.name = sp.getString(K_CURRENT_NAME, ctx.getString(com.minis.weather.R.string.city_current));
            c.lat = 43.6532;
            c.lon = -79.3832;
            return c;
        }
        return null;
    }

    /**
     * 1.0.20: сделать город активным (решение владельца: тап по строке города в списке).
     * Активный город — первый в списке, «текущее местоположение» при этом выключается:
     * иначе activeCity() продолжал бы возвращать геолокацию.
     */
    public void setActiveCity(City c) {
        if (c == null) return;
        List<City> l = cities();
        List<City> out = new ArrayList<City>();
        out.add(c);
        for (City e : l) {
            if (e.id != c.id) out.add(e);
        }
        setCities(out);
        setUseLocation(false);
    }

    /** 1.0.20: активный город — это текущее местоположение (для галочки в списке). */
    public boolean isActiveCurrent() {
        return useLocation();
    }

    /** 1.0.20: этот город активен (первый в списке при выключенной геолокации). */
    public boolean isActiveCity(City c) {
        if (c == null || useLocation()) return false;
        List<City> l = cities();
        return !l.isEmpty() && l.get(0).id == c.id;
    }

    public double[] lastLocation() {
        if (!sp.contains(K_LAST_LAT) || !sp.contains(K_LAST_LON)) return null;
        float la = sp.getFloat(K_LAST_LAT, 0f);
        float lo = sp.getFloat(K_LAST_LON, 0f);
        if (la == 0f && lo == 0f) return null;
        return new double[]{la, lo};
    }

    public void setLastLocation(double lat, double lon) {
        sp.edit().putFloat(K_LAST_LAT, (float) lat).putFloat(K_LAST_LON, (float) lon).apply();
    }

    public void setCurrentName(String name) {
        if (name != null && name.length() > 0) sp.edit().putString(K_CURRENT_NAME, name).apply();
    }

    // ------------------------------------------------------------ тема

    public String themeMode() {
        return sp.getString(K_THEME_MODE, "auto");
    }

    public void setThemeMode(String m) {
        sp.edit().putString(K_THEME_MODE, m).apply();
    }

    public String themePreset() {
        return sp.getString(K_THEME_PRESET, "minis");
    }

    public void setThemePreset(String p) {
        sp.edit().putString(K_THEME_PRESET, p).apply();
    }

    /** Полярность: launcher (по умолчанию) | system | light | dark. */
    public String themeNight() {
        return com.minis.weather.theme.ThemeRules.normNight(sp.getString(K_THEME_NIGHT, "launcher"));
    }

    public void setThemeNight(String n) {
        sp.edit().putString(K_THEME_NIGHT, com.minis.weather.theme.ThemeRules.normNight(n)).apply();
    }

    /** Полноэкранный режим (скрытие системных панелей и свёрнутая капсула навигации). */
    public boolean fullscreen() {
        return sp.getBoolean(K_FULLSCREEN, false);
    }

    public void setFullscreen(boolean enabled) {
        sp.edit().putBoolean(K_FULLSCREEN, enabled).apply();
    }

    /** Масштаб шрифта интерфейса приложения, % (80..150, дефолт 100). */
    public int appFontScale() {
        return com.minis.weather.theme.FontRules.clampScale(
                sp.getInt(K_APP_FONT_SCALE, com.minis.weather.theme.FontRules.SCALE_DEFAULT));
    }

    public void setAppFontScale(int pct) {
        sp.edit().putInt(K_APP_FONT_SCALE,
                com.minis.weather.theme.FontRules.clampScale(pct)).apply();
    }

    /** Скорость анимации радара, проценты: 50|100|150|200, по умолчанию 100. */
    /** 1.0.13: радиус скругления кнопок из настроек (dp, дефолт 24, обрезка 0..24). */
    public int buttonRadius() {
        int v = sp.getInt(K_BTN_RADIUS, 24);
        if (v < 0) v = 0;
        if (v > 24) v = 24;
        return v;
    }

    public void setButtonRadius(int dp) {
        int v = dp;
        if (v < 0) v = 0;
        if (v > 24) v = 24;
        sp.edit().putInt(K_BTN_RADIUS, v).apply();
    }

    public int radarSpeed() {
        return com.minis.weather.RadarSpeed.normalize(sp.getInt(K_RADAR_SPEED, com.minis.weather.RadarSpeed.DEFAULT));
    }

    public void setRadarSpeed(int percent) {
        sp.edit().putInt(K_RADAR_SPEED, com.minis.weather.RadarSpeed.normalize(percent)).apply();
    }

    /** 1.0.15: показывать ли контур покрытия радаров (по умолчанию — да). */
    public boolean radarCoverage() {
        return sp.getBoolean(K_RADAR_COVERAGE, true);
    }

    public void setRadarCoverage(boolean on) {
        sp.edit().putBoolean(K_RADAR_COVERAGE, on).apply();
    }

    /** 1.0.24: уровень порога радара (по умолчанию — скрыть самые слабые отражения). */
    public int radarMinLevel() {
        return com.minis.weather.radar.RadarFilter.normalize(
                sp.getInt(K_RADAR_MIN, com.minis.weather.radar.RadarFilter.DEFAULT));
    }

    public void setRadarMinLevel(int level) {
        sp.edit().putInt(K_RADAR_MIN, com.minis.weather.radar.RadarFilter.normalize(level)).apply();
    }

    /**
     * 1.0.16: слой карты, выбранный пользователем. По умолчанию «Радар» —
     * поведение 1.0.15 (наблюдение + прогноз + контур покрытия). Неизвестный id
     * из старых prefs → «Радар».
     */
    public String mapLayer() {
        return com.minis.weather.radar.MapLayers.normalize(sp.getString(K_MAP_LAYER, null));
    }

    public void setMapLayer(String id) {
        sp.edit().putString(K_MAP_LAYER, com.minis.weather.radar.MapLayers.normalize(id)).apply();
    }

    // ------------------------------------------------------------ кровля (1.0.16)

    /** Порог порывов, км/ч: 5..80, дефолт 30. */
    public int roofGustKmh() {
        int v = sp.getInt(K_ROOF_GUST, com.minis.weather.roof.RoofWindow.DEFAULT_GUST_KMH);
        if (v < com.minis.weather.roof.RoofWindow.GUST_MIN_KMH) v = com.minis.weather.roof.RoofWindow.GUST_MIN_KMH;
        if (v > com.minis.weather.roof.RoofWindow.GUST_MAX_KMH) v = com.minis.weather.roof.RoofWindow.GUST_MAX_KMH;
        return v;
    }

    public void setRoofGustKmh(int v) {
        sp.edit().putInt(K_ROOF_GUST, v).apply();
    }

    /** Порог вероятности осадков, %: 0..100, дефолт 20. */
    public int roofPrecipPct() {
        int v = sp.getInt(K_ROOF_PRECIP, com.minis.weather.roof.RoofWindow.DEFAULT_PRECIP_PCT);
        if (v < 0) v = 0;
        if (v > 100) v = 100;
        return v;
    }

    public void setRoofPrecipPct(int v) {
        sp.edit().putInt(K_ROOF_PRECIP, v).apply();
    }

    /** Минимальная температура, °C: -40..30, дефолт -10. */
    public int roofTempMinC() {
        int v = sp.getInt(K_ROOF_TEMP_MIN, com.minis.weather.roof.RoofWindow.DEFAULT_TEMP_MIN_C);
        if (v < com.minis.weather.roof.RoofWindow.TEMP_MIN_C) v = com.minis.weather.roof.RoofWindow.TEMP_MIN_C;
        if (v > com.minis.weather.roof.RoofWindow.TEMP_MAX_C) v = com.minis.weather.roof.RoofWindow.TEMP_MAX_C;
        return v;
    }

    public void setRoofTempMinC(int v) {
        sp.edit().putInt(K_ROOF_TEMP_MIN, v).apply();
    }

    /** Максимальная температура, °C: 10..55, дефолт 35. */
    public int roofTempMaxC() {
        int v = sp.getInt(K_ROOF_TEMP_MAX, com.minis.weather.roof.RoofWindow.DEFAULT_TEMP_MAX_C);
        if (v < com.minis.weather.roof.RoofWindow.TEMP_HIGH_MIN_C) v = com.minis.weather.roof.RoofWindow.TEMP_HIGH_MIN_C;
        if (v > com.minis.weather.roof.RoofWindow.TEMP_HIGH_MAX_C) v = com.minis.weather.roof.RoofWindow.TEMP_HIGH_MAX_C;
        return v;
    }

    public void setRoofTempMaxC(int v) {
        sp.edit().putInt(K_ROOF_TEMP_MAX, v).apply();
    }

    /** Минимальная ощущаемая температура, °C: -40..30, дефолт -15. */
    public int roofFeelsMinC() {
        int v = sp.getInt(K_ROOF_FEELS_MIN, com.minis.weather.roof.RoofWindow.DEFAULT_FEELS_MIN_C);
        if (v < com.minis.weather.roof.RoofWindow.TEMP_MIN_C) v = com.minis.weather.roof.RoofWindow.TEMP_MIN_C;
        if (v > com.minis.weather.roof.RoofWindow.TEMP_MAX_C) v = com.minis.weather.roof.RoofWindow.TEMP_MAX_C;
        return v;
    }

    public void setRoofFeelsMinC(int v) {
        sp.edit().putInt(K_ROOF_FEELS_MIN, v).apply();
    }

    /** Максимальная ощущаемая температура, °C: 10..55, дефолт 38. */
    public int roofFeelsMaxC() {
        int v = sp.getInt(K_ROOF_FEELS_MAX, com.minis.weather.roof.RoofWindow.DEFAULT_FEELS_MAX_C);
        if (v < com.minis.weather.roof.RoofWindow.TEMP_HIGH_MIN_C) v = com.minis.weather.roof.RoofWindow.TEMP_HIGH_MIN_C;
        if (v > com.minis.weather.roof.RoofWindow.TEMP_HIGH_MAX_C) v = com.minis.weather.roof.RoofWindow.TEMP_HIGH_MAX_C;
        return v;
    }

    public void setRoofFeelsMaxC(int v) {
        sp.edit().putInt(K_ROOF_FEELS_MAX, v).apply();
    }

    /** Начало рабочих часов (0..23, дефолт 7). */
    public int roofWorkStartHour() {
        int v = sp.getInt(K_ROOF_START_H, com.minis.weather.roof.RoofWindow.DEFAULT_WORK_START_H);
        if (v < com.minis.weather.roof.RoofWindow.WORK_START_MIN_H) v = com.minis.weather.roof.RoofWindow.WORK_START_MIN_H;
        if (v > com.minis.weather.roof.RoofWindow.WORK_START_MAX_H) v = com.minis.weather.roof.RoofWindow.WORK_START_MAX_H;
        return v;
    }

    public void setRoofWorkStartHour(int v) {
        sp.edit().putInt(K_ROOF_START_H, v).apply();
    }

    /** Конец рабочих часов (1..24, дефолт 19). */
    public int roofWorkEndHour() {
        int v = sp.getInt(K_ROOF_END_H, com.minis.weather.roof.RoofWindow.DEFAULT_WORK_END_H);
        if (v < com.minis.weather.roof.RoofWindow.WORK_END_MIN_H) v = com.minis.weather.roof.RoofWindow.WORK_END_MIN_H;
        if (v > com.minis.weather.roof.RoofWindow.WORK_END_MAX_H) v = com.minis.weather.roof.RoofWindow.WORK_END_MAX_H;
        return v;
    }

    public void setRoofWorkEndHour(int v) {
        sp.edit().putInt(K_ROOF_END_H, v).apply();
    }

    // ------------------------------------------------------------ иконка виджета (1.0.16)

    /** Размер иконки виджета, %: 100..250, дефолт 115. */
    public int widgetIconSize() {
        return com.minis.weather.widget.WidgetIcon.clampSize(
                sp.getInt(K_WICON_SIZE, com.minis.weather.widget.WidgetIcon.SIZE_DEFAULT));
    }

    public void setWidgetIconSize(int v) {
        sp.edit().putInt(K_WICON_SIZE, v).apply();
    }

    /** Выступ иконки за край карточки, dp: 0..32, дефолт 16. */
    public int widgetIconOut() {
        return widgetIconOutX();
    }

    public void setWidgetIconOut(int v) {
        setWidgetIconOutX(v);
    }

    /**
     * 1.0.17: выступ иконки влево, dp (0..32). Если нового ключа ещё нет, а старый
     * w_icon_out владелец когда-то менял — берём его: настройка 1.0.16 не теряется.
     */
    public int widgetIconOutX() {
        int def = sp.contains(K_WICON_OUT)
                ? sp.getInt(K_WICON_OUT, com.minis.weather.widget.WidgetIcon.OUTX_DEFAULT)
                : com.minis.weather.widget.WidgetIcon.OUTX_DEFAULT;
        return com.minis.weather.widget.WidgetIcon.clampOutX(sp.getInt(K_WICON_OUT_X, def));
    }

    public void setWidgetIconOutX(int v) {
        sp.edit().putInt(K_WICON_OUT_X, v).apply();
    }

    /** 1.0.17: смещение иконки по вертикали, dp (-16..+32; плюс — вверх, минус — вниз). */
    public int widgetIconOutY() {
        int def = sp.contains(K_WICON_OUT)
                ? sp.getInt(K_WICON_OUT, com.minis.weather.widget.WidgetIcon.OUTY_DEFAULT)
                : com.minis.weather.widget.WidgetIcon.OUTY_DEFAULT;
        return com.minis.weather.widget.WidgetIcon.clampOutY(sp.getInt(K_WICON_OUT_Y, def));
    }

    public void setWidgetIconOutY(int v) {
        sp.edit().putInt(K_WICON_OUT_Y, v).apply();
    }

    /** 1.0.17: горизонтальный сдвиг текстового блока виджета, dp (-16..+32, шаг 4). */
    public int widgetTextShift() {
        return com.minis.weather.widget.WidgetIcon.clampText(
                sp.getInt(K_WTEXT_SHIFT, com.minis.weather.widget.WidgetIcon.TEXT_DEFAULT));
    }

    public void setWidgetTextShift(int v) {
        sp.edit().putInt(K_WTEXT_SHIFT, com.minis.weather.widget.WidgetIcon.snapText(v)).apply();
    }

    /** Прозрачность иконки виджета, %: 50..100, дефолт 85. */
    public int widgetIconAlpha() {
        return com.minis.weather.widget.WidgetIcon.clampAlpha(
                sp.getInt(K_WICON_ALPHA, com.minis.weather.widget.WidgetIcon.ALPHA_DEFAULT));
    }

    public void setWidgetIconAlpha(int v) {
        sp.edit().putInt(K_WICON_ALPHA, v).apply();
    }

    public int customBg() {
        return com.minis.weather.theme.Palette.parseHex(sp.getString(K_CUSTOM_BG, "#FF12131A"), 0xFF12131A);
    }

    public int customAccent() {
        return com.minis.weather.theme.Palette.parseHex(sp.getString(K_CUSTOM_ACCENT, "#FFB388FF"), 0xFFB388FF);
    }

    // ------------------------------------------------------------ виджет

    public boolean[] widgetFields() {
        boolean[] on = new boolean[WidgetRender.FIELDS.length];
        for (int i = 0; i < on.length; i++) {
            String f = WidgetRender.FIELDS[i];
            on[i] = sp.getBoolean("w_" + f, WidgetRender.isDefault(f));
        }
        return on;
    }

    // ------------------------------------------------------------ дождь

    public boolean rainEnabled() {
        return sp.getBoolean(K_RAIN_ON, false);
    }

    public double rainThreshold() {
        int t = sp.getInt(K_RAIN_THRESHOLD, 1);
        return t / 10.0; // храним в 0.1 мм: 1 → 0.1 мм за 15 минут (~0.4 мм/ч, ловит и снег, и дождь)
    }

    public void setRainThresholdTenths(int tenths) {
        sp.edit().putInt(K_RAIN_THRESHOLD, tenths).apply();
    }

    public int refreshMinutes() {
        int m = sp.getInt(K_REFRESH_MIN, 30);
        if (m < 15) m = 15;
        return m;
    }

    // ------------------------------------------------------------ кэш

    private File cacheFile(String name) {
        File dir = new File(ctx.getFilesDir(), "cache");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, name + ".txt");
    }

    /** Тело из кэша, если моложе ttlMs, иначе null. */
    public String cacheRead(String name, long ttlMs) {
        long ts = sp.getLong("ts_" + name, 0L);
        if (ts == 0L) return null;
        if (System.currentTimeMillis() - ts > ttlMs) return null;
        File f = cacheFile(name);
        if (!f.exists()) return null;
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void cacheWrite(String name, String body) {
        File target = cacheFile(name);
        File tmp = new File(target.getParentFile(), name + ".txt.tmp." + Thread.currentThread().getId());
        FileOutputStream out = null;
        boolean written = false;
        try {
            out = new FileOutputStream(tmp);
            out.write(body.getBytes("UTF-8"));
            out.flush();
            written = true;
        } catch (Exception ignored) {
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        }
        if (!written) {
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(target)) {
            target.delete();
            if (!tmp.renameTo(target)) {
                tmp.delete();
                return;
            }
        }
        sp.edit().putLong("ts_" + name, System.currentTimeMillis()).apply();
    }

    public long cacheTs(String name) {
        return sp.getLong("ts_" + name, 0L);
    }

    /**
     * 1.0.15: запомнить Cache-Control: max-age ответа (секунды) — по нему считается
     * TTL кэша GetCapabilities радара (GeoMet отдаёт max-age=360).
     */
    public void cacheNote(String name, int maxAgeSec) {
        try {
            sp.edit().putInt("ma_" + name, maxAgeSec).apply();
        } catch (Exception ignored) {
        }
    }

    /** max-age последнего ответа, секунды; -1 — заголовка не было. */
    public int cacheMaxAge(String name) {
        return sp.getInt("ma_" + name, -1);
    }

    /** Виды кэша, которые пишутся на каждый город (Fetchers.key). */
    public static final String[] CITY_KINDS = {
            "forecast", "alerts", "minutely", "citypage", "aqhiobs", "aqhifcst"
    };

    /** Удалить файл кэша и его отметку времени. */
    public void cacheRemove(String name) {
        try {
            File f = cacheFile(name);
            if (f.exists()) f.delete();
            sp.edit().remove("ts_" + name).apply();
        } catch (Exception ignored) {
        }
    }

    /** Удалить весь кэш города (при удалении города из списка). */
    public void cacheRemoveCity(String cityKey) {
        for (int i = 0; i < CITY_KINDS.length; i++) cacheRemove(CITY_KINDS[i] + "_" + cityKey);
    }

    /**
     * Уборка кэша: удалить файлы старше maxAgeMs (и их отметки времени).
     * Вызывается один раз за запуск приложения в фоне.
     */
    public int cachePurgeOld(long maxAgeMs) {
        int n = 0;
        try {
            File dir = new File(ctx.getFilesDir(), "cache");
            File[] files = dir.listFiles();
            if (files == null) return 0;
            long now = System.currentTimeMillis();
            android.content.SharedPreferences.Editor e = sp.edit();
            for (int i = 0; i < files.length; i++) {
                File f = files[i];
                if (!f.isFile()) continue;
                if (now - f.lastModified() <= maxAgeMs) continue;
                String nm = f.getName();
                if (nm.endsWith(".txt")) e.remove("ts_" + nm.substring(0, nm.length() - 4));
                if (f.delete()) n++;
            }
            e.apply();
        } catch (Exception ignored) {
        }
        return n;
    }
}
