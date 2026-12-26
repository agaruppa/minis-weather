package com.minis.weather.radar;

import java.util.Locale;

/**
 * 1.0.15: сборка URL для радара ECCC GeoMet (WMS 1.3.0) — чистый Java, без android.*.
 *
 * <p>Правила (по документации GeoMet / WMS 1.3.0):
 * <ul>
 *   <li>WIDTH/HEIGHT — физические пиксели экрана: css × dpr (иначе WebView растягивает
 *       картинку и радар мылится); лимит сервиса MaxWidth/MaxHeight = 16384.</li>
 *   <li>{@code INTERPOLATION=TRUE} — вендорский параметр GeoMet: ресемплинг на сервере
 *       (без него картинка пиксельная). Для радара рекомендован в readme_radar_geomet.</li>
 *   <li>CRS=EPSG:3857 → порядок осей easting,northing, значит BBOX = minx,miny,maxx,maxy
 *       (перестановка lat/lon в WMS 1.3.0 касается EPSG:4326, не 3857).</li>
 *   <li>Никаких «пробивных» параметров кэша (no-cache/cache-buster): политика GeoMet
 *       требует уважать Cache-Control: max-age=360.</li>
 *   <li>Один запрос = один слой: GeoMet не принимает LAYERS через запятую.</li>
 * </ul>
 */
public final class RadarUrls {

    /** Точка входа GeoMet WMS. */
    public static final String WMS = "https://geo.weather.gc.ca/geomet";

    /** Радар: дождь (mm/h) и снег (cm/h), композит 1 км — лучшего разрешения в GeoMet нет. */
    public static final String LAYER_RAIN = "RADAR_1KM_RRAI";
    public static final String STYLE_RAIN = "Radar-Rain";
    public static final String LAYER_SNOW = "RADAR_1KM_RSNO";
    public static final String STYLE_SNOW = "Radar-Snow";
    /** 1.0.20: единицы шкалы радара (один источник для легенды и подписи): дождь мм/ч, снег см/ч. */
    public static final String UNITS_RAIN = "mm/h";
    public static final String UNITS_SNOW = "cm/h";

    /**
     * Прогноз (экстраполяция) радара на час вперёд: отдельные слои GeoMet, у них своё
     * Dimension времени (окно +72 минуты, шаг 6 минут, default = текущий кадр).
     * Стиль тот же, что у наблюдённого слоя — палитра сопоставима, отличие показывает
     * подпись «прогноз» в UI (см. RadarFrames.forecastFrames).
     */
    public static final String LAYER_RAIN_FC = "Radar_1km_RainPrecipRate-Extrapolation";
    public static final String STYLE_RAIN_FC = "Radar-Rain";
    public static final String LAYER_SNOW_FC = "Radar_1km_SnowPrecipRate-Extrapolation";
    public static final String STYLE_SNOW_FC = "Radar-Snow";

    /**
     * Контур покрытия радаров (INV: серым полупрозрачным залито то, что ВНЕ покрытия,
     * покрытая зона прозрачна). У слоя тоже есть Dimension времени (окно 3 часа, шаг 6 мин,
     * default = текущий кадр) — будущих кадров нет, поэтому для прогнозных кадров берётся
     * default, а не время кадра.
     */
    public static final String LAYER_COVERAGE_RAIN = "RADAR_COVERAGE_RRAI.INV";
    public static final String LAYER_COVERAGE_SNOW = "RADAR_COVERAGE_RSNO.INV";
    /** Светло-серый (181,181,181,128) — читается на тёмной теме. */
    public static final String STYLE_COVERAGE_LIGHT = "Radar-Coverage_Inv-LightGray";
    /** Тёмно-серый (165,165,165,128) — вариант для светлой темы. */
    public static final String STYLE_COVERAGE_DARK = "Radar-Coverage_Inv-DarkGray";

    /** MaxWidth/MaxHeight сервиса из GetCapabilities. */
    public static final int MAX_PIXELS = 16384;

    /** Разумный потолок плотности: больше 4 физических пикселей на CSS-пиксель не бывает. */
    public static final double MAX_DPR = 4.0;

    private RadarUrls() {
    }

    /**
     * GetCapabilities одного слоя: с {@code LAYERS=} GeoMet отдаёт ~21 КБ вместо 39 МБ
     * общего документа, а &lt;Dimension name="time"&gt; слоя в нём тот же.
     */
    public static String capsUrl(String layer) {
        return WMS + "?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetCapabilities&LAYERS=" + layer;
    }

    /** Физический размер картинки: round(css × dpr), в пределах 1..16384. */
    public static int pixels(double css, double dpr) {
        double d = dpr;
        if (!(d > 0)) d = 1.0;
        if (d > MAX_DPR) d = MAX_DPR;
        double v = css * d;
        if (!(v > 1)) return 1;
        long r = Math.round(v);
        if (r > MAX_PIXELS) r = MAX_PIXELS;
        return (int) r;
    }

    /** BBOX в метрах EPSG:3857, с нормализацией порядка и 6 знаками (доли миллиметра). */
    public static String bbox(double minx, double miny, double maxx, double maxy) {
        double x0 = Math.min(minx, maxx);
        double x1 = Math.max(minx, maxx);
        double y0 = Math.min(miny, maxy);
        double y1 = Math.max(miny, maxy);
        return String.format(Locale.US, "%.6f,%.6f,%.6f,%.6f", x0, y0, x1, y1);
    }

    /**
     * GetMap одной картинки на кадр для всего видимого экстента (imageOverlay, не сетка
     * тайлов: пакетная загрузка тайлов политикой GeoMet запрещена).
     *
     * @param layer  RADAR_1KM_RRAI / RADAR_1KM_RSNO
     * @param style  Radar-Rain / Radar-Snow
     * @param minx   запад BBOX в метрах EPSG:3857
     * @param miny   юг BBOX в метрах EPSG:3857
     * @param maxx   восток BBOX в метрах EPSG:3857
     * @param maxy   север BBOX в метрах EPSG:3857
     * @param cssW   ширина видимой области в CSS-пикселях (dp)
     * @param cssH   высота видимой области в CSS-пикселях (dp)
     * @param dpr    devicePixelRatio (плотность экрана)
     * @param timeMs время кадра, epoch millis (UTC)
     */
    public static String getMapUrl(String layer, String style,
                                   double minx, double miny, double maxx, double maxy,
                                   double cssW, double cssH, double dpr, long timeMs) {
        return build(layer, style, minx, miny, maxx, maxy, cssW, cssH, dpr, timeMs, true);
    }

    /** Слой прогноза для типа осадков: дождь → дождь, снег → снег. */
    public static String forecastLayer(boolean snow) {
        return snow ? LAYER_SNOW_FC : LAYER_RAIN_FC;
    }

    /** Стиль слоя прогноза для типа осадков. */
    public static String forecastStyle(boolean snow) {
        return snow ? STYLE_SNOW_FC : STYLE_RAIN_FC;
    }

    /** Слой контура покрытия для типа осадков. */
    public static String coverageLayer(boolean snow) {
        return snow ? LAYER_COVERAGE_SNOW : LAYER_COVERAGE_RAIN;
    }

    /**
     * Стиль контура покрытия под тему карты: на тёмной — LightGray (181,181,181,128),
     * на светлой — DarkGray (165,165,165,128). Оба проверены на живом сервисе.
     */
    public static String coverageStyle(boolean darkTheme) {
        return darkTheme ? STYLE_COVERAGE_LIGHT : STYLE_COVERAGE_DARK;
    }

    /**
     * GetMap контура покрытия. Отличие от {@link #getMapUrl} — БЕЗ {@code INTERPOLATION}:
     * слой маски дискретный, и GeoMet на INTERPOLATION=TRUE отвечает ServiceException
     * locator="interpolation" («Resampling not supported»). Остальные параметры те же.
     */
    public static String coverageMapUrl(boolean snow, boolean darkTheme,
                                        double minx, double miny, double maxx, double maxy,
                                        double cssW, double cssH, double dpr, long timeMs) {
        return build(coverageLayer(snow), coverageStyle(darkTheme),
                minx, miny, maxx, maxy, cssW, cssH, dpr, timeMs, false);
    }

    /**
     * 1.0.16: GetMap произвольного слоя GeoMet (слои карты: ветер, порывы, осадки,
     * молнии, предупреждения). Правила те же, что у радара, но:
     * {@code INTERPOLATION=TRUE} передаётся только если слой его допускает (правило
     * GeoMet: лишь радарные RADAR_1KM_*), а {@code TIME} — только если у слоя есть
     * Dimension времени (у Current-Alerts его нет вовсе).
     *
     * @param interpolation передавать ли INTERPOLATION=TRUE
     * @param withTime      передавать ли TIME (false — параметр не добавляется вовсе)
     * @param timeMs        время кадра, epoch millis (игнорируется при withTime=false)
     */
    public static String layerMapUrl(String layer, String style,
                                     double minx, double miny, double maxx, double maxy,
                                     double cssW, double cssH, double dpr,
                                     long timeMs, boolean interpolation, boolean withTime) {
        return build(layer, style, minx, miny, maxx, maxy, cssW, cssH, dpr, timeMs,
                interpolation, withTime);
    }

    private static String build(String layer, String style,
                                double minx, double miny, double maxx, double maxy,
                                double cssW, double cssH, double dpr, long timeMs,
                                boolean interpolation) {
        return build(layer, style, minx, miny, maxx, maxy, cssW, cssH, dpr, timeMs,
                interpolation, true);
    }

    private static String build(String layer, String style,
                                double minx, double miny, double maxx, double maxy,
                                double cssW, double cssH, double dpr, long timeMs,
                                boolean interpolation, boolean withTime) {
        int w = pixels(cssW, dpr);
        int h = pixels(cssH, dpr);
        return WMS + "?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap"
                + "&LAYERS=" + layer + "&STYLES=" + style
                + "&FORMAT=image/png&TRANSPARENT=true&CRS=EPSG:3857"
                + "&WIDTH=" + w + "&HEIGHT=" + h
                + "&BBOX=" + bbox(minx, miny, maxx, maxy)
                + (withTime ? "&TIME=" + RadarFrames.isoUtc(timeMs) : "")
                + (interpolation ? "&INTERPOLATION=TRUE" : "");
    }
}
