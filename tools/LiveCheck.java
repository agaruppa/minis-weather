import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Models;
import com.minis.weather.data.Parse;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * РУЧНАЯ проверка живых API (в test.sh не входит — нужна сеть).
 * Тянет реальные ответы Open-Meteo / ECCC / RainViewer для Торонто и прогоняет их
 * через Parse: если формат ответа поменялся, здесь это видно сразу.
 *
 * Запуск: sh tools/live_check.sh
 */
public class LiveCheck {

    static int ok = 0;
    static int bad = 0;

    static void check(String name, boolean cond, String info) {
        if (cond) ok++;
        else bad++;
        System.out.println((cond ? "  ok   " : "  ПРОВАЛ ") + name + (info == null ? "" : "  [" + info + "]"));
    }

    static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent", "MinisWeather-livecheck/1.0");
        c.setRequestProperty("Accept", "application/json");
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
        }
        c.disconnect();
        if (code >= 400) throw new IllegalStateException("HTTP " + code + " " + url);
        return new String(bos.toByteArray(), "UTF-8");
    }

    public static void main(String[] args) throws Exception {
        Models.City c = new Models.City();
        c.id = 1;
        c.name = "Toronto";
        c.admin1 = "Ontario";
        c.country = "Canada";
        c.lat = 43.6532;
        c.lon = -79.3832;
        c.current = true;
        long now = System.currentTimeMillis();

        System.out.println("== Open-Meteo forecast");
        try {
            String body = get(Fetchers.forecastUrl(c));
            Models.Forecast f = Parse.parseForecast(body, now);
            check("прогноз разобран", f != null && f.now != null && f.daily != null && f.daily.length > 0,
                    f == null || f.daily == null ? "null" : ("дней: " + f.daily.length + ", t=" + f.now.tempC));
        } catch (Exception e) {
            check("прогноз получен", false, e.toString());
        }

        System.out.println("== Open-Meteo minutely_15");
        try {
            String body = get(Fetchers.minutelyUrl(c));
            Models.MinutelyRain m = Parse.parseMinutely(body, now);
            check("minutely разобран", m != null && m.prob != null, m == null ? "null" : ("точек: " + m.prob.length));
        } catch (Exception e) {
            check("minutely получен", false, e.toString());
        }

        System.out.println("== ECCC weather-alerts");
        try {
            String body = get(Fetchers.alertsUrl(c));
            Models.Alerts a = Parse.parseAlerts(body, c.lat, c.lon, now);
            check("предупреждения разобраны", a != null, a == null ? "null" : ("штук: " + a.items.length));
        } catch (Exception e) {
            check("предупреждения получены", false, e.toString());
        }

        System.out.println("== ECCC citypageweather");
        try {
            String body = get(Fetchers.cityPageUrl(c));
            Models.CityPage p = Parse.parseCityPage(body, c.lat, c.lon, now);
            check("citypage разобран", p != null, p == null ? "null" : ("станция: " + p.station));
        } catch (Exception e) {
            check("citypage получен", false, e.toString());
        }

        System.out.println("== ECCC AQHI");
        try {
            String obs = get(Fetchers.aqhiObsUrl(c));
            String fcst = get(Fetchers.aqhiFcstUrl(c));
            Models.Aqhi aq = Parse.parseAqhi(obs, fcst, c.lat, c.lon, now);
            check("AQHI разобран", aq != null, aq == null ? "null" : ("сейчас: " + aq.value));
        } catch (Exception e) {
            check("AQHI получен", false, e.toString());
        }

        System.out.println("== RainViewer index");
        try {
            String body = get(Fetchers.radarUrl());
            Parse.RadarIndex ri = Parse.parseRadarIndex(body);
            check("радарный индекс разобран", ri != null && ri.times != null && ri.times.length > 0,
                    ri == null || ri.times == null ? "null" : ("кадров: " + ri.times.length));
        } catch (Exception e) {
            check("радарный индекс получен", false, e.toString());
        }

        System.out.println("ИТОГО live: " + ok + " ok, " + bad + " провал(ов)");
        if (bad > 0) System.exit(1);
    }
}
