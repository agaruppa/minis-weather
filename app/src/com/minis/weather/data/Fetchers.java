package com.minis.weather.data;

import com.minis.weather.data.Models.Alerts;
import com.minis.weather.data.Models.Aqhi;
import com.minis.weather.data.Models.City;
import com.minis.weather.data.Models.CityPage;
import com.minis.weather.data.Models.Forecast;
import com.minis.weather.data.Models.MinutelyRain;
import com.minis.weather.radar.MapLayers;
import com.minis.weather.radar.RadarCache;
import com.minis.weather.radar.RadarFrames;
import com.minis.weather.radar.RadarUrls;

import java.net.URLEncoder;
import java.util.Locale;

/**
 * Загрузка и кэширование ответов API (DESIGN.md 3, 5.2).
 * Правило: свежий кэш — отдаём без сети; сеть упала — отдаём устаревший кэш.
 */
public final class Fetchers {

    public static final long TTL_FORECAST = 30 * 60 * 1000L;
    public static final long TTL_MINUTELY = 15 * 60 * 1000L;
    public static final long TTL_ALERTS = 15 * 60 * 1000L;
    public static final long TTL_CITYPAGE = 60 * 60 * 1000L;
    public static final long TTL_AQHI = 60 * 60 * 1000L;
    public static final long TTL_RADAR = 10 * 60 * 1000L;

    private Fetchers() {
    }

    private static String key(String kind, City c) {
        return kind + "_" + c.key();
    }

    /** Полное чтение текстового файла с гарантированным закрытием потока. */
    private static String readFileFully(java.io.File f) {
        if (f == null || !f.exists()) return null;
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.size() > 0 ? new String(bos.toByteArray(), "UTF-8") : null;
        } catch (Exception ignored) {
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

    /**
     * Только кэш, без сети (для главного потока: onUpdate виджета, ContentObserver).
     * Свежесть не проверяем — берём последний известный ответ.
     */
    public static String rawCacheOnly(Store st, String cacheName) {
        String cached = st.cacheRead(cacheName, Long.MAX_VALUE);
        if (cached != null) return cached;
        java.io.File f = new java.io.File(new java.io.File(st.context().getFilesDir(), "cache"), cacheName + ".txt");
        return readFileFully(f);
    }

    /** Сырой ответ: свежий кэш → сеть → устаревший кэш → null. */
    public static String raw(Store st, String cacheName, String url, long ttl, boolean force) {
        if (!force) {
            String cached = st.cacheRead(cacheName, ttl);
            if (cached != null) return cached;
        }
        String body = Http.get(url);
        if (body != null && body.length() > 0) {
            st.cacheWrite(cacheName, body);
            return body;
        }
        // сеть недоступна — последний известный ответ
        String stale = st.cacheRead(cacheName, Long.MAX_VALUE);
        if (stale == null) {
            java.io.File f = new java.io.File(new java.io.File(st.context().getFilesDir(), "cache"), cacheName + ".txt");
            stale = readFileFully(f);
        }
        return stale;
    }

    private static long ts(Store st, String cacheName) {
        long t = st.cacheTs(cacheName);
        return t == 0 ? System.currentTimeMillis() : t;
    }

    // ------------------------------------------------------------ URL

    public static String forecastUrl(City c) {
        return "https://api.open-meteo.com/v1/forecast?latitude=" + c.lat + "&longitude=" + c.lon
                + "&current=temperature_2m,relative_humidity_2m,dew_point_2m,apparent_temperature,is_day,precipitation,rain,"
                + "showers,snowfall,weather_code,cloud_cover,pressure_msl,surface_pressure,wind_speed_10m,"
                + "wind_direction_10m,wind_gusts_10m"
                + "&hourly=temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,"
                + "uv_index,visibility,wind_speed_10m,wind_gusts_10m,wind_direction_10m,"
                + "relative_humidity_2m,dew_point_2m,pressure_msl,cloud_cover"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,"
                + "precipitation_sum,precipitation_probability_max,wind_speed_10m_max"
                + "&timezone=auto&forecast_days=10&past_days=0";
    }

    public static String minutelyUrl(City c) {
        return "https://api.open-meteo.com/v1/forecast?latitude=" + c.lat + "&longitude=" + c.lon
                + "&minutely_15=precipitation,weather_code,precipitation_probability"
                + "&timezone=auto&forecast_minutely_15=8";
    }

    private static String bbox(double lat, double lon, double dLat, double dLon) {
        return String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f",
                lon - dLon, lat - dLat, lon + dLon, lat + dLat);
    }

    public static String alertsUrl(City c) {
        return "https://api.weather.gc.ca/collections/weather-alerts/items?f=json&bbox="
                + bbox(c.lat, c.lon, 0.6, 0.6) + "&limit=50";
    }

    public static String cityPageUrl(City c) {
        return "https://api.weather.gc.ca/collections/citypageweather-realtime/items?f=json&bbox="
                + bbox(c.lat, c.lon, 0.25, 0.25) + "&limit=5";
    }

    public static String aqhiObsUrl(City c) {
        return "https://api.weather.gc.ca/collections/aqhi-observations-realtime/items?f=json&bbox="
                + bbox(c.lat, c.lon, 0.6, 0.6) + "&limit=50&sortby=-observation_datetime";
    }

    public static String aqhiFcstUrl(City c) {
        return "https://api.weather.gc.ca/collections/aqhi-forecasts-realtime/items?f=json&bbox="
                + bbox(c.lat, c.lon, 0.6, 0.6) + "&limit=50";
    }

    /** Индекс радаров RainViewer (единственное место, где живёт этот URL). */
    public static String radarUrl() {
        return "https://api.rainviewer.com/public/weather-maps.json";
    }

    // ------------------------------------------------------------ радар: ECCC GeoMet WMS

    /** WMS-сервер ECCC GeoMet (бесплатно, без ключа, любой зум). */
    public static final String GEOMET_WMS = RadarUrls.WMS;
    public static final String GEOMET_RAIN_LAYER = RadarUrls.LAYER_RAIN;
    public static final String GEOMET_RAIN_STYLE = RadarUrls.STYLE_RAIN;
    public static final String GEOMET_SNOW_LAYER = RadarUrls.LAYER_SNOW;
    public static final String GEOMET_SNOW_STYLE = RadarUrls.STYLE_SNOW;
    /**
     * 1.0.15: TTL GetCapabilities радара — 6 минут (GeoMet отдаёт Cache-Control: max-age=360,
     * радар обновляется каждые 6 минут). Было 6 часов — из-за этого окно кадров протухало
     * и в подписи оставалось «08:24» при текущем 12:19.
     */
    public static final long TTL_GEOMET_CAPS = RadarCache.TTL_MAX_MS;
    /** Полуширина мира EPSG:3857 в метрах. */
    public static final double MERC_HALF = 20037508.342789244;
    /** Имя файла кэша GetCapabilities радара. */
    public static final String GEOMET_CAPS_CACHE = "geomet_caps";
    /** 1.0.15: кэши GetCapabilities слоёв прогноза (экстраполяция) и контура покрытия. */
    public static final String GEOMET_CAPS_FC_RAIN = "geomet_caps_fc_rain";
    public static final String GEOMET_CAPS_FC_SNOW = "geomet_caps_fc_snow";
    public static final String GEOMET_CAPS_COV_RAIN = "geomet_caps_cov_rain";
    public static final String GEOMET_CAPS_COV_SNOW = "geomet_caps_cov_snow";
    /**
     * TTL кэша GetCapabilities контура покрытия: маска покрытия радаров меняется
     * редко, а нужен из неё только default-кадр — 6 часов.
     */
    public static final long TTL_COVERAGE_CAPS = 6L * 3600L * 1000L;

    /**
     * GetCapabilities одного слоя: GeoMet по &amp;LAYERS= отдаёт ~21 КБ вместо 39 МБ
     * общего документа, а Dimension времени в нём тот же.
     */
    public static String geometCapsUrl(String layer) {
        return RadarUrls.capsUrl(layer);
    }

    /**
     * 1.0.15: GetMap одной картинки на кадр для всего видимого экстента (imageOverlay,
     * не сетка тайлов). Размер = физические пиксели (css × dpr), INTERPOLATION=TRUE.
     * Собирается модулем com.minis.weather.radar.RadarUrls — он же под тестами RadarTest.
     */
    public static String geometImageUrl(String layer, String style,
                                       double minx, double miny, double maxx, double maxy,
                                       double cssW, double cssH, double dpr, long timeMs) {
        return RadarUrls.getMapUrl(layer, style, minx, miny, maxx, maxy, cssW, cssH, dpr, timeMs);
    }

    /** Кадры радара GeoMet (epoch millis, по возрастанию) + признак источника. */
    public static final class GeometRadar {
        public long[] times = new long[0];
        public boolean fromCaps;
        /** Времена из устаревшего кэша (сети нет): показываем, но это не свежий радар. */
        public boolean stale;
        /** Когда документ получен с сервера (epoch millis); 0 — неизвестно. */
        public long capsAt;
        /** 1.0.15: кадры прогноза (экстраполяция), строго после последнего наблюдённого. */
        public long[] forecastRain = new long[0];
        public long[] forecastSnow = new long[0];
        /** 1.0.15: время кадра для контура покрытия (default Dimension, будущих нет). */
        public long coverageTime;
        /** 1.0.16: то же для снежного радара (RADAR_COVERAGE_RSNO.INV). */
        public long coverageTimeSnow;
    }

    /**
     * 1.0.15: GetCapabilities радара по политике RadarCache: TTL ≤ 6 минут (max-age=360),
     * протухший документ не даёт времён кадров. Сеть упала — последний известный ответ,
     * но не старше RadarCache.STALE_MAX_MS (45 минут), а не 4-часовой давности.
     */
    public static String geometCaps(Store st, boolean force, GeometRadar out) {
        long now = System.currentTimeMillis();
        long age = now - st.cacheTs(GEOMET_CAPS_CACHE);
        int srvMax = st.cacheMaxAge(GEOMET_CAPS_CACHE);
        if (!force && RadarCache.capsDecision(age, srvMax) == RadarCache.USE_CACHE) {
            String c = st.cacheRead(GEOMET_CAPS_CACHE, RadarCache.ttlMs(srvMax));
            if (c != null && c.length() > 0) {
                if (out != null) {
                    out.stale = false;
                    out.capsAt = st.cacheTs(GEOMET_CAPS_CACHE);
                }
                return c;
            }
        }
        Http.Res res = Http.getRes(geometCapsUrl(GEOMET_RAIN_LAYER));
        if (res != null && res.body != null && res.body.length() > 0) {
            st.cacheWrite(GEOMET_CAPS_CACHE, res.body);
            st.cacheNote(GEOMET_CAPS_CACHE, res.maxAgeSec);
            if (out != null) {
                out.stale = false;
                out.capsAt = System.currentTimeMillis();
            }
            return res.body;
        }
        // сети нет: последний известный ответ — только если он не старше 45 минут
        if (RadarCache.usableStale(age)) {
            String c = st.cacheRead(GEOMET_CAPS_CACHE, RadarCache.STALE_MAX_MS);
            if (c != null && c.length() > 0) {
                if (out != null) {
                    out.stale = true;
                    out.capsAt = st.cacheTs(GEOMET_CAPS_CACHE);
                }
                return c;
            }
        }
        return null;
    }

    /** Пул для параллельной загрузки GetCapabilities слоёв радара (не пересекается с App.pool). */
    private static final java.util.concurrent.ExecutorService CAPS_POOL =
            java.util.concurrent.Executors.newFixedThreadPool(4);

    /** Кадры радара GeoMet: сеть разрешена (политика кэша — в RadarCache). */
    public static GeometRadar geometRadar(final Store st, final boolean force) {
        final GeometRadar r = new GeometRadar();
        final String[] capsHolder = new String[5]; // 0:obs, 1:fcRain, 2:fcSnow, 3:covRain, 4:covSnow
        // Параллельная загрузка GetCapabilities всех слоёв радара (~5× быстрее при холодном кэше)
        java.util.concurrent.Future<?> f1 = CAPS_POOL.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    capsHolder[1] = capsCached(st, GEOMET_CAPS_FC_RAIN, RadarUrls.LAYER_RAIN_FC,
                            force, RadarCache.ttlMs(st.cacheMaxAge(GEOMET_CAPS_FC_RAIN)),
                            RadarCache.STALE_MAX_MS, null);
                } catch (RuntimeException ignored) {
                }
            }
        });
        java.util.concurrent.Future<?> f2 = CAPS_POOL.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    capsHolder[2] = capsCached(st, GEOMET_CAPS_FC_SNOW, RadarUrls.LAYER_SNOW_FC,
                            force, RadarCache.ttlMs(st.cacheMaxAge(GEOMET_CAPS_FC_SNOW)),
                            RadarCache.STALE_MAX_MS, null);
                } catch (RuntimeException ignored) {
                }
            }
        });
        java.util.concurrent.Future<?> f3 = CAPS_POOL.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    capsHolder[3] = capsCached(st, GEOMET_CAPS_COV_RAIN, RadarUrls.LAYER_COVERAGE_RAIN,
                            false, TTL_COVERAGE_CAPS, TTL_COVERAGE_CAPS, null);
                } catch (RuntimeException ignored) {
                }
            }
        });
        java.util.concurrent.Future<?> f4 = CAPS_POOL.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    capsHolder[4] = capsCached(st, GEOMET_CAPS_COV_SNOW, RadarUrls.LAYER_COVERAGE_SNOW,
                            false, TTL_COVERAGE_CAPS, TTL_COVERAGE_CAPS, null);
                } catch (RuntimeException ignored) {
                }
            }
        });
        try {
            capsHolder[0] = geometCaps(st, force, r);
        } catch (RuntimeException e) {
            capsHolder[0] = null;
        }
        awaitQuiet(f1, 15000L);
        awaitQuiet(f2, 15000L);
        awaitQuiet(f3, 15000L);
        awaitQuiet(f4, 15000L);

        long now = System.currentTimeMillis();
        r.times = RadarFrames.frames(capsHolder[0], GEOMET_RAIN_LAYER, now,
                RadarFrames.MAX_FRAMES);
        r.fromCaps = RadarFrames.parseDimension(capsHolder[0], GEOMET_RAIN_LAYER) != null;
        if (r.times != null && r.times.length > 0) {
            long last = r.times[r.times.length - 1];
            r.forecastRain = RadarFrames.forecastFrames(capsHolder[1], RadarUrls.LAYER_RAIN_FC,
                    last, now, RadarFrames.MAX_FC_FRAMES);
            r.forecastSnow = RadarFrames.forecastFrames(capsHolder[2], RadarUrls.LAYER_SNOW_FC,
                    last, now, RadarFrames.MAX_FC_FRAMES);
        }
        r.coverageTime = RadarFrames.defaultFrameTime(capsHolder[3], RadarUrls.LAYER_COVERAGE_RAIN, now);
        r.coverageTimeSnow = RadarFrames.defaultFrameTime(capsHolder[4], RadarUrls.LAYER_COVERAGE_SNOW, now);
        if (r.coverageTimeSnow <= 0) r.coverageTimeSnow = r.coverageTime;
        return r;
    }

    private static void awaitQuiet(java.util.concurrent.Future<?> f, long timeoutMs) {
        try {
            f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
        }
    }

    /** 1.0.15: догрузить кадры прогноза и время контура покрытия (сеть по политике). */
    @SuppressWarnings("unused")
    private static void fillForecast(Store st, boolean force, GeometRadar r, long now) {
        if (r == null || r.times == null || r.times.length == 0) return;
        long last = r.times[r.times.length - 1];
        try {
            r.forecastRain = geometForecast(st, force, false, last, now);
            r.forecastSnow = geometForecast(st, force, true, last, now);
        } catch (RuntimeException ignored) {
        }
        try {
            r.coverageTime = geometCoverageTime(st, false, now);
        } catch (RuntimeException ignored) {
            r.coverageTime = now - (now % RadarFrames.STEP_MS);
        }
        try {
            r.coverageTimeSnow = geometCoverageTime(st, true, now);
        } catch (RuntimeException ignored) {
            r.coverageTimeSnow = r.coverageTime;
        }
    }

    /**
     * 1.0.15: то же, но БЕЗ сети — для моста MW.geomet() из WebView: JS не должен ждать
     * GetCapabilities. Кэш берём, только если он не старше RadarCache.STALE_MAX_MS,
     * иначе — сетка от текущего времени UTC.
     */
    public static GeometRadar geometRadarCached(Store st) {
        GeometRadar r = new GeometRadar();
        long now = System.currentTimeMillis();
        long age = now - st.cacheTs(GEOMET_CAPS_CACHE);
        String caps = null;
        if (RadarCache.usableStale(age)) {
            caps = st.cacheRead(GEOMET_CAPS_CACHE, RadarCache.STALE_MAX_MS);
            r.stale = caps != null && !RadarCache.usableForFrames(age, st.cacheMaxAge(GEOMET_CAPS_CACHE));
            r.capsAt = st.cacheTs(GEOMET_CAPS_CACHE);
        }
        r.times = RadarFrames.frames(caps, GEOMET_RAIN_LAYER, now, RadarFrames.MAX_FRAMES);
        r.fromCaps = RadarFrames.parseDimension(caps, GEOMET_RAIN_LAYER) != null;
        if (r.times.length > 0) {
            long last = r.times[r.times.length - 1];
            r.forecastRain = geometForecastCached(st, false, last, now);
            r.forecastSnow = geometForecastCached(st, true, last, now);
        }
        r.coverageTime = geometCoverageTimeCached(st, false, now);
        r.coverageTimeSnow = geometCoverageTimeCached(st, true, now);
        if (r.coverageTimeSnow <= 0) r.coverageTimeSnow = r.coverageTime;
        return r;
    }

    /**
     * 1.0.15: GetCapabilities произвольного слоя с кэшем по политике RadarCache.
     * Сеть — только если кэш протух (или force); при сбое сети возвращается последний
     * известный ответ, если он не старше staleMaxMs.
     */
    private static String capsCached(Store st, String cacheName, String layer,
                                     boolean force, long ttlMs, long staleMaxMs,
                                     boolean[] staleOut) {
        long now = System.currentTimeMillis();
        long age = now - st.cacheTs(cacheName);
        if (!force && age <= ttlMs) {
            String c = st.cacheRead(cacheName, ttlMs);
            if (c != null && c.length() > 0) {
                if (staleOut != null && staleOut.length > 0) staleOut[0] = false;
                return c;
            }
        }
        Http.Res res = Http.getRes(RadarUrls.capsUrl(layer));
        if (res != null && res.body != null && res.body.length() > 0) {
            st.cacheWrite(cacheName, res.body);
            st.cacheNote(cacheName, res.maxAgeSec);
            if (staleOut != null && staleOut.length > 0) staleOut[0] = false;
            return res.body;
        }
        if (age <= staleMaxMs) {
            String c = st.cacheRead(cacheName, staleMaxMs);
            if (c != null && c.length() > 0) {
                if (staleOut != null && staleOut.length > 0) staleOut[0] = true;
                return c;
            }
        }
        return null;
    }

    /**
     * 1.0.15: кадры прогноза (слой экстраполяции) строго после последнего наблюдённого
     * кадра. Дождь → Radar_1km_RainPrecipRate-Extrapolation, снег → ...Snow... .
     * Сеть — по политике кэша (TTL 6 минут, как у наблюдённого слоя).
     */
    public static long[] geometForecast(Store st, boolean force, boolean snow,
                                        long lastObservedMs, long nowMs) {
        String layer = RadarUrls.forecastLayer(snow);
        String name = snow ? GEOMET_CAPS_FC_SNOW : GEOMET_CAPS_FC_RAIN;
        String caps = null;
        try {
            caps = capsCached(st, name, layer, force, RadarCache.ttlMs(st.cacheMaxAge(name)),
                    RadarCache.STALE_MAX_MS, null);
        } catch (RuntimeException e) {
            caps = null;
        }
        return RadarFrames.forecastFrames(caps, layer, lastObservedMs, nowMs,
                RadarFrames.MAX_FC_FRAMES);
    }

    /** Кадры прогноза из кэша, без сети (для моста MW.geomet()). */
    public static long[] geometForecastCached(Store st, boolean snow, long lastObservedMs, long nowMs) {
        String layer = RadarUrls.forecastLayer(snow);
        String name = snow ? GEOMET_CAPS_FC_SNOW : GEOMET_CAPS_FC_RAIN;
        long age = nowMs - st.cacheTs(name);
        String caps = RadarCache.usableStale(age)
                ? st.cacheRead(name, RadarCache.STALE_MAX_MS) : null;
        return RadarFrames.forecastFrames(caps, layer, lastObservedMs, nowMs,
                RadarFrames.MAX_FC_FRAMES);
    }

    /**
     * 1.0.15: время для контура покрытия — default-кадр Dimension слоя (будущих кадров
     * у покрытия нет). Кэш 6 часов: контур не должен перезапрашиваться на каждый кадр.
     */
    public static long geometCoverageTime(Store st, boolean snow, long nowMs) {
        String layer = RadarUrls.coverageLayer(snow);
        String name = snow ? GEOMET_CAPS_COV_SNOW : GEOMET_CAPS_COV_RAIN;
        String caps = null;
        try {
            caps = capsCached(st, name, layer, false, TTL_COVERAGE_CAPS, TTL_COVERAGE_CAPS, null);
        } catch (RuntimeException e) {
            caps = null;
        }
        return RadarFrames.defaultFrameTime(caps, layer, nowMs);
    }

    /** Время контура покрытия без сети (для моста MW.geomet()). */
    public static long geometCoverageTimeCached(Store st, boolean snow, long nowMs) {
        String layer = RadarUrls.coverageLayer(snow);
        String name = snow ? GEOMET_CAPS_COV_SNOW : GEOMET_CAPS_COV_RAIN;
        String caps = st.cacheRead(name, TTL_COVERAGE_CAPS * 4);
        return RadarFrames.defaultFrameTime(caps, layer, nowMs);
    }

    // ------------------------------------------------ слои карты (1.0.16)

    /**
     * 1.0.16: GetCapabilities слоя карты по политике RadarCache (TTL = min(max-age
     * сервера, 6 мин), протухший кэш — только как запасной вариант на 45 минут).
     * Кэш — свой на каждый слой (имя из MapLayers.capsName).
     */
    private static String layerCaps(Store st, String layer, boolean force) {
        String name = MapLayers.capsName(layer);
        String caps;
        try {
            caps = capsCached(st, name, layer, force, RadarCache.ttlMs(st.cacheMaxAge(name)),
                    RadarCache.STALE_MAX_MS, null);
        } catch (RuntimeException e) {
            caps = null;
        }
        return caps;
    }

    /**
     * 1.0.16: время текущего кадра слоя карты (один кадр, без анимации) — последний
     * кадр Dimension не позже now; сеть по политике кэша. Слою без времени
     * (Current-Alerts) возвращается 0.
     */
    public static long geometLayerTime(Store st, String layer, long nowMs, boolean force) {
        if (!MapLayers.usesTime(layer)) return 0;
        return RadarFrames.currentFrame(layerCaps(st, layer, force), layer, nowMs,
                MapLayers.defaultStepMs(layer));
    }

    /** То же без сети — для моста MW.layerSpecs() из WebView. */
    public static long geometLayerTimeCached(Store st, String layer, long nowMs) {
        if (!MapLayers.usesTime(layer)) return 0;
        String name = MapLayers.capsName(layer);
        long age = nowMs - st.cacheTs(name);
        String caps = RadarCache.usableStale(age)
                ? st.cacheRead(name, RadarCache.STALE_MAX_MS) : null;
        return RadarFrames.currentFrame(caps, layer, nowMs, MapLayers.defaultStepMs(layer));
    }

    /**
     * 1.0.16: GetMap слоя карты. INTERPOLATION и TIME — по правилам слоя (MapLayers):
     * у HRDPS/молний TIME есть, INTERPOLATION нет; у Current-Alerts нет ни того, ни другого.
     */
    public static String geometLayerUrl(String layer, String style,
                                       double minx, double miny, double maxx, double maxy,
                                       double cssW, double cssH, double dpr,
                                       long timeMs, boolean interpolation, boolean withTime) {
        return RadarUrls.layerMapUrl(layer, style, minx, miny, maxx, maxy, cssW, cssH, dpr,
                timeMs, interpolation, withTime);
    }

    public static String geocodingUrl(String q, String lang) {
        try {
            return "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(q, "UTF-8")
                    + "&count=5&language=" + lang + "&format=json";
        } catch (Exception e) {
            return "https://geocoding-api.open-meteo.com/v1/search?name=" + q + "&count=5&format=json";
        }
    }

    // ------------------------------------------------------------ данные

    /** Кэш-версии (без сети): для отрисовки виджета до окончания фоновой загрузки. */
    public static Forecast forecastCached(Store st, City c) {
        if (c == null) return null;
        String body = rawCacheOnly(st, key("forecast", c));
        if (body == null) return null;
        Forecast f = Parse.parseForecast(body, ts(st, key("forecast", c)));
        return f.daily == null || f.daily.length == 0 ? null : f;
    }

    public static Alerts alertsCached(Store st, City c) {
        if (c == null) return null;
        String body = rawCacheOnly(st, key("alerts", c));
        if (body == null) return null;
        return Parse.parseAlerts(body, c.lat, c.lon, System.currentTimeMillis());
    }

    public static Aqhi aqhiCached(Store st, City c) {
        if (c == null) return null;
        String obsName = key("aqhiobs", c);
        String fcstName = key("aqhifcst", c);
        String obs = rawCacheOnly(st, obsName);
        String fcst = rawCacheOnly(st, fcstName);
        if (obs == null && fcst == null) return null;
        return Parse.parseAqhi(obs, fcst, c.lat, c.lon, ts(st, obsName));
    }

    public static Forecast forecast(Store st, City c, boolean force) {
        if (c == null) return null;
        String name = key("forecast", c);
        String body = raw(st, name, forecastUrl(c), TTL_FORECAST, force);
        if (body == null) return null;
        Forecast f = Parse.parseForecast(body, ts(st, name));
        if (f.daily == null || f.daily.length == 0) return null;
        return f;
    }

    public static MinutelyRain minutely(Store st, City c, boolean force) {
        if (c == null) return null;
        String name = key("minutely", c);
        String body = raw(st, name, minutelyUrl(c), TTL_MINUTELY, force);
        if (body == null) return null;
        return Parse.parseMinutely(body, ts(st, name));
    }

    public static Alerts alerts(Store st, City c, boolean force) {
        if (c == null) return null;
        String name = key("alerts", c);
        String body = raw(st, name, alertsUrl(c), TTL_ALERTS, force);
        if (body == null) {
            Alerts a = new Alerts();
            a.fetchedAt = 0;
            return a;
        }
        return Parse.parseAlerts(body, c.lat, c.lon, System.currentTimeMillis());
    }

    public static CityPage cityPage(Store st, City c, boolean force) {
        if (c == null) return null;
        String name = key("citypage", c);
        String body = raw(st, name, cityPageUrl(c), TTL_CITYPAGE, force);
        if (body == null) return null;
        CityPage p = Parse.parseCityPage(body, c.lat, c.lon, ts(st, name));
        return p.identifier == null || p.identifier.length() == 0 ? null : p;
    }

    public static Aqhi aqhi(Store st, City c, boolean force) {
        if (c == null) return null;
        String obsName = key("aqhiobs", c);
        String fcstName = key("aqhifcst", c);
        String obs = raw(st, obsName, aqhiObsUrl(c), TTL_AQHI, force);
        String fcst = raw(st, fcstName, aqhiFcstUrl(c), TTL_AQHI, force);
        return Parse.parseAqhi(obs, fcst, c.lat, c.lon, ts(st, obsName));
    }

    public static Parse.RadarIndex radar(Store st, boolean force) {
        String body = raw(st, "radar_index", radarUrl(),
                TTL_RADAR, force);
        if (body == null) return null;
        Parse.RadarIndex ri = Parse.parseRadarIndex(body);
        return ri.paths.length == 0 ? null : ri;
    }

    public static City[] search(Store st, String q, String lang) {
        if (q == null || q.trim().length() < 2) return new City[0];
        String body = Http.get(geocodingUrl(q.trim(), lang));
        if (body == null) return null;
        return Parse.parseGeocoding(body);
    }
}
