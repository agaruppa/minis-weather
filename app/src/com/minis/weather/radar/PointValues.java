package com.minis.weather.radar;

import java.util.Locale;

/**
 * 1.0.18: «значение в точке» — GetFeatureInfo активного слоя карты и разбор ответа.
 * Чистый Java (без android.*), поэтому проверяется тестами без устройства.
 *
 * <p>Проверено на живом GeoMet (2026-12-25):
 * <ul>
 *   <li>WMS 1.3.0 + {@code CRS=EPSG:3857}, {@code I}/{@code J} — столбец/строка в
 *       пикселях ЗАПРОСА (WIDTH×HEIGHT), J считается сверху. BBOX тот же, что у
 *       картинки слоя, поэтому точка попадает точно в ту же ячейку сетки.</li>
 *   <li>{@code STYLE=} (единственное число) — тот стиль, что и у слоя, иначе класс
 *       приходит в других единицах (по умолчанию у ветра kts, у нас km/h).</li>
 *   <li>{@code INFO_FORMAT=application/json}: {@code features[0].properties.value} —
 *       ветер/порывы в м/с, осадки в мм, радар в мм/ч, молнии — плотность;
 *       {@code class} — подпись класса; у предупреждений {@code alert_text_en}.</li>
 *   <li>Пустой {@code features} — нет данных: у молний это «нет гроз», у
 *       предупреждений — «предупреждений нет», у остальных — «нет данных».</li>
 * </ul>
 *
 * <p>Единицы результата ({@link Result#value}) — уже те, что показываются в плашке:
 * ветер/порывы в км/ч (м/с × 3.6), осадки в мм, радар в мм/ч.
 */
public final class PointValues {

    /** Нет данных (сеть, ошибка, пустой ответ). */
    public static final int KIND_NONE = 0;
    /** Ветер, км/ч. */
    public static final int KIND_WIND = 1;
    /** Порывы, км/ч. */
    public static final int KIND_GUST = 2;
    /** Осадки (1 ч), мм. */
    public static final int KIND_PRECIP = 3;
    /** Радар, мм/ч. */
    public static final int KIND_RADAR = 4;
    /** Молнии: значение плотности. */
    public static final int KIND_LIGHTNING = 5;
    /** Молнии: гроз нет. */
    public static final int KIND_LIGHTNING_NONE = 6;
    /** Предупреждение: текст в {@link Result#text}. */
    public static final int KIND_ALERT = 7;
    /** Предупреждений нет. */
    public static final int KIND_ALERT_NONE = 8;

    /** Предел длины текста предупреждения в плашке. */
    public static final int ALERT_MAX = 160;

    /** Результат разбора: вид + число (в единицах показа) + текст (для предупреждений). */
    public static final class Result {
        public final int kind;
        public final double value;
        public final String text;

        public Result(int kind, double value, String text) {
            this.kind = kind;
            this.value = value;
            this.text = text;
        }

        public boolean hasValue() {
            return kind == KIND_WIND || kind == KIND_GUST || kind == KIND_PRECIP
                    || kind == KIND_RADAR || kind == KIND_LIGHTNING;
        }
    }

    private PointValues() {
    }

    /**
     * Столбец X в пикселях запроса по доле fx (0 — левый край, 1 — правый).
     * Ограничение 0..width-1: край карты не должен давать I=width (сервер ответит ошибкой).
     */
    public static int pixelX(double fx, int width) {
        return clampPix(fx, width);
    }

    /** Строка Y в пикселях запроса по доле fy (0 — верх, 1 — низ). */
    public static int pixelY(double fy, int height) {
        return clampPix(fy, height);
    }

    private static int clampPix(double f, int size) {
        if (size < 1) return 0;
        if (!(f > 0)) return 0;
        if (f >= 1) return size - 1;
        int v = (int) Math.round(f * size);
        if (v < 0) v = 0;
        if (v > size - 1) v = size - 1;
        return v;
    }

    /**
     * Слой и стиль для GetFeatureInfo активного слоя карты: у радара — наблюдённый
     * продукт (дождь/снег), у остальных — их собственные слой и стиль.
     */
    public static String queryLayer(String id, boolean snow) {
        return LegendUrls.legendLayer(id, snow);
    }

    /**
     * Слой для GetFeatureInfo с учётом прогнозного кадра радара: на экстраполяции
     * запрашиваем слой прогноза (у наблюдённого слоя будущих времён нет).
     */
    public static String queryLayer(String id, boolean snow, boolean forecast) {
        String nid = MapLayers.normalize(id);
        if (MapLayers.ID_RADAR.equals(nid) && forecast) {
            return RadarUrls.forecastLayer(snow);
        }
        return queryLayer(id, snow);
    }

    public static String queryStyle(String id, boolean snow) {
        return LegendUrls.legendStyle(id, snow);
    }

    /** Передавать ли TIME в GetFeatureInfo (у предупреждений измерения времени нет). */
    public static boolean queryWithTime(String id) {
        String nid = MapLayers.normalize(id);
        return MapLayers.ID_RADAR.equals(nid) || MapLayers.byId(nid).useTime;
    }

    /**
     * URL GetFeatureInfo ровно для той картинки, что сейчас на экране.
     *
     * @param cssW/cssH размер WebView в CSS-пикселях (dp)
     * @param dpr       devicePixelRatio
     * @param fx/fy     доля точки внутри видимого экстента (0..1)
     * @param timeMs    время кадра (epoch millis), игнорируется при withTime=false
     */
    public static String featureInfoUrl(String layer, String style,
                                        double minx, double miny, double maxx, double maxy,
                                        double cssW, double cssH, double dpr,
                                        double fx, double fy, long timeMs, boolean withTime) {
        int w = RadarUrls.pixels(cssW, dpr);
        int h = RadarUrls.pixels(cssH, dpr);
        int x = pixelX(fx, w);
        int y = pixelY(fy, h);
        StringBuilder b = new StringBuilder(RadarUrls.WMS);
        b.append("?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetFeatureInfo");
        b.append("&LAYERS=").append(LegendUrls.enc(layer));
        b.append("&QUERY_LAYERS=").append(LegendUrls.enc(layer));
        // STYLES= (мн. ч.) GeoMet игнорирует, решает STYLE= — передаём оба, чтобы
        // класс приходил в тех же единицах, что шкала слоя
        b.append("&STYLES=").append(LegendUrls.enc(style));
        b.append("&STYLE=").append(LegendUrls.enc(style));
        b.append("&FORMAT=").append(LegendUrls.FORMAT);
        b.append("&INFO_FORMAT=application/json&FEATURE_COUNT=1");
        b.append("&CRS=EPSG:3857");
        b.append("&WIDTH=").append(w).append("&HEIGHT=").append(h);
        b.append("&BBOX=").append(RadarUrls.bbox(minx, miny, maxx, maxy));
        b.append("&I=").append(x).append("&J=").append(y);
        if (withTime && timeMs > 0) b.append("&TIME=").append(RadarFrames.isoUtc(timeMs));
        return b.toString();
    }

    /** Разбор ответа GetFeatureInfo для слоя id. Никогда не возвращает null. */
    public static Result parse(String id, String json) {
        String nid = MapLayers.normalize(id);
        if (json == null || json.length() == 0) return none(nid);
        if (!hasFeature(json)) return none(nid);
        if (MapLayers.ID_ALERTS.equals(nid)) {
            String t = string(json, "alert_text_en");
            if (empty(t)) t = string(json, "alert_text_fr");
            if (empty(t)) t = string(json, "alert_name_en");
            if (empty(t)) t = string(json, "alert_name_fr");
            if (empty(t)) t = string(json, "alert_short_name_en");
            if (empty(t)) return new Result(KIND_ALERT_NONE, 0, null);
            return new Result(KIND_ALERT, 0, cut(flat(t), ALERT_MAX));
        }
        if (!hasNumber(json, "value")) return none(nid);
        double v = number(json, "value");
        if (Double.isNaN(v) || Double.isInfinite(v)) return none(nid);
        if (MapLayers.ID_WIND.equals(nid)) return new Result(KIND_WIND, v * 3.6, null);
        if (MapLayers.ID_GUST.equals(nid)) return new Result(KIND_GUST, v * 3.6, null);
        if (MapLayers.ID_PRECIP.equals(nid)) return new Result(KIND_PRECIP, v, null);
        if (MapLayers.ID_LIGHTNING.equals(nid)) return new Result(KIND_LIGHTNING, v, null);
        return new Result(KIND_RADAR, v, null);
    }

    private static Result none(String nid) {
        if (MapLayers.ID_LIGHTNING.equals(nid)) return new Result(KIND_LIGHTNING_NONE, 0, null);
        if (MapLayers.ID_ALERTS.equals(nid)) return new Result(KIND_ALERT_NONE, 0, null);
        return new Result(KIND_NONE, 0, null);
    }

    // ---------------------------------------------------------------- мини-разбор JSON
    // Полноценный парсер не нужен: FEATURE_COUNT=1, ответ GeoMet — плоский объект
    // properties с числами и строками. Нужны только «есть ли feature», число value и
    // строковые поля предупреждения.

    /** Есть ли в ответе хотя бы один feature (пустой массив features = нет данных). */
    public static boolean hasFeature(String json) {
        int k = json.indexOf("\"features\"");
        if (k < 0) return false;
        int b = json.indexOf('[', k);
        if (b < 0) return false;
        int i = b + 1;
        while (i < json.length() && isWs(json.charAt(i))) i++;
        if (i >= json.length()) return false;
        return json.charAt(i) != ']';
    }

    /** Есть ли числовое поле key. */
    public static boolean hasNumber(String json, String key) {
        return numPos(json, key) >= 0;
    }

    /** Числовое поле key; NaN, если поля нет. */
    public static double number(String json, String key) {
        int p = numPos(json, key);
        if (p < 0) return Double.NaN;
        int end = p;
        while (end < json.length()) {
            char c = json.charAt(end);
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') end++;
            else break;
        }
        try {
            return Double.parseDouble(json.substring(p, end));
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    /** Позиция начала числа после "key" : (или -1). */
    private static int numPos(String json, String key) {
        int v = valuePos(json, key);
        if (v < 0 || v >= json.length()) return -1;
        char c = json.charAt(v);
        if (c == '-' || (c >= '0' && c <= '9')) return v;
        return -1;
    }

    /** Строковое поле key (с раскодированием \\n \\" \\uXXXX); null, если поля нет. */
    public static String string(String json, String key) {
        int v = valuePos(json, key);
        if (v < 0 || v >= json.length() || json.charAt(v) != '"') return null;
        StringBuilder b = new StringBuilder();
        int i = v + 1;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') return b.toString();
            if (c == '\\' && i + 1 < json.length()) {
                char e = json.charAt(i + 1);
                i += 2;
                if (e == 'n') b.append('\n');
                else if (e == 't') b.append('\t');
                else if (e == 'r') b.append('\r');
                else if (e == 'b') b.append('\b');
                else if (e == 'f') b.append('\f');
                else if (e == 'u' && i + 4 <= json.length()) {
                    try {
                        b.append((char) Integer.parseInt(json.substring(i, i + 4), 16));
                    } catch (RuntimeException ex) {
                        b.append('?');
                    }
                    i += 4;
                } else b.append(e);
                continue;
            }
            b.append(c);
            i++;
        }
        return b.toString();
    }

    /** Позиция значения после "key" : (пробелы пропущены); -1, если ключа нет. */
    private static int valuePos(String json, String key) {
        String pat = "\"" + key + "\"";
        int from = 0;
        while (true) {
            int k = json.indexOf(pat, from);
            if (k < 0) return -1;
            int i = k + pat.length();
            while (i < json.length() && isWs(json.charAt(i))) i++;
            if (i < json.length() && json.charAt(i) == ':') {
                i++;
                while (i < json.length() && isWs(json.charAt(i))) i++;
                return i;
            }
            from = k + pat.length();
        }
    }

    private static boolean isWs(char c) {
        return c == ' ' || c == '\n' || c == '\r' || c == '\t';
    }

    private static boolean empty(String s) {
        return s == null || s.trim().length() == 0;
    }

    /** Схлопнуть переводы строк и повторные пробелы в один пробел. */
    private static String flat(String s) {
        StringBuilder b = new StringBuilder(s.length());
        boolean sp = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || c == ' ') {
                sp = true;
                continue;
            }
            if (sp && b.length() > 0) b.append(' ');
            sp = false;
            b.append(c);
        }
        return b.toString().trim();
    }

    private static String cut(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, max - 1).trim() + "\u2026";
    }

    /** Значение для отладки/логов: вид + число. */
    public static String describe(Result r) {
        if (r == null) return "none";
        return String.format(Locale.US, "kind=%d value=%.3f text=%s", r.kind, r.value,
                r.text == null ? "-" : r.text);
    }
}
