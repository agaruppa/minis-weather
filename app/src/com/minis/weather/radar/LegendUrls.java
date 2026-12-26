package com.minis.weather.radar;

/**
 * 1.0.18: URL легенды слоя карты (GeoMet WMS 1.3.0, GetLegendGraphic) — чистый Java,
 * без android.*, под тестами.
 *
 * <p>Проверено на живом сервисе (2026-12-25):
 * <ul>
 *   <li>{@code STYLE=} обязателен: без него (или с чужим стилем) GeoMet отвечает
 *       ServiceException. Стиль берётся тот же, которым рисуется сам слой (иначе шкала
 *       легенды не совпадает с цветами карты): ветер — WINDSPEEDKMH-LINEAR (км/ч),
 *       порывы — GUST_MS2KMH-LINEAR (км/ч), осадки — PRECIPMM-LINEAR (мм),
 *       молнии — Lightning, предупреждения — Current-Alerts (категории).</li>
 *   <li>Радар: легенда наблюдённого продукта — RADAR_1KM_RRAI / Radar-Rain
 *       (111×413, шкала мм/ч) и RADAR_1KM_RSNO / Radar-Snow; у слоёв прогноза
 *       (Extrapolation) своя легенда не нужна — палитра та же.</li>
 *   <li>{@code SLD_VERSION=1.1.0} — иначе часть стилей отдаёт 400.</li>
 * </ul>
 */
public final class LegendUrls {

    /** Точка входа GeoMet WMS. */
    public static final String WMS = RadarUrls.WMS;

    /** Формат картинки легенды. */
    public static final String FORMAT = "image/png";

    /** Версия SLD: без неё часть стилей отвечает ошибкой. */
    public static final String SLD_VERSION = "1.1.0";

    private LegendUrls() {
    }

    /** Слой легенды для id слоя карты (радар → наблюдённый продукт: дождь/снег). */
    public static String legendLayer(String id, boolean snow) {
        String nid = MapLayers.normalize(id);
        if (MapLayers.ID_RADAR.equals(nid)) {
            return snow ? RadarUrls.LAYER_SNOW : RadarUrls.LAYER_RAIN;
        }
        return MapLayers.byId(nid).layer;
    }

    /** Стиль легенды: тот же, которым нарисован слой на карте (иначе шкала врёт). */
    public static String legendStyle(String id, boolean snow) {
        String nid = MapLayers.normalize(id);
        if (MapLayers.ID_RADAR.equals(nid)) {
            return snow ? RadarUrls.STYLE_SNOW : RadarUrls.STYLE_RAIN;
        }
        return MapLayers.byId(nid).style;
    }

    /**
     * 1.0.20: единицы измерения активного слоя — из того же реестра, что и сама шкала
     * (MapLayers). Радар: дождь — мм/ч (RADAR_1KM_RRAI), снег — см/ч (RADAR_1KM_RSNO).
     * Нужны, чтобы подпись единиц не залипала от предыдущего слоя.
     */
    public static String units(String id, boolean snow) {
        String nid = MapLayers.normalize(id);
        if (MapLayers.ID_RADAR.equals(nid)) {
            return snow ? RadarUrls.UNITS_SNOW : RadarUrls.UNITS_RAIN;
        }
        return MapLayers.byId(nid).units;
    }

    /**
     * 1.0.20: подпись панели легенды «имя слоя · единицы». Одна строка на слой:
     * пара (layer, style, units) берётся из одного места, поэтому при переключении
     * дождь ↔ снег ↔ другой слой ни шкала, ни единицы не остаются от прошлого слоя.
     */
    public static String legendTitle(String title, String id, boolean snow) {
        String u = units(id, snow);
        if (title == null) title = "";
        return u.length() == 0 ? title : title + " \u00b7 " + u;
    }

    /** URL легенды активного слоя карты. */
    public static String legendUrl(String id, boolean snow) {
        return url(legendLayer(id, snow), legendStyle(id, snow));
    }

    /**
     * URL GetLegendGraphic. {@code STYLE=} передаётся всегда (явно, даже пустым —
     * так его видно в тестах и в логе), {@code SLD_VERSION} — тоже.
     */
    public static String url(String layer, String style) {
        StringBuilder b = new StringBuilder(WMS);
        b.append("?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetLegendGraphic");
        b.append("&SLD_VERSION=").append(SLD_VERSION);
        b.append("&LAYER=").append(enc(layer));
        b.append("&STYLE=").append(enc(style));
        b.append("&FORMAT=").append(FORMAT);
        return b.toString();
    }

    /**
     * Безопасное имя файла кэша легенды: только [a-z0-9_] (слой + стиль).
     * Одинаковые имена у разных стилей невозможны — стиль входит в имя.
     */
    public static String cacheName(String layer, String style) {
        StringBuilder b = new StringBuilder("legend_");
        appendSafe(b, layer);
        b.append('_');
        appendSafe(b, style);
        return b.toString();
    }

    private static void appendSafe(StringBuilder b, String s) {
        if (s == null) return;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9');
            b.append(ok ? Character.toLowerCase(c) : '_');
        }
    }

    /**
     * URL-кодирование параметра запроса (без java.net.URLEncoder, чтобы не тащить
     * обработку '+' → пробел: имена слоёв и стилей её не требуют).
     */
    public static String enc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            if (safe) {
                b.append(c);
            } else {
                b.append('%');
                String h = Integer.toHexString(c & 0xFF).toUpperCase(java.util.Locale.US);
                if (h.length() < 2) b.append('0');
                b.append(h);
            }
        }
        return b.toString();
    }
}
