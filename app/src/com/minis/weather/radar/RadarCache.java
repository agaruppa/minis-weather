package com.minis.weather.radar;

/**
 * 1.0.15: политика кэша GetCapabilities радара — чистый Java, без android.*.
 *
 * <p>Причина появления: до 1.0.15 документ GetCapabilities кэшировался на 6 часов
 * (TTL_GEOMET_CAPS = 6*3600*1000). За 6 часов окно {@code Dimension} (3 часа, шаг 6 мин)
 * полностью устаревало, и анимация показывала кадры четырёхчасовой давности — отсюда
 * «08:24» в подписи при текущем 12:19. Сервер же отдаёт {@code Cache-Control: max-age=360},
 * то есть сам говорит: данные живут 6 минут (радар обновляется каждые 6 минут).
 *
 * <p>Правила:
 * <ul>
 *   <li>TTL = min(max-age сервера, 6 минут); нет заголовка — 6 минут.</li>
 *   <li>Свежий кэш (возраст ≤ TTL) — берём времена кадров из него, сети не касаемся.</li>
 *   <li>Протухший (возраст &gt; TTL, но ≤ {@link #STALE_MAX_MS}) — перезапрашиваем;
 *       если сети нет, показываем последние известные времена (не старше 45 минут).</li>
 *   <li>Старше {@link #STALE_MAX_MS} — кэш не используется вовсе: времена кадров из
 *       четырёхчасового документа недопустимы.</li>
 *   <li>Никаких {@code no-cache}/пробивных параметров в запросах (политика GeoMet).</li>
 * </ul>
 */
public final class RadarCache {

    /** Потолок TTL: Cache-Control: max-age=360 → 6 минут. */
    public static final long TTL_MAX_MS = 6L * 60L * 1000L;

    /**
     * Предельный возраст кэша, который ещё можно показать при отсутствии сети
     * (последние известные времена кадров). Час окна Dimension не превышаем.
     */
    public static final long STALE_MAX_MS = 45L * 60L * 1000L;

    /** Кэш свежий — времена кадров берём из него. */
    public static final int USE_CACHE = 0;
    /** Кэш протух — нужен перезапрос (старый остаётся запасным вариантом при сбое сети). */
    public static final int REFETCH = 1;
    /** Кэш слишком старый — не используется даже как запасной. */
    public static final int CACHE_TOO_OLD = 2;

    private RadarCache() {
    }

    /**
     * TTL документа GetCapabilities: min(max-age сервера, 6 минут).
     * {@code serverMaxAgeSec <= 0} (заголовка нет / не разобрался) → 6 минут.
     */
    public static long ttlMs(int serverMaxAgeSec) {
        if (serverMaxAgeSec > 0) {
            long t = (long) serverMaxAgeSec * 1000L;
            return Math.min(t, TTL_MAX_MS);
        }
        return TTL_MAX_MS;
    }

    /** Что делать с кэшем возрастом ageMs при известном max-age сервера. */
    public static int capsDecision(long ageMs, int serverMaxAgeSec) {
        if (ageMs < 0) ageMs = 0;
        if (ageMs <= ttlMs(serverMaxAgeSec)) return USE_CACHE;
        if (ageMs <= STALE_MAX_MS) return REFETCH;
        return CACHE_TOO_OLD;
    }

    /** Кэш ещё годится как «последние известные времена» при отсутствии сети. */
    public static boolean usableStale(long ageMs) {
        return ageMs >= 0 && ageMs <= STALE_MAX_MS;
    }

    /** Кэш свежий по политике — из него можно брать времена кадров. */
    public static boolean usableForFrames(long ageMs, int serverMaxAgeSec) {
        if (ageMs < 0) ageMs = 0;
        return ageMs <= ttlMs(serverMaxAgeSec);
    }

    /** Провайдер кадров радара (в ключе кэша). */
    public static final String PROVIDER_GEOMET = "geomet";

    /**
     * 1.0.20: ключ кадра/кэша картинки радара:
     * {@code <provider>:<layer>:<style>:<time>:<w>x<h>:<bbox_hash>}.
     *
     * <p>Ключом служит ВРЕМЯ кадра ({@code time}, epoch-секунды), а не reference_time:
     * reference_time — служебное поле (свежесть документа GetCapabilities), и его смена
     * при том же времени кадра не должна плодить дубли картинок в кэше.
     */
    public static String frameKey(String provider, String layer, String style,
                                  long timeSec, int w, int h,
                                  double minx, double miny, double maxx, double maxy) {
        return (provider == null ? PROVIDER_GEOMET : provider) + ":" + nz(layer) + ":" + nz(style)
                + ":" + timeSec + ":" + w + "x" + h + ":" + bboxHash(minx, miny, maxx, maxy);
    }

    /** Хэш экстента (FNV-1a 32 бита от "minx,miny,maxx,maxy" с 4 знаками) — как в map.js. */
    public static String bboxHash(double minx, double miny, double maxx, double maxy) {
        String t = String.format(java.util.Locale.US, "%.4f,%.4f,%.4f,%.4f", minx, miny, maxx, maxy);
        int h = 0x811c9dc5;
        for (int i = 0; i < t.length(); i++) {
            h ^= t.charAt(i);
            h += (h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24);
        }
        String hex = Integer.toHexString(h);
        while (hex.length() < 8) hex = "0" + hex;
        return hex;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
