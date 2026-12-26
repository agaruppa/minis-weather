package com.minis.weather.radar;

/**
 * 1.0.16: реестр слоёв карты (GeoMet WMS 1.3.0, EPSG:3857). Чистая Java — без android.*.
 *
 * <p>Проверенные правила GeoMet (живые GetCapabilities/GetMap 2026-12-25):
 * <ul>
 *   <li>{@code INTERPOLATION=TRUE} — только радарным слоям (RADAR_1KM_*); у HRDPS, молний,
 *       предупреждений и контура покрытия он даёт ServiceException.</li>
 *   <li>{@code TIME} — из {@code <Dimension name="time">} слоя; у Current-Alerts измерения
 *       времени нет вовсе, поэтому TIME не передаётся.</li>
 *   <li>HRDPS — почасовой Dimension, горизонт ~2 суток: берём последний кадр ≤ now.</li>
 *   <li>Молнии — окно 3 часа, шаг 10 минут.</li>
 *   <li>В одном запросе — только один слой ({@code LAYERS}).</li>
 * </ul>
 *
 * <p>Имена слоёв сверены с живым GetCapabilities (title в скобках):
 * {@code HRDPS.CONTINENTAL_WSPD} (Wind speed at 10m), {@code HRDPS.CONTINENTAL_WGE}
 * (Wind gust estimate at 10m), {@code HRDPS.CONTINENTAL.DIAG_PR_PT1H} (Precipitation —
 * 1-hour accumulation), {@code Lightning_2.5km_Density}, {@code Current-Alerts}.
 */
public final class MapLayers {

    public static final String ID_RADAR = "radar";
    public static final String ID_WIND = "wind";
    public static final String ID_GUST = "gust";
    public static final String ID_PRECIP = "precip";
    public static final String ID_LIGHTNING = "lightning";
    public static final String ID_ALERTS = "alerts";

    /** Слой карты. Для радара поля layer/style пустые — у него свой путь кадров и прогноза. */
    public static final class Spec {
        public final String id;
        public final String layer;
        public final String style;
        /** Передавать ли TIME (Dimension слоя). */
        public final boolean useTime;
        /** Передавать ли INTERPOLATION=TRUE (только радар). */
        public final boolean interpolation;
        /** Особый радарный путь: кадры, прогноз, контур покрытия, анимация. */
        public final boolean radar;
        /** Шаг сетки кадров по умолчанию, если Dimension не разобрался. */
        public final long defaultStepMs;
        /** Прозрачность оверлея поверх базовой карты. */
        public final double opacity;
        /**
         * 1.0.20: единицы измерения слоя — один источник для подписи легенды
         * (MapLayers → LegendUrls → map.js). У радара зависит от продукта (мм/ч дождь,
         * см/ч снег) — см. {@link LegendUrls#units(String, boolean)}.
         */
        public final String units;

        Spec(String id, String layer, String style, boolean useTime, boolean interpolation,
             boolean radar, long defaultStepMs, double opacity, String units) {
            this.id = id;
            this.layer = layer;
            this.style = style;
            this.useTime = useTime;
            this.interpolation = interpolation;
            this.radar = radar;
            this.defaultStepMs = defaultStepMs;
            this.opacity = opacity;
            this.units = units;
        }
    }

    private static final long HOUR_MS = 60L * 60L * 1000L;
    private static final long MIN10_MS = 10L * 60L * 1000L;

    private static final Spec[] ALL = {
            new Spec(ID_RADAR, RadarUrls.LAYER_RAIN, "", false, true, true, RadarFrames.STEP_MS, 1.0, ""),
            new Spec(ID_WIND, "HRDPS.CONTINENTAL_WSPD", "WINDSPEEDKMH-LINEAR", true, false, false, HOUR_MS, 0.55, "km/h"),
            new Spec(ID_GUST, "HRDPS.CONTINENTAL_WGE", "GUST_MS2KMH-LINEAR", true, false, false, HOUR_MS, 0.55, "km/h"),
            new Spec(ID_PRECIP, "HRDPS.CONTINENTAL.DIAG_PR_PT1H", "PRECIPMM-LINEAR", true, false, false, HOUR_MS, 0.70, "mm"),
            new Spec(ID_LIGHTNING, "Lightning_2.5km_Density", "Lightning", true, false, false, MIN10_MS, 0.85, ""),
            new Spec(ID_ALERTS, "Current-Alerts", "Current-Alerts", false, false, false, 0, 0.85, ""),
    };

    private MapLayers() {
    }

    /** Все слои в порядке показа в списке (первый — «Радар»). */
    public static Spec[] all() {
        Spec[] out = new Spec[ALL.length];
        System.arraycopy(ALL, 0, out, 0, ALL.length);
        return out;
    }

    /** Слой по id; неизвестный/пустой id → «Радар» (поведение 1.0.15 по умолчанию). */
    public static Spec byId(String id) {
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].id.equals(id)) return ALL[i];
        }
        return ALL[0];
    }

    public static Spec byLayerName(String layer) {
        if (layer == null) return null;
        for (int i = 0; i < ALL.length; i++) {
            if (layer.equals(ALL[i].layer)) return ALL[i];
        }
        return null;
    }

    public static boolean isValid(String id) {
        return id != null && byId(id).id.equals(id);
    }

    /** Нормализованный id (неизвестный → «radar»). */
    public static String normalize(String id) {
        return byId(id).id;
    }

    /** Шаг кадров по умолчанию для слоя WMS; 0 — слой без времени. */
    public static long defaultStepMs(String layer) {
        Spec s = byLayerName(layer);
        return s == null ? 0 : s.defaultStepMs;
    }

    /** Передавать ли INTERPOLATION для слоя WMS (правило GeoMet: только радар). */
    public static boolean allowsInterpolation(String layer) {
        Spec s = byLayerName(layer);
        return s != null && s.interpolation;
    }

    /** Нужен ли TIME для слоя WMS. */
    public static boolean usesTime(String layer) {
        Spec s = byLayerName(layer);
        return s == null || s.useTime;
    }

    /** 1.0.20: единицы слоя из реестра (для радара — см. LegendUrls.units). */
    public static String units(String id) {
        return byId(id).units;
    }

    /** Безопасное имя файла кэша GetCapabilities для слоя GeoMet. */
    public static String capsName(String layer) {
        StringBuilder b = new StringBuilder("geomet_caps_l_");
        if (layer != null) {
            for (int i = 0; i < layer.length(); i++) {
                char c = layer.charAt(i);
                boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                        || (c >= '0' && c <= '9');
                b.append(ok ? Character.toLowerCase(c) : '_');
            }
        }
        return b.toString();
    }
}
