package com.minis.weather.data;

import com.minis.weather.data.Models.AlertItem;
import com.minis.weather.data.Models.Alerts;
import com.minis.weather.data.Models.Aqhi;
import com.minis.weather.data.Models.City;
import com.minis.weather.data.Models.CityPage;
import com.minis.weather.data.Models.DayPoint;
import com.minis.weather.data.Models.Forecast;
import com.minis.weather.data.Models.HourPoint;
import com.minis.weather.data.Models.MinutelyRain;
import com.minis.weather.data.Models.WeatherNow;
import com.minis.weather.radar.RadarFrames;

import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Разбор ответов API. Чистая Java (без Android) — проверяется tools/SelfTest.java. */
public final class Parse {

    private Parse() {
    }

    // ------------------------------------------------------------ время

    private static final int[] MDAYS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};

    private static long daysFromCivil(int y, int m, int d) {
        y -= m <= 2 ? 1 : 0;
        int era = (y >= 0 ? y : y - 399) / 400;
        int yoe = y - era * 400;
        int doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return (long) era * 146097L + doe - 719468L;
    }

    /** ISO-8601 (с Z / смещением или без) → epoch millis. Без зоны считаем UTC. */
    public static long parseIso(String iso) {
        if (iso == null || iso.length() < 10) return 0;
        try {
            int y = Integer.parseInt(iso.substring(0, 4));
            int mo = Integer.parseInt(iso.substring(5, 7));
            int d = Integer.parseInt(iso.substring(8, 10));
            int h = 0, mi = 0, sec = 0;
            if (iso.length() >= 16) {
                h = Integer.parseInt(iso.substring(11, 13));
                mi = Integer.parseInt(iso.substring(14, 16));
            }
            if (iso.length() >= 19) sec = Integer.parseInt(iso.substring(17, 19));
            long frac = 0;
            int p = 19;
            if (iso.length() > 19 && iso.charAt(19) == '.') {
                p = 20;
                int q = p;
                while (q < iso.length() && Character.isDigit(iso.charAt(q))) q++;
                String f = iso.substring(p, q);
                while (f.length() < 3) f = f + "0";
                frac = Long.parseLong(f.substring(0, 3));
                p = q;
            }
            long ms = (daysFromCivil(y, mo, d) * 86400L + h * 3600L + mi * 60L + sec) * 1000L + frac;
            if (iso.endsWith("Z")) return ms;
            if (iso.length() > p + 1 && (iso.charAt(p) == '+' || iso.charAt(p) == '-')) {
                int sign = iso.charAt(p) == '+' ? 1 : -1;
                int oh = Integer.parseInt(iso.substring(p + 1, p + 3));
                int om = iso.length() >= p + 6 ? Integer.parseInt(iso.substring(p + 4, p + 6)) : 0;
                return ms - sign * (oh * 3600L + om * 60L) * 1000L;
            }
            return ms;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** "HH:mm" из ISO-строки. */
    public static String hm(String iso) {
        if (iso == null || iso.length() < 16) return "--:--";
        return iso.substring(11, 16);
    }

    /** "dd.MM" из ISO-строки. */
    public static String dm(String iso) {
        if (iso == null || iso.length() < 10) return "--";
        return iso.substring(8, 10) + "." + iso.substring(5, 7);
    }

    // ------------------------------------------------------------ Open-Meteo

    public static Forecast parseForecast(String json, long fetchedAt) {
        Forecast f = new Forecast();
        f.fetchedAt = fetchedAt;
        Object root = Json.parse(json);
        Map<String, Object> r = Json.obj(root);
        if (r == null) return f;
        f.tz = Json.str(r, "timezone", "");
        f.utcOffsetSec = Json.inum(r, "utc_offset_seconds", 0);
        f.lat = Json.num(r, "latitude", 0);
        f.lon = Json.num(r, "longitude", 0);

        Map<String, Object> cur = Json.mapAt(root, "current");
        if (cur != null) {
            WeatherNow n = f.now;
            n.tempC = Json.num(cur, "temperature_2m", Double.NaN);
            n.feelsC = Json.num(cur, "apparent_temperature", n.tempC);
            n.weatherCode = Json.inum(cur, "weather_code", 3);
            n.humidity = Json.inum(cur, "relative_humidity_2m", 0);
            n.cloudCover = Json.inum(cur, "cloud_cover", 0);
            n.windDirDeg = Json.inum(cur, "wind_direction_10m", 0);
            n.pressureHpa = (int) Math.round(Json.num(cur, "pressure_msl", Double.NaN));
            n.windKmh = Json.num(cur, "wind_speed_10m", 0);
            n.gustKmh = Json.num(cur, "wind_gusts_10m", 0);
            n.precipMm = Json.num(cur, "precipitation", 0);
            n.snowfallCm = Json.num(cur, "snowfall", 0);
            double dp = Json.num(cur, "dew_point_2m", Double.NaN);
            n.dewPointC = Double.isNaN(dp) ? computeDewPoint(n.tempC, n.humidity) : dp;
            n.isDay = Json.inum(cur, "is_day", 1) == 1;
            n.timeIso = Json.str(cur, "time", "");
        }

        Map<String, Object> hr = Json.mapAt(root, "hourly");
        if (hr != null) {
            List<Object> t = Json.arr(hr.get("time"));
            if (t != null) {
                int n = t.size();
                List<Object> temp = Json.arr(hr.get("temperature_2m"));
                List<Object> pp = Json.arr(hr.get("precipitation_probability"));
                List<Object> pr = Json.arr(hr.get("precipitation"));
                List<Object> wc = Json.arr(hr.get("weather_code"));
                List<Object> uv = Json.arr(hr.get("uv_index"));
                List<Object> vis = Json.arr(hr.get("visibility"));
                List<Object> ws = Json.arr(hr.get("wind_speed_10m"));
                // 1.0.16: порывы по часам — для окна работы на кровле
                List<Object> wg = Json.arr(hr.get("wind_gusts_10m"));
                List<Object> atmp = Json.arr(hr.get("apparent_temperature"));
                List<Object> wdir = Json.arr(hr.get("wind_direction_10m"));
                List<Object> rhum = Json.arr(hr.get("relative_humidity_2m"));
                List<Object> dewp = Json.arr(hr.get("dew_point_2m"));
                List<Object> pmsl = Json.arr(hr.get("pressure_msl"));
                List<Object> cld = Json.arr(hr.get("cloud_cover"));
                HourPoint[] out = new HourPoint[n];
                for (int i = 0; i < n; i++) {
                    HourPoint h = new HourPoint();
                    h.timeIso = Json.str(t.get(i), "");
                    h.tempC = at(temp, i, Double.NaN);
                    h.feelsC = at(atmp, i, h.tempC);
                    h.probPrecip = (int) Math.round(at(pp, i, 0));
                    h.precipMm = at(pr, i, 0);
                    h.weatherCode = (int) Math.round(at(wc, i, 3));
                    h.uvIndex = at(uv, i, 0);
                    h.visibilityM = at(vis, i, Double.NaN);
                    h.windKmh = at(ws, i, 0);
                    // старый кэш без порывов: подставляем скорость ветра (порыв не может быть меньше)
                    double g = at(wg, i, Double.NaN);
                    h.gustKmh = Double.isNaN(g) ? h.windKmh : g;
                    h.windDirDeg = (int) Math.round(at(wdir, i, 0));
                    double rh = at(rhum, i, Double.NaN);
                    h.humidity = Double.isNaN(rh) ? -1 : (int) Math.round(rh);
                    double dp = at(dewp, i, Double.NaN);
                    h.dewPointC = Double.isNaN(dp) ? computeDewPoint(h.tempC, h.humidity) : dp;
                    h.pressureHpa = at(pmsl, i, Double.NaN);
                    double cc = at(cld, i, Double.NaN);
                    h.cloudCover = Double.isNaN(cc) ? -1 : (int) Math.round(cc);
                    out[i] = h;
                }
                f.hourly = out;
            }
        }

        Map<String, Object> dl = Json.mapAt(root, "daily");
        if (dl != null) {
            List<Object> t = Json.arr(dl.get("time"));
            if (t != null) {
                int n = t.size();
                List<Object> wc = Json.arr(dl.get("weather_code"));
                List<Object> mx = Json.arr(dl.get("temperature_2m_max"));
                List<Object> mn = Json.arr(dl.get("temperature_2m_min"));
                List<Object> sr = Json.arr(dl.get("sunrise"));
                List<Object> ss = Json.arr(dl.get("sunset"));
                List<Object> uv = Json.arr(dl.get("uv_index_max"));
                List<Object> ps = Json.arr(dl.get("precipitation_sum"));
                List<Object> pp = Json.arr(dl.get("precipitation_probability_max"));
                List<Object> wm = Json.arr(dl.get("wind_speed_10m_max"));
                DayPoint[] out = new DayPoint[n];
                for (int i = 0; i < n; i++) {
                    DayPoint d = new DayPoint();
                    d.dateIso = Json.str(t.get(i), "");
                    d.weatherCode = (int) Math.round(at(wc, i, 3));
                    d.tMax = at(mx, i, Double.NaN);
                    d.tMin = at(mn, i, Double.NaN);
                    d.sunriseIso = strAt(sr, i);
                    d.sunsetIso = strAt(ss, i);
                    d.uvMax = at(uv, i, 0);
                    d.precipSum = at(ps, i, 0);
                    d.probPrecip = (int) Math.round(at(pp, i, 0));
                    d.windMaxKmh = at(wm, i, 0);
                    out[i] = d;
                }
                f.daily = out;
            }
        }
        return f;
    }

    private static double at(List<Object> l, int i, double def) {
        if (l == null || i < 0 || i >= l.size()) return def;
        return Json.num(l.get(i), def);
    }

    private static String strAt(List<Object> l, int i) {
        if (l == null || i < 0 || i >= l.size()) return "";
        return Json.str(l.get(i), "");
    }

    /** Точка росы по формуле Магнуса (если нет dew_point_2m в старом кэше). */
    public static double computeDewPoint(double tempC, int humidity) {
        if (Double.isNaN(tempC) || humidity <= 0 || humidity > 100) return Double.NaN;
        double a = 17.625, b = 243.04;
        double gamma = Math.log(humidity / 100.0) + (a * tempC) / (b + tempC);
        return (b * gamma) / (a - gamma);
    }

    /** Тренд давления на ближайшие 3 часа: +1 растёт, -1 падает, 0 стабильно. */
    public static int pressureTrend(Forecast f, long nowMs) {
        if (f == null || f.hourly == null || f.hourly.length < 4) return 0;
        long localNow = nowMs + f.utcOffsetSec * 1000L;
        int idx = -1;
        long best = Long.MAX_VALUE;
        for (int i = 0; i < f.hourly.length; i++) {
            long t = parseIso(f.hourly[i].timeIso);
            if (t <= 0) continue;
            long d = Math.abs(t - localNow);
            if (d < best) {
                best = d;
                idx = i;
            }
        }
        if (idx < 0 || idx + 3 >= f.hourly.length) return 0;
        double p0 = f.hourly[idx].pressureHpa;
        double p3 = f.hourly[idx + 3].pressureHpa;
        if (Double.isNaN(p0) || Double.isNaN(p3)) return 0;
        double diff = p3 - p0;
        if (diff >= 0.8) return 1;
        if (diff <= -0.8) return -1;
        return 0;
    }

    public static MinutelyRain parseMinutely(String json, long fetchedAt) {
        MinutelyRain m = new MinutelyRain();
        m.fetchedAt = fetchedAt;
        Map<String, Object> r = Json.obj(Json.parse(json));
        if (r == null) return m;
        m.utcOffsetSec = Json.inum(r, "utc_offset_seconds", 0);
        Map<String, Object> mi = Json.mapAt(r, "minutely_15");
        if (mi == null) return m;
        List<Object> t = Json.arr(mi.get("time"));
        if (t == null) return m;
        int n = t.size();
        m.timeIso = new String[n];
        m.precipMm = new double[n];
        m.prob = new int[n];
        m.code = new int[n];
        List<Object> pr = Json.arr(mi.get("precipitation"));
        List<Object> pp = Json.arr(mi.get("precipitation_probability"));
        List<Object> wc = Json.arr(mi.get("weather_code"));
        for (int i = 0; i < n; i++) {
            m.timeIso[i] = Json.str(t.get(i), "");
            m.precipMm[i] = at(pr, i, 0);
            m.prob[i] = (int) Math.round(at(pp, i, 0));
            m.code[i] = (int) Math.round(at(wc, i, 3));
        }
        return m;
    }

    public static City[] parseGeocoding(String json) {
        Map<String, Object> r = Json.obj(Json.parse(json));
        if (r == null) return new City[0];
        List<Object> res = Json.arr(r.get("results"));
        if (res == null) return new City[0];
        List<City> out = new ArrayList<City>();
        for (Object o : res) {
            Map<String, Object> m = Json.obj(o);
            if (m == null) continue;
            City c = new City();
            c.id = Json.lnum(m, "id", 0);
            c.name = Json.str(m, "name", "");
            c.admin1 = Json.str(m, "admin1", "");
            c.country = Json.str(m, "country", Json.str(m, "country_code", ""));
            c.lat = Json.num(m, "latitude", 0);
            c.lon = Json.num(m, "longitude", 0);
            c.tz = Json.str(m, "timezone", "");
            if (c.name.length() > 0) out.add(c);
        }
        return out.toArray(new City[0]);
    }

    // ------------------------------------------------------------ ECCC alerts

    public static Alerts parseAlerts(String json, double lat, double lon, long now) {
        Alerts out = new Alerts();
        out.fetchedAt = now;
        Object root = Json.parse(json);
        Map<String, Object> r = Json.obj(root);
        if (r == null) return out;
        out.official = true;
        List<Object> feats = Json.arr(r.get("features"));
        if (feats == null) return out;
        List<AlertItem> items = new ArrayList<AlertItem>();
        for (Object fo : feats) {
            Map<String, Object> f = Json.obj(fo);
            if (f == null) continue;
            Map<String, Object> p = Json.mapAt(f, "properties");
            if (p == null) continue;
            String status = Json.str(p, "status_en", "");
            if (!"issued".equals(status) && !"continued".equals(status)) continue;
            long expires = parseIso(Json.str(p, "expiration_datetime", ""));
            if (expires > 0 && now > 0 && expires < now) continue;
            AlertItem a = new AlertItem();
            a.id = Json.str(f, "id", "");
            a.code = Json.str(p, "alert_code", "");
            a.type = Json.str(p, "alert_type", "");
            a.nameEn = Json.str(p, "alert_name_en", "");
            a.shortNameEn = Json.str(p, "alert_short_name_en", "");
            a.textEn = Json.str(p, "alert_text_en", "");
            a.featureName = Json.str(p, "feature_name_en", "");
            a.province = Json.str(p, "province", "");
            a.status = status;
            a.publishedAt = parseIso(Json.str(p, "publication_datetime", ""));
            a.expiresAt = expires;
            double[][] ring = ringOf(f);
            a.ring = ring;
            a.inside = ring == null || ring.length < 3 || pointInRing(ring, lat, lon);
            if (a.inside) items.add(a);
        }
        out.items = items.toArray(new AlertItem[0]);
        return out;
    }

    /** Внешний контур первого полигона (Polygon / MultiPolygon) в виде [lat, lon]. */
    private static double[][] ringOf(Map<String, Object> feature) {
        Map<String, Object> g = Json.mapAt(feature, "geometry");
        if (g == null) return null;
        String type = Json.str(g, "type", "");
        Object coords = g.get("coordinates");
        List<Object> outer = null;
        if ("Polygon".equals(type)) {
            outer = Json.arr(coords);
        } else if ("MultiPolygon".equals(type)) {
            List<Object> polys = Json.arr(coords);
            if (polys != null && polys.size() > 0) outer = Json.arr(polys.get(0));
        }
        if (outer == null || outer.size() == 0) return null;
        List<Object> ring = Json.arr(outer.get(0));
        if (ring == null) return null;
        double[][] pts = new double[ring.size()][];
        int n = 0;
        for (Object o : ring) {
            List<Object> xy = Json.arr(o);
            if (xy == null || xy.size() < 2) continue;
            pts[n++] = new double[]{Json.num(xy.get(1), 0), Json.num(xy.get(0), 0)};
        }
        if (n == 0) return null;
        double[][] trimmed = new double[n][];
        System.arraycopy(pts, 0, trimmed, 0, n);
        return trimmed;
    }

    /** Точка внутри кольца (алгоритм пересечений луча). ring: [lat, lon]. */
    public static boolean pointInRing(double[][] ring, double lat, double lon) {
        if (ring == null || ring.length < 3) return false;
        boolean in = false;
        int n = ring.length;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double yi = ring[i][0], xi = ring[i][1];
            double yj = ring[j][0], xj = ring[j][1];
            boolean cross = ((yi > lat) != (yj > lat))
                    && (lon < (xj - xi) * (lat - yi) / (yj - yi + 1e-12) + xi);
            if (cross) in = !in;
        }
        return in;
    }

    /**
     * Единственная функция важности предупреждения во всём приложении:
     * 3 — warning, 2 — watch, 1 — statement/прочее, 0 — типа нет.
     * Регистр — только Locale.US (турецкая «I» и прочие локали не должны ломать разбор).
     */
    public static int severity(String type) {
        if (type == null) return 0;
        String t = type.toLowerCase(Locale.US);
        if (t.contains("warning")) return 3;
        if (t.contains("watch")) return 2;
        return 1;
    }

    /** Максимальная важность по списку предупреждений (0 — список пуст). */
    public static int severity(Models.Alerts a) {
        if (a == null || a.items == null || a.items.length == 0) return 0;
        int best = 0;
        for (Models.AlertItem it : a.items) {
            int s = severity(it == null ? null : it.type);
            if (s > best) best = s;
        }
        return best;
    }

    // ------------------------------------------------------------ ECCC citypage

    public static CityPage parseCityPage(String json, double lat, double lon, long fetchedAt) {
        CityPage c = new CityPage();
        c.fetchedAt = fetchedAt;
        Map<String, Object> r = Json.obj(Json.parse(json));
        if (r == null) return c;
        List<Object> feats = Json.arr(r.get("features"));
        if (feats == null || feats.isEmpty()) return c;
        Map<String, Object> best = null;
        double bestD = Double.MAX_VALUE;
        for (Object fo : feats) {
            Map<String, Object> f = Json.obj(fo);
            if (f == null) continue;
            double[] p = pointOf(f);
            double d = p == null ? 1e9 : distKm(lat, lon, p[0], p[1]);
            if (d < bestD) {
                bestD = d;
                best = f;
            }
        }
        if (best == null) return c;
        Map<String, Object> p = Json.mapAt(best, "properties");
        if (p == null) return c;
        c.identifier = Json.str(p, "identifier", "");
        c.cityName = en(Json.get(p, "name", "en"));
        c.updatedAt = parseIso(Json.str(p, "lastUpdated", ""));
        Map<String, Object> cc = Json.mapAt(p, "currentConditions");
        if (cc != null) {
            c.station = en(Json.get(cc, "station", "value", "en"));
            c.conditionEn = en(Json.get(cc, "condition", "en"));
            c.tempC = Json.num(Json.get(cc, "temperature", "value", "en"), Double.NaN);
            c.dewpointC = Json.num(Json.get(cc, "dewpoint", "value", "en"), Double.NaN);
            c.windChillC = Json.num(Json.get(cc, "windChill", "value", "en"), Double.NaN);
            c.pressureKpa = Json.num(Json.get(cc, "pressure", "value", "en"), Double.NaN);
            c.humidity = (int) Math.round(Json.num(Json.get(cc, "humidity", "value", "en"), Double.NaN));
            c.windKmh = (int) Math.round(Json.num(Json.get(cc, "wind", "speed", "value", "en"), Double.NaN));
            c.gustKmh = (int) Math.round(Json.num(Json.get(cc, "wind", "gust", "value", "en"), Double.NaN));
            c.bearing = (int) Math.round(Json.num(Json.get(cc, "wind", "bearing", "value", "en"), Double.NaN));
        }
        List<Object> fc = Json.arr(Json.get(p, "forecastGroup", "forecasts"));
        if (fc != null && !fc.isEmpty()) {
            Map<String, Object> f0 = Json.obj(fc.get(0));
            c.forecastText = en(Json.get(f0, "textSummary", "en"));
        }
        List<Object> w = Json.arr(p.get("warnings"));
        if (w != null) {
            List<String> titles = new ArrayList<String>();
            for (Object o : w) {
                String d = en(Json.get(o, "description", "en"));
                if (d.length() > 0) titles.add(d);
            }
            c.warnTitles = titles.toArray(new String[0]);
        }
        return c;
    }

    private static String en(Object o) {
        return Json.str(o, "");
    }

    private static double[] pointOf(Map<String, Object> feature) {
        Map<String, Object> g = Json.mapAt(feature, "geometry");
        if (g == null) return null;
        List<Object> xy = Json.arr(g.get("coordinates"));
        if (xy == null || xy.size() < 2) return null;
        return new double[]{Json.num(xy.get(1), 0), Json.num(xy.get(0), 0)};
    }

    public static double distKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    // ------------------------------------------------------------ AQHI

    /**
     * Наблюдения приоритетнее прогноза; берём ближайшую станцию в пределах 75 км.
     * Возвращает null, если данных рядом нет.
     */
    public static Aqhi parseAqhi(String obsJson, String fcstJson, double lat, double lon, long fetchedAt) {
        Aqhi obs = pickAqhi(obsJson, lat, lon, fetchedAt, "obs", "observation_datetime", true);
        if (obs != null) return obs;
        return pickAqhi(fcstJson, lat, lon, fetchedAt, "fcst", "forecast_datetime", false);
    }

    private static Aqhi pickAqhi(String json, double lat, double lon, long fetchedAt,
                                 String kind, String timeKey, boolean preferLatest) {
        if (json == null) return null;
        Map<String, Object> r = Json.obj(Json.parse(json));
        if (r == null) return null;
        List<Object> feats = Json.arr(r.get("features"));
        if (feats == null) return null;
        Aqhi best = null;
        double bestScore = Double.MAX_VALUE;
        for (Object fo : feats) {
            Map<String, Object> f = Json.obj(fo);
            if (f == null) continue;
            Map<String, Object> p = Json.mapAt(f, "properties");
            if (p == null) continue;
            double val = Json.num(p, "aqhi", Double.NaN);
            if (Double.isNaN(val)) continue;
            double[] pt = pointOf(f);
            double d = pt == null ? 500 : distKm(lat, lon, pt[0], pt[1]);
            if (d > 75) continue;
            boolean latest = Json.bool(p, "latest", false);
            long ts = parseIso(Json.str(p, timeKey, ""));
            // приоритет: latest=true, затем ближайшая станция
            double score = d + (preferLatest && !latest ? 10000 : 0);
            if (score < bestScore) {
                bestScore = score;
                Aqhi a = new Aqhi();
                a.fetchedAt = fetchedAt;
                a.kind = kind;
                a.locationName = Json.str(p, "location_name_en", "");
                a.locationId = Json.str(p, "location_id", "");
                a.observedAt = ts;
                a.value = val;
                best = a;
            }
        }
        return best;
    }

    // ------------------------------------------------------------ Radar index

    public static final class RadarIndex {
        public String host = "";
        public long generated;
        public long[] times = new long[0];
        public String[] paths = new String[0];
    }

    /** Максимум кадров радара в индексе RainViewer. */
    public static final int MAX_RADAR_FRAMES = 13;

    public static RadarIndex parseRadarIndex(String json) {
        RadarIndex ri = new RadarIndex();
        Map<String, Object> r = Json.obj(Json.parse(json));
        if (r == null) return ri;
        ri.host = Json.str(r, "host", "");
        ri.generated = Json.lnum(r, "generated", 0);
        List<Object> past = Json.arr(Json.get(r, "radar", "past"));
        if (past == null) return ri;
        List<Long> times = new ArrayList<Long>();
        List<String> paths = new ArrayList<String>();
        for (Object o : past) {
            Map<String, Object> m = Json.obj(o);
            if (m == null) continue;
            String path = Json.str(m, "path", "");
            if (path.length() == 0) continue;
            times.add(Long.valueOf(Json.lnum(m, "time", 0)));
            paths.add(path);
        }
        // не больше 13 последних кадров (DESIGN.md: 13 кадров радара)
        int n = times.size();
        if (n > MAX_RADAR_FRAMES) {
            times = new ArrayList<Long>(times.subList(n - MAX_RADAR_FRAMES, n));
            paths = new ArrayList<String>(paths.subList(n - MAX_RADAR_FRAMES, n));
            n = MAX_RADAR_FRAMES;
        }
        ri.times = new long[n];
        ri.paths = paths.toArray(new String[0]);
        for (int i = 0; i < n; i++) ri.times[i] = times.get(i).longValue();
        return ri;
    }


    // ------------------------------------------------------------ ECCC GeoMet WMS (радар)
    // 1.0.15: вся логика радара вынесена в модуль com.minis.weather.radar
    // (RadarFrames / RadarUrls / RadarCache) — он покрыт отдельными тестами
    // tools/RadarTest.java. Здесь остались только тонкие обёртки, чтобы не ломать
    // прежних вызывающих.

    /** Шаг кадров радара GeoMet (PT6M). */
    public static final long GEOMET_STEP_MS = RadarFrames.STEP_MS;
    /** Кадров в анимации: 12 × 6 мин ≈ последний час. */
    public static final int GEOMET_FRAMES = RadarFrames.MAX_FRAMES;

    /** "PT6M" / "PT1H" / "PT30S" → миллисекунды; 0 при ошибке. */
    public static long parseIsoPeriodMs(String p) {
        return RadarFrames.parsePeriodMs(p);
    }

    /** epoch millis → "2026-12-25T13:42:00Z" (UTC, как ждёт WMS TIME). */
    public static String formatIsoUtc(long ms) {
        return RadarFrames.isoUtc(ms);
    }

    /**
     * Времена кадров слоя WMS из &lt;Dimension name="time"&gt; документа GetCapabilities.
     * Делегат в RadarFrames.parseDimension; null — если Dimension для слоя не найден.
     */
    public static long[] parseWmsDimensionTimes(String xml, String layerName, int maxFrames) {
        RadarFrames.Dimension d = RadarFrames.parseDimension(xml, layerName);
        if (d == null) return null;
        int n = d.times.length;
        int from = (maxFrames > 0 && n > maxFrames) ? n - maxFrames : 0;
        long[] res = new long[n - from];
        for (int i = from; i < n; i++) res[i - from] = d.times[i];
        return res;
    }

    /** Кадры радара от текущего времени UTC: последние maxFrames с шагом stepMs (вниз от now). */
    public static long[] geometFrameTimes(long nowMs, int maxFrames, long stepMs) {
        return RadarFrames.gridFromNow(nowMs, maxFrames, stepMs);
    }

    /**
     * Кадры радара GeoMet: из Dimension слоя, если он есть и не протух (самый свежий
     * кадр не старше RadarFrames.MAX_LAG_MS), иначе — сетка от now с шагом 6 минут.
     */
    public static long[] geometFrames(String capsXml, String layerName, long nowMs,
                                      int maxFrames, long stepMs) {
        RadarFrames.Dimension d = RadarFrames.parseDimension(capsXml, layerName);
        if (d != null && RadarFrames.isLive(d, nowMs)) {
            long[] t = RadarFrames.fromDimension(d, nowMs, maxFrames);
            if (t.length > 0) return t;
        }
        return RadarFrames.gridFromNow(nowMs, maxFrames, stepMs);
    }

    /** Видимость для текущего часа (а не hourly[0] = 00:00). */
    public static double currentVisibilityM(Forecast f, long nowMs) {
        if (f == null || f.hourly == null || f.hourly.length == 0) return -1;
        long localNow = nowMs + f.utcOffsetSec * 1000L;
        int best = 0;
        for (int i = 0; i < f.hourly.length; i++) {
            long t = parseIso(f.hourly[i].timeIso);
            if (t <= 0) continue;
            if (t <= localNow) best = i;
            else break;
        }
        return f.hourly[best].visibilityM;
    }
}
