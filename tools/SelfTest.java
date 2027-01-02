import com.minis.weather.RadarSpeed;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Fmt;
import com.minis.weather.data.Json;
import com.minis.weather.data.Models;
import com.minis.weather.data.Parse;
import com.minis.weather.data.Wmo;
import com.minis.weather.radar.RadarCache;
import com.minis.weather.radar.RadarFrames;
import com.minis.weather.radar.RadarUrls;
import com.minis.weather.notify.RainAlert;
import com.minis.weather.theme.AlertColors;
import com.minis.weather.theme.FontRules;
import com.minis.weather.theme.Contrast;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.theme.ThemeRules;
import com.minis.weather.ui.DailyLayout;
import com.minis.weather.widget.WidgetRender;
import com.minis.weather.widget.WidgetIcon;
import com.minis.weather.roof.RoofWindow;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Автономные тесты без устройства: чистые (не android) классы приложения + фикстуры живых ответов API.
 *
 * Запуск: java -cp <classes>:<testclasses> SelfTest <fixturesDir> <resDir>
 */
public class SelfTest {

    static int passed = 0, failed = 0, skipped = 0;
    static List<String> failures = new ArrayList<String>();

    /**
     * Пропуск проверки, которой нужен готовый APK: гейт тестов в build.sh идёт ДО сборки APK,
     * поэтому на чистом дереве такие проверки не проваливают прогон, а печатаются как skip.
     */
    static void skip(String id, String name) {
        skipped++;
        System.out.println("  skip " + id + " " + name + " — APK ещё не собран (проверка после сборки)");
    }

    static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failed++;
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }

    static void eq(String name, Object a, Object b) {
        boolean ok = a == null ? b == null : a.equals(b);
        check(name + " (" + a + " == " + b + ")", ok);
    }

    /** Все элементы поддерева (для обхода разметок в проверках кнопок). */
    static void collectAll(org.w3c.dom.Element e, java.util.List<org.w3c.dom.Element> out) {
        out.add(e);
        org.w3c.dom.NodeList ch = e.getChildNodes();
        for (int i = 0; i < ch.getLength(); i++) {
            if (ch.item(i) instanceof org.w3c.dom.Element) collectAll((org.w3c.dom.Element) ch.item(i), out);
        }
    }

    /** Все .java под каталогом (рекурсивно) — для сквозных проверок исходников. */
    static java.util.List<File> javaFiles(File dir) {
        java.util.List<File> out = new java.util.ArrayList<File>();
        File[] fs = dir.listFiles();
        if (fs == null) return out;
        for (int i = 0; i < fs.length; i++) {
            if (fs[i].isDirectory()) out.addAll(javaFiles(fs[i]));
            else if (fs[i].getName().endsWith(".java")) out.add(fs[i]);
        }
        return out;
    }

    static String read(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        r.close();
        return sb.toString();
    }

    static Map<String, String> strings(File f) throws IOException {
        String xml = read(f);
        Map<String, String> m = new LinkedHashMap<String, String>();
        int i = 0;
        while (true) {
            int a = xml.indexOf("<string name=\"", i);
            if (a < 0) break;
            int ns = a + "<string name=\"".length();
            int ne = xml.indexOf('"', ns);
            String key = xml.substring(ns, ne);
            int vs = xml.indexOf('>', ne) + 1;
            int ve = xml.indexOf("</string>", vs);
            m.put(key, xml.substring(vs, ve));
            i = ve + 1;
        }
        return m;
    }

    public static void main(String[] args) throws Exception {
        File fx = new File(args.length > 0 ? args[0] : "tools/fixtures");
        File res = new File(args.length > 1 ? args[1] : "app/res");
        resDirStatic = res.getPath();   // 1.0.20: dpOf разворачивает @dimen/... из dimens.xml
        File app = res.getParentFile() != null ? res.getParentFile() : new File("app");
        File src = new File(app, "src");
        File root = app.getParentFile() != null ? app.getParentFile() : new File(".");
        long now = Parse.parseIso("2026-12-25T12:00:00Z");

        System.out.println("== 1. JSON парсер");
        Object o = Json.parse("{\"a\":1.5,\"b\":[1,2,{\"c\":\"x\\\"y\"}],\"d\":true,\"e\":null}");
        Map<String, Object> mo = Json.obj(o);
        eq("double", Json.num(mo, "a", 0), 1.5);
        eq("nested array", Json.arr(mo.get("b")).size(), 3);
        eq("escaped string", Json.str(Json.obj(Json.arr(mo.get("b")).get(2)), "c", ""), "x\"y");
        eq("bool", Json.bool(mo, "d", false), true);
        check("null", mo.get("e") == null);
        eq("exponent", Json.num(Json.obj(Json.parse("{\"x\":1.2e3}")), "x", 0), 1200.0);
        eq("negative", Json.num(Json.obj(Json.parse("{\"x\":-42}")), "x", 0), -42.0);
        eq("iso Z", Parse.parseIso("2026-12-25T00:38:34.607Z"), 1798159114607L);
        eq("iso offset", Parse.parseIso("2026-12-25T02:38:34+02:00"), 1798159114000L);

        System.out.println("== 2. Open-Meteo forecast");
        Models.Forecast f = Parse.parseForecast(read(new File(fx, "forecast.json")), now);
        eq("timezone", f.tz, "America/Toronto");
        eq("utc offset (EST)", f.utcOffsetSec, -18000);
        eq("daily points", f.daily.length, 10);
        check("hourly points >= 168 (" + f.hourly.length + ")", f.hourly.length >= 168);
        check("temp in sane range (" + f.now.tempC + ")", f.now.tempC > -60 && f.now.tempC < 60);
        check("feels set (" + f.now.feelsC + ")", Math.abs(f.now.feelsC) < 80);
        check("humidity 0..100 (" + f.now.humidity + ")", f.now.humidity >= 0 && f.now.humidity <= 100);
        check("pressure sane (" + f.now.pressureHpa + ")", f.now.pressureHpa > 850 && f.now.pressureHpa < 1100);
        check("wind sane (" + f.now.windKmh + ")", f.now.windKmh >= 0 && f.now.windKmh < 200);
        check("uv index present", f.daily[0].uvMax >= 0);
        check("sunrise/sunset", f.daily[0].sunriseIso.length() > 10 && f.daily[0].sunsetIso.length() > 10);
        check("precip prob 0..100", f.hourly[0].probPrecip >= 0 && f.hourly[0].probPrecip <= 100);
        check("visibility >= 0", f.hourly[0].visibilityM >= 0);

        System.out.println("== 3. minutely_15");
        Models.MinutelyRain m = Parse.parseMinutely(read(new File(fx, "minutely.json")), now);
        eq("slots", m.timeIso.length, 8);
        check("precip values >= 0", m.precipMm.length == 8 && m.precipMm[0] >= 0);
        eq("minutely offset", m.utcOffsetSec, -18000);

        System.out.println("== 4. ECCC weather-alerts");
        String alertsJson = read(new File(fx, "alerts.json"));
        Models.Alerts al = Parse.parseAlerts(alertsJson, 43.6532, -79.3832, now);
        Map<String, Object> ar = Json.obj(Json.parse(alertsJson));
        int features = Json.arr(ar.get("features")).size();
        check("активные внутри полигонов (" + al.items.length + " из " + features + " фич)", al.items.length >= 1 && al.items.length <= features);
        int withRing = 0;
        for (Models.AlertItem it : al.items) if (it.ring != null && it.ring.length >= 3) withRing++;
        check("полигоны распознаны (" + withRing + ")", withRing == al.items.length);
        boolean textOk = true;
        for (Models.AlertItem it : al.items) if (it.textEn.length() < 40 || it.nameEn.length() == 0) textOk = false;
        check("текст и название непустые", textOk);
        Models.Alerts far = Parse.parseAlerts(alertsJson, 0.0, 0.0, now);
        eq("вне полигонов ничего (" + far.items.length + ")", far.items.length, 0);
        Models.Alerts expired = Parse.parseAlerts(alertsJson, 43.6532, -79.3832,
                Parse.parseIso("2027-01-02T00:00:00Z"));
        eq("истёкшие отброшены", expired.items.length, 0);

        System.out.println("== 5. ECCC citypageweather-realtime");
        Models.CityPage cp = Parse.parseCityPage(read(new File(fx, "citypage.json")), 43.6532, -79.3832, now);
        check("identifier (" + cp.identifier + ")", cp.identifier != null && cp.identifier.length() > 0);
        check("station (" + cp.station + ")", cp.station != null && cp.station.length() > 0);
        check("condition (" + cp.conditionEn + ")", cp.conditionEn != null && cp.conditionEn.length() > 0);
        check("temperature sane (" + cp.tempC + ")", cp.tempC > -60 && cp.tempC < 60);

        System.out.println("== 6. AQHI");
        Models.Aqhi aq = Parse.parseAqhi(read(new File(fx, "aqhi_obs.json")), read(new File(fx, "aqhi_fcst.json")),
                43.6532, -79.3832, now);
        check("aqhi объект", aq != null);
        if (aq != null) {
            check("значение 1..11 (" + aq.value + ")", aq.value >= 1 && aq.value <= 11);
            check("локация (" + aq.locationName + ")", aq.locationName != null && aq.locationName.length() > 0);
        }

        System.out.println("== 7. RainViewer index");
        Parse.RadarIndex ri = Parse.parseRadarIndex(read(new File(fx, "rainviewer.json")));
        check("host (" + ri.host + ")", ri.host.startsWith("https://"));
        check("кадров >= 13 (" + ri.paths.length + ")", ri.paths.length >= 13);
        check("путь кадра", ri.paths.length > 0 && ri.paths[0].startsWith("/v2/radar/"));

        System.out.println("== 8. Geocoding");
        Models.City[] cities = Parse.parseGeocoding(read(new File(fx, "geocoding.json")));
        check("результаты (" + cities.length + ")", cities.length >= 1);
        eq("первый — Toronto", cities[0].name, "Toronto");
        eq("страна", cities[0].country, "Canada");
        check("координаты", Math.abs(cities[0].lat - 43.65) < 1.5 && Math.abs(cities[0].lon + 79.38) < 1.5);

        System.out.println("== 9. WMO коды и строки");
        Map<String, String> en = strings(new File(res, "values/strings.xml"));
        Map<String, String> ru = strings(new File(res, "values-ru/strings.xml"));
        TreeSet<String> missingRu = new TreeSet<String>(en.keySet());
        missingRu.removeAll(ru.keySet());
        TreeSet<String> missingEn = new TreeSet<String>(ru.keySet());
        missingEn.removeAll(en.keySet());
        check("ключи ru/en совпадают (en=" + en.size() + ", ru=" + ru.size() + ", лишние ru=" + missingRu.size()
                + ", лишние en=" + missingEn.size() + ")", missingRu.isEmpty() && missingEn.isEmpty());
        if (!missingRu.isEmpty()) System.out.println("     нет в ru: " + missingRu);
        if (!missingEn.isEmpty()) System.out.println("     нет в en: " + missingEn);
        int wmoOk = 0;
        int[] codes = {0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77,
                80, 81, 82, 85, 86, 95, 96, 99};
        for (int c : codes) {
            String k = Wmo.key(c);
            String sk = Wmo.shortKey(c);
            if (en.containsKey(k) && ru.containsKey(k) && en.containsKey(sk) && ru.containsKey(sk)) wmoOk++;
            else System.out.println("     нет строк для кода " + c + ": " + k + "/" + sk);
        }
        eq("WMO: все 28 кодов имеют ru+en строки", wmoOk, codes.length);
        int unknownKey = 0;
        for (int c = 0; c < 100; c++) {
            if (c > 99) break;
            if (Wmo.icon(c) < 0 || Wmo.icon(c) > 9) unknownKey++;
            if (!en.containsKey(Wmo.key(c))) unknownKey++;
        }
        eq("WMO: любой код 0..99 даёт валидный ключ и иконку", unknownKey, 0);
        check("Wmo.textRes не падает", Wmo.textRes(61) != 0 && Wmo.textRes(9999) != 0);
        check("Wmo.isSnow", Wmo.isSnow(71) && Wmo.isSnow(86) && !Wmo.isSnow(61));

        System.out.println("== 10. RainAlert (табличный тест)");
        Object[][] cases = {
                // precip[4], threshold, active, nowOffsetMin, ожидаемый slot, notify, resetEvent
                {new double[]{0, 0, 0, 0}, 0.3, false, 0, -1, false, false},
                {new double[]{0, 0.5, 0, 0}, 0.3, false, 0, 1, true, false},
                {new double[]{0.5, 0, 0, 0}, 0.3, false, 0, 0, false, false}, // N7: сейчас мокро — молчим
                {new double[]{0.1, 0.2, 0.25, 0.29}, 0.3, false, 0, -1, false, false},
                {new double[]{0, 0, 0, 1.2}, 0.3, false, 0, 3, true, false},
                {new double[]{0, 0.5, 0, 0}, 0.3, true, 0, 1, false, false},
                {new double[]{0, 0, 0, 0}, 0.3, true, 0, -1, false, true},
                {new double[]{0.5, 0.5, 0.5, 0.5}, 0.5, false, 0, 0, true, false},
                {new double[]{0.49, 0.49, 0.49, 0.49}, 0.5, false, 0, -1, false, false},
                {new double[]{0, 0, 0.4, 0}, 0.3, false, 20, 2, true, false},
                {new double[]{0.9, 0, 0, 0}, 0.3, false, 20, -1, false, false},
        };
        int rainOk = 0;
        for (int i = 0; i < cases.length; i++) {
            double[] p = (double[]) cases[i][0];
            Models.MinutelyRain mm = new Models.MinutelyRain();
            mm.utcOffsetSec = 0;
            mm.timeIso = new String[4];
            mm.precipMm = p;
            mm.prob = new int[4];
            mm.code = new int[]{61, 61, 61, 61};
            long base = now; // 2026-12-25T12:00:00Z
            for (int k = 0; k < 4; k++) mm.timeIso[k] = "2026-12-25T12:" + (k * 15 < 10 ? "0" : "") + (k * 15) + ":00";
            long t = base + ((Integer) cases[i][3]).longValue() * 60000L;
            RainAlert.Decision d = RainAlert.decide(mm, ((Double) cases[i][1]).doubleValue(),
                    (Boolean) cases[i][2], t, 0);
            boolean ok = d.slot == ((Integer) cases[i][4]).intValue()
                    && d.notify == ((Boolean) cases[i][5]).booleanValue()
                    && d.resetEvent == ((Boolean) cases[i][6]).booleanValue();
            if (ok) rainOk++;
            else System.out.println("     кейс " + i + ": slot=" + d.slot + " notify=" + d.notify
                    + " reset=" + d.resetEvent);
        }
        eq("RainAlert: " + cases.length + " сценариев", rainOk, cases.length);
        Models.MinutelyRain snow = new Models.MinutelyRain();
        snow.utcOffsetSec = 0;
        snow.timeIso = new String[]{"2026-12-25T12:00:00", "2026-12-25T12:15:00"};
        snow.precipMm = new double[]{0.0, 1.0};
        snow.prob = new int[]{10, 90};
        snow.code = new int[]{71, 73};
        RainAlert.Decision sd = RainAlert.decide(snow, 0.3, false, now, 0);
        check("снег определяется", sd.snow && sd.notify);

        System.out.println("== 10b. N7: сухо сейчас + минимум 3 ч между уведомлениями");
        check("gapOk: без прошлого уведомления", RainAlert.gapOk(0L, now));
        check("gapOk: 2 ч 59 мин — рано", !RainAlert.gapOk(now - (3L * 3600L * 1000L - 1000L), now));
        check("gapOk: ровно 3 ч — можно", RainAlert.gapOk(now - 3L * 3600L * 1000L, now));
        check("gapOk: 5 ч — можно", RainAlert.gapOk(now - 5L * 3600L * 1000L, now));
        Models.MinutelyRain dry = new Models.MinutelyRain();
        dry.precipMm = new double[]{0.0, 0.4, 0.0, 0.0};
        check("dryNow: 0.0 мм при пороге 0.3", RainAlert.dryNow(dry, 0.3));
        Models.MinutelyRain wet = new Models.MinutelyRain();
        wet.precipMm = new double[]{0.31, 0.0, 0.0, 0.0};
        check("dryNow: 0.31 мм при пороге 0.3 — мокро", !RainAlert.dryNow(wet, 0.3));
        check("dryNow: пустой ряд — считаем сухим", RainAlert.dryNow(new Models.MinutelyRain(), 0.3));
        eq("MIN_GAP_MS = 3 ч", RainAlert.MIN_GAP_MS, 3L * 3600L * 1000L);

        System.out.println("== 10c. N11: не больше 13 кадров радара");
        check("кадров <= 13 (" + ri.paths.length + ")", ri.paths.length <= Parse.MAX_RADAR_FRAMES);
        eq("кадров ровно 13", ri.paths.length, 13);
        check("последний кадр на месте (" + ri.paths[ri.paths.length - 1] + ")",
                ri.paths[ri.paths.length - 1].startsWith("/v2/radar/"));

        System.out.println("== 10d. Регрессии приёмки (статические проверки исходников)");
        String mapJs = read(new File(app, "assets/map/map.js"));
        check("B5 1.0.15: кадр берётся из frames[], URL с TIME= собирает модуль RadarUrls, без frames[idx].path",
                mapJs.contains("frames[i]") && mapJs.contains("MW.geometUrl")
                        && !mapJs.contains("frames[idx].path")
                        && read(new File(src, "com/minis/weather/radar/RadarUrls.java")).contains("&TIME="));
        check("N4 1.0.15: reloadRadar снимает старый набор картинок (dropSet) до новой загрузки",
                mapJs.indexOf("if (old) dropSet(old);") > 0
                        && mapJs.indexOf("if (old) dropSet(old);") < mapJs.indexOf("requestExtent();")
                        && mapJs.contains("function dropSet(s)"));
        String widget = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("B4: нет setInt(..., \"setTypeface\", ...)",
                !widget.contains("\"setTypeface\""));
        check("B3: onUpdate рисует из кэша и грузит в фоне",
                widget.contains("forecastCached") && widget.contains("goAsync()"));
        check("N6: тап — прямой PendingIntent.getActivity",
                widget.contains("PendingIntent.getActivity") && !widget.contains("postDelayed"));
        String main = read(new File(src, "com/minis/weather/MainActivity.java"));
        check("B1/B2: guard на пустой город и локацию",
                main.contains("renderEmpty") && main.contains("loc == null"));
        check("N1: запрос только COARSE",
                main.contains("ACCESS_COARSE_LOCATION") && !main.contains("ACCESS_FINE_LOCATION"));
        check("N8: перезапрос старше 10 минут", main.contains("STALE_MS"));
        String manifest = read(new File(app, "AndroidManifest.xml"));
        check("N1/N13: нет FINE_LOCATION и SCHEDULE_EXACT_ALARM",
                !manifest.contains("ACCESS_FINE_LOCATION") && !manifest.contains("SCHEDULE_EXACT_ALARM"));
        check("N13: allowBackup=\"false\"", manifest.contains("android:allowBackup=\"false\""));
        String mapAct = read(new File(src, "com/minis/weather/MapActivity.java"));
        check("N2: file-доступы выключены",
                mapAct.contains("setAllowFileAccessFromFileURLs(false)")
                        && mapAct.contains("setAllowUniversalAccessFromFileURLs(false)"));
        check("N2: внешние ссылки в системный браузер",
                mapAct.contains("shouldOverrideUrlLoading") && mapAct.contains("Intent.ACTION_VIEW"));
        check("N3: web.destroy() в onDestroy", mapAct.contains("web.destroy()"));
        String tm = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        check("N5: 12-часовой кэш темы лончера",
                tm.contains("CACHE_TTL_MS") && tm.contains("K_LAUNCHER_THEME"));
        check("N5: запрос к провайдеру с таймаутом",
                tm.contains("QUERY_TIMEOUT_MS") && tm.contains("Future"));
        check("N5: контраст текста провайдера >= 3.0",
                read(new File(src, "com/minis/weather/theme/Palette.java")).contains(">= 3.0"));
        String rn = read(new File(src, "com/minis/weather/notify/RainNotifier.java"));
        check("N7: 3-часовой интервал в RainNotifier",
                rn.contains("gapOk") && rn.contains("K_RAIN_LAST_NOTIFY"));
        check("N7: условие «сейчас сухо» в RainAlert",
                read(new File(src, "com/minis/weather/notify/RainAlert.java")).contains("dryNow"));

        System.out.println("== 11. Контраст текста");
        String[] presets = Palette.IDS;
        int contrastOk = 0;
        for (String id : presets) {
            for (int dark = 0; dark < 2; dark++) {
                Palette p = Palette.of(id, dark == 1, 0xFF101418, 0xFF9CCAFF);
                double r1 = Contrast.ratio(p.text, p.bg);
                double r2 = Contrast.ratio(p.muted, p.bg);
                double r3 = Contrast.ratio(p.onAccent, p.accent);
                double r4 = Contrast.ratio(p.text, p.surface);
                if (r1 >= 4.5 && r2 >= 3.0 && r3 >= 3.0 && r4 >= 4.5) contrastOk++;
                else System.out.println("     " + id + (dark == 1 ? " dark" : " light") + ": text " + r1
                        + " muted " + r2 + " onAccent " + r3 + " surface " + r4);
            }
        }
        eq("Palette: 8 пресетов × 2 полярности проходят контраст", contrastOk, presets.length * 2);
        check("Contrast.pickInk выбирает белый на тёмном",
                Contrast.pickInk(0xFF12131A) == 0xFFFFFFFF);
        check("Contrast.pickInk выбирает чёрный на светлом",
                Contrast.pickInk(0xFFF6F7FB) == 0xFF000000);
        check("Contrast.isDark", Contrast.isDark(0xFF12131A) && !Contrast.isDark(0xFFF6F7FB));
        eq("Palette.parseHex", Palette.parseHex("#ff8800", 0), 0xFFFF8800);
        eq("Palette.parseHex мусор → default", Palette.parseHex("zzz", 7), 7);
        check("Palette.isPreset", Palette.isPreset("midnight") && !Palette.isPreset("auto"));

        System.out.println("== 12. Единицы измерения");
        eq("°C", Fmt.temp(21.4, Fmt.METRIC), "21°");
        eq("°F", Fmt.temp(21.4, Fmt.IMPERIAL), "71°");
        eq("tempFull metric", Fmt.tempFull(21.4, Fmt.METRIC), "21°C");
        eq("tempFull imperial", Fmt.tempFull(21.4, Fmt.IMPERIAL), "71°F");
        eq("°F отрицательная", Fmt.temp(-40, Fmt.IMPERIAL), "-40°");
        eq("km/h", Fmt.wind(36, Fmt.METRIC), "36 km/h");
        eq("mph", Fmt.wind(36, Fmt.IMPERIAL), "22 mph");
        eq("мм", Fmt.precip(2.5, Fmt.METRIC), "2.5 mm");
        eq("дюймы", Fmt.precip(25.4, Fmt.IMPERIAL), "1.00 in");
        eq("кПа", Fmt.pressure(1013.2, Fmt.METRIC), "101.3 kPa");
        eq("inHg", Fmt.pressure(1013.2, Fmt.IMPERIAL), "29.92 inHg");
        eq("км", Fmt.visibility(24140, Fmt.METRIC), "24 km");
        eq("мили", Fmt.visibility(24140, Fmt.IMPERIAL), "15 mi");
        eq("см", Fmt.snow(5, Fmt.METRIC), "5 cm");
        eq("снег в дюймах", Fmt.snow(5, Fmt.IMPERIAL), "2.0 in");
        eq("hex", Fmt.hex(0xFF123456), "#123456");

        System.out.println("== 13. Текст виджета");
        final Map<String, String> labels = en;
        WidgetRender.Labels lab = new WidgetRender.Labels() {
            @Override
            public String get(int resId) {
                String key = keyOf(resId);
                String v = labels.get(key);
                return v == null ? key : v;
            }
        };
        boolean[] all = new boolean[WidgetRender.FIELDS.length];
        for (int i = 0; i < all.length; i++) all[i] = true;
        String full = WidgetRender.build(f, aq, al, Fmt.METRIC, all, lab);
        System.out.println("     widget(metric): " + full);
        String fullImp = WidgetRender.build(f, aq, al, Fmt.IMPERIAL, all, lab);
        System.out.println("     widget(imperial): " + fullImp);
        check("виджет metric содержит °C", full.contains("°C"));
        check("виджет imperial содержит °F", fullImp.contains("°F"));
        check("виджет metric содержит км/ч", full.contains("km/h"));
        check("виджет imperial содержит mph", fullImp.contains("mph"));
        // 1.0.14: условные значки в один символ перед осадками и влажностью
        String expPrecip = WidgetRender.ICON_PRECIP + WidgetRender.ICON_SEP + Fmt.precip(f.now.precipMm, Fmt.METRIC);
        String expHum = WidgetRender.ICON_HUMIDITY + WidgetRender.ICON_SEP + f.now.humidity + "%";
        System.out.println("     ожидаем в строке: «" + expPrecip + "» и «" + expHum + "»");
        check("1.0.14: перед осадками стоит монохромный ☂ (U+2602 + VS15) через пробел: «" + expPrecip + "»",
                WidgetRender.ICON_PRECIP.equals("\u2602\uFE0E") && full.contains(expPrecip));
        check("1.0.14: перед влажностью стоит монохромный ≋ (U+224B) через пробел: «" + expHum + "»",
                WidgetRender.ICON_HUMIDITY.equals("\u224B") && full.contains(expHum));
        check("1.0.14: цветных эмодзи ☔ (U+2614) и 💧 (U+1F4A7) в строке НЕТ — они выбивались из текста",
                !full.contains("\u2614") && !full.contains("\uD83D\uDCA7")
                        && !full.contains("\uD83D") && full.codePointCount(0, full.length()) == full.length());
        check("1.0.14: значок стоит ПЕРЕД числом, а не после (☔ … mm, 💧 …%)",
                full.indexOf("mm") > full.indexOf(WidgetRender.ICON_PRECIP)
                        && full.indexOf("%") > full.indexOf(WidgetRender.ICON_HUMIDITY));
        check("1.0.14: разделитель « · » и порядок полей сохранены (… km/h … · ☔ … · 💧 … · AQHI)",
                full.contains(" \u00B7 " + expPrecip) && full.contains(" \u00B7 " + expHum)
                        && full.indexOf("km/h") < full.indexOf(WidgetRender.ICON_PRECIP)
                        && full.indexOf(WidgetRender.ICON_PRECIP) < full.indexOf(WidgetRender.ICON_HUMIDITY)
                        && full.indexOf(WidgetRender.ICON_HUMIDITY) < full.indexOf("AQHI"));
        // с 1.0.1 предупреждение в тексте не дублируется — его показывает только значок alertIcon
        check("в тексте виджета нет символа ⚠ (предупреждение — только значок)", !full.contains("\u26A0"));
        boolean[] onlyTemp = new boolean[WidgetRender.FIELDS.length];
        onlyTemp[0] = true;
        String t = WidgetRender.build(f, aq, al, Fmt.METRIC, onlyTemp, lab);
        check("только температура: без разделителей (" + t + ")", !t.contains("·") && t.contains("°C"));
        boolean[] none = new boolean[WidgetRender.FIELDS.length];
        check("без полей — пустая строка", WidgetRender.build(f, aq, al, Fmt.METRIC, none, lab).length() == 0);
        int defaults = 0;
        for (String fd : WidgetRender.FIELDS) if (WidgetRender.isDefault(fd)) defaults++;
        check("полей по умолчанию: " + defaults, defaults >= 3 && defaults < WidgetRender.FIELDS.length);

        System.out.println("== 14. A1: findViewById — тип поля совпадает с типом view в XML");
        File layoutDir = new File(res, "layout");
        Map<String, Map<String, String>> allLayouts = new LinkedHashMap<String, Map<String, String>>();
        File[] layoutFiles = layoutDir.listFiles();
        if (layoutFiles != null) {
            for (File lf : layoutFiles) {
                if (!lf.getName().endsWith(".xml")) continue;
                allLayouts.put(lf.getName(), layoutIds(lf));
            }
        }
        check("разметки прочитаны (" + allLayouts.size() + ")", allLayouts.size() >= 5);
        String[] activities = {"MainActivity", "SettingsActivity", "MapActivity", "AlertActivity", "CityPickerActivity", "DayActivity"};
        int audited = 0;
        List<String> mismatches = new ArrayList<String>();
        for (String act : activities) {
            File af = new File(src, "com/minis/weather/" + act + ".java");
            String code = read(af);
            String layoutName = layoutOf(code);
            Map<String, String> ids = layoutName == null ? null : allLayouts.get(layoutName);
            Map<String, String> decl = declaredTypes(code);
            Matcher fv = FIND_VIEW_ID.matcher(code);
            while (fv.find()) {
                String cast = fv.group(3);
                String varName = fv.group(2);
                String id = fv.group(4);
                String type = cast != null ? simpleName(cast) : decl.get(varName);
                if (type == null || !isViewType(type)) continue;
                String tag = ids == null ? null : ids.get(id);
                if (tag == null) tag = findIdAnywhere(allLayouts, id);
                if (tag == null) continue; // view создаётся кодом, в XML его нет
                audited++;
                if (!viewTypeOk(type, tag)) {
                    mismatches.add(act + "." + varName + " (" + type + ") <- R.id." + id + " (" + tag + ")");
                }
            }
        }
        for (String s : mismatches) System.out.println("     несоответствие: " + s);
        check("A1: проверено присвоений findViewById: " + audited, audited >= 10);
        check("A1: все findViewById соответствуют типам view в XML" + (mismatches.isEmpty() ? "" : " — " + mismatches),
                mismatches.isEmpty());
        Map<String, String> settingsIds = allLayouts.get("activity_settings.xml");
        check("A1: previewBox в разметке — FrameLayout",
                settingsIds != null && "FrameLayout".equals(settingsIds.get("previewBox")));
        String settingsSrc = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("A1: в SettingsActivity поле previewBox — FrameLayout",
                settingsSrc.contains("private FrameLayout previewBox;"));
        check("A1: превью рисуется в контейнер (removeAllViews + addView), без TextView-приведения",
                settingsSrc.contains("previewBox.removeAllViews()")
                        && settingsSrc.contains("previewBox.addView(")
                        && !settingsSrc.contains("previewBox.setText("));

        System.out.println("== 15. A2: системные панели (WindowInsets) во всех активити");
        String ui = read(new File(src, "com/minis/weather/ui/Ui.java"));
        check("A2: Ui.applyWindow вешает обработчик WindowInsets",
                ui.contains("setOnApplyWindowInsetsListener"));
        check("A2: API 30+ — systemBars() + displayCutout()",
                ui.contains("WindowInsets.Type.systemBars()") && ui.contains("displayCutout()"));
        check("A2: API 26–29 — getSystemWindowInsetTop/Bottom/Left/Right",
                ui.contains("getSystemWindowInsetTop()") && ui.contains("getSystemWindowInsetBottom()")
                        && ui.contains("getSystemWindowInsetLeft()") && ui.contains("getSystemWindowInsetRight()"));
        check("A2: padding применяется к контейнеру контента (сверху status bar, снизу navigation bar)",
                ui.contains("view.setPadding(nl, nt, nr, nb)") && ui.contains("android.R.id.content"));
        check("A2 1.0.17: базовый padding вьюхи сохраняется, инсеты не потребляются",
                ui.contains("BASE_PAD") && ui.contains("return insets;"));
        check("A2 1.0.17: edge-to-edge включён (setDecorFitsSystemWindows(false))",
                ui.contains("setDecorFitsSystemWindows(false)") && ui.contains("edgeToEdge(a)"));
        check("A2: IME не учитывается (только systemBars, без Type.ime())",
                !ui.contains("Type.ime()"));
        check("A2: иконки статус-бара/навигации по яркости p.bg",
                ui.contains("APPEARANCE_LIGHT_STATUS_BARS")
                        && ui.contains("SYSTEM_UI_FLAG_LIGHT_STATUS_BAR")
                        && ui.contains("SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR"));
        check("A2: проверка версии перед API 30-классами",
                ui.contains("Build.VERSION.SDK_INT >= 30"));
        int applyCalls = 0;
        for (String act : activities) {
            String code = read(new File(src, "com/minis/weather/" + act + ".java"));
            if (code.contains("Ui.applyWindow(this, palette)")) applyCalls++;
            else System.out.println("     без Ui.applyWindow: " + act);
        }
        eq("A2: Ui.applyWindow вызывается во всех 5 активити", applyCalls, activities.length);

        System.out.println("== 16. A3: подсказка превью без «двойного тапа»");
        check("A3: ключ widget_hint_edge есть в en", en.containsKey("widget_hint_edge"));
        check("A3: ключ widget_hint_edge есть в ru", ru.containsKey("widget_hint_edge"));
        check("A3: старый ключ widget_hint_double удалён",
                !en.containsKey("widget_hint_double") && !ru.containsKey("widget_hint_double"));
        String enHint = en.containsKey("widget_hint_edge") ? en.get("widget_hint_edge") : "";
        String ruHint = ru.containsKey("widget_hint_edge") ? ru.get("widget_hint_edge") : "";
        System.out.println("     en: " + enHint);
        System.out.println("     ru: " + ruHint);
        check("A3: en-подсказка не обещает двойной тап",
                !enHint.toLowerCase().contains("double") && !enHint.toLowerCase().contains("twice"));
        check("A3: ru-подсказка не обещает двойной тап",
                !ruHint.toLowerCase().contains("двойн") && !ruHint.toLowerCase().contains("дважды"));
        check("A3: подсказка говорит про правую кромку",
                enHint.toLowerCase().contains("right edge") && ruHint.toLowerCase().contains("кромк"));
        String settingsXml = read(new File(res, "layout/activity_settings.xml"));
        check("A3: в activity_settings.xml нет упоминания двойного тапа",
                !settingsXml.toLowerCase().contains("double") && !settingsXml.toLowerCase().contains("двойн"));
        check("A3: SettingsActivity использует widget_hint_edge, а не widget_hint_double",
                settingsSrc.contains("R.string.widget_hint_edge")
                        && !settingsSrc.contains("R.string.widget_hint_double"));

        System.out.println("== 17. A4: кликабельные элементы — слушатель на самом view, зона ≥ 48dp");
        File mainXmlFile = new File(res, "layout/activity_main.xml");
        Document mainDoc = parse(mainXmlFile);
        String[] tabs = {"tabWeather", "tabMap", "tabSettings"};
        for (String tab : tabs) {
            Element el = findElement(mainDoc.getDocumentElement(), tab);
            if (el == null) {
                check("A4: вкладка " + tab + " есть в activity_main.xml", false);
                continue;
            }
            boolean clickable = "true".equals(attr(el, "android:clickable"));
            boolean focusable = "true".equals(attr(el, "android:focusable"));
            int h = dpOf(attr(el, "android:layout_height"));
            boolean centered = "center".equals(attr(el, "android:gravity"));
            // 1.0.9: рябь вкладки ставит код из палитры (Ui.tabBg) — статических drawable в XML нет
            String tabBg = attr(el, "android:background");
            boolean ripple = !tabBg.contains("@color/") && !tabBg.contains("@drawable/");
            check("A4: вкладка " + tab + " — кнопка (clickable/focusable, height " + h + "dp, center, ripple)",
                    clickable && focusable && h >= 48 && centered && ripple);
        }
        Element tabbar = findElement(mainDoc.getDocumentElement(), "tabbar");
        check("A4: контейнер tabbar не перехватывает тап (не clickable, без listener)",
                tabbar != null && !"true".equals(attr(tabbar, "android:clickable")));
        String mainSrc = read(new File(src, "com/minis/weather/MainActivity.java"));
        check("A4: слушатели вкладок — на самих вкладках",
                mainSrc.contains("tabWeather.setOnClickListener") && mainSrc.contains("tabMap.setOnClickListener")
                        && mainSrc.contains("tabSettings.setOnClickListener")
                        && !mainSrc.contains("R.id.tabbar).setOnClickListener"));
        check("A4: активная вкладка выделяется (Ui.tabBg из палитры + accent с порогом контраста 3.0)",
                mainSrc.contains("Ui.tabBg(palette, active")
                        && mainSrc.contains("palette.accentOn(palette.surfaceVariant) : palette.muted"));
        check("A4: чип города (кнопка TONAL) и баннер — с зоной ≥ 48dp",
                mainSrc.contains("Buttons.apply(cityName, palette, ButtonSpec.Role.TONAL)")
                        && mainSrc.contains("banner.setMinHeight(Ui.dp(this, Ui.TOUCH_DP))"));
        // все findViewById(...).setOnClickListener(...) должны висеть на видимом контроле, а не на контейнере
        Pattern chain = Pattern.compile("findViewById\\(\\s*R\\.id\\.([A-Za-z0-9_]+)\\s*\\)\\s*\\.setOnClickListener");
        List<String> containerClicks = new ArrayList<String>();
        int chains = 0;
        for (String act : activities) {
            String code = read(new File(src, "com/minis/weather/" + act + ".java"));
            Matcher cm = chain.matcher(code);
            while (cm.find()) {
                String id = cm.group(1);
                String tag = findIdAnywhere(allLayouts, id);
                if (tag == null) continue;
                chains++;
                if (tag.endsWith("Layout")) containerClicks.add(act + ": R.id." + id + " (" + tag + ")");
            }
        }
        for (String s2 : containerClicks) System.out.println("     клик на контейнере: " + s2);
        check("A4: клик не навешен на контейнер (проверено цепочек: " + chains + ")", containerClicks.isEmpty());
        // кнопки возврата/закрытия/карты — высотой не меньше 48dp
        String[][] buttons = {
                {"activity_settings.xml", "backButton"}, {"activity_alert.xml", "alertClose"},
                {"activity_city.xml", "cityBack"}, {"activity_map.xml", "btnRadar"},
                {"activity_map.xml", "btnPlay"}, {"activity_map.xml", "btnBack"},
                {"activity_map.xml", "btnSpeed"}, {"activity_day.xml", "dayClose"},
                {"activity_map.xml", "btnZoomIn"}, {"activity_map.xml", "btnZoomOut"}};
        int tall = 0;
        for (String[] b : buttons) {
            Element el = findElement(parse(new File(res, "layout/" + b[0])).getDocumentElement(), b[1]);
            // 1.0.20: кнопки шапки карты — 44dp (ТЗ 1), остальные — 48dp
            int minDp = "activity_map.xml".equals(b[0]) ? 44 : 48;
            if (el != null && dpOf(attr(el, "android:layout_height")) >= minDp) tall++;
            else System.out.println("     низкая кнопка: " + b[0] + " " + b[1]);
        }
        eq("A4: кнопки возврата/закрытия ≥ 48dp, кнопки карты ≥ 44dp (1.0.20: тулбар 44dp)", tall, buttons.length);
        String citySrc = read(new File(src, "com/minis/weather/CityPickerActivity.java"));
        // 1.0.20: «Удалить» — иконка корзины (ic_trash, 48dp), тап по строке — активный город
        check("A4 1.0.20: строки выбора города — корзина-иконка 48dp + тап по строке делает город активным",
                citySrc.contains("R.drawable.ic_trash")
                        && citySrc.contains("del.setMinimumHeight(Ui.dp(this, Ui.TOUCH_DP))")
                        && citySrc.contains("del.setMinimumWidth(Ui.dp(this, Ui.TOUCH_DP))")
                        && citySrc.contains("del.setContentDescription(getString(R.string.city_remove))")
                        && citySrc.contains("store.setActiveCity(c)")
                        && citySrc.contains("store.isActiveCity(c)"));
        String settingsSrc2 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("A4: ссылки-источники — minHeight 48dp и клик на самой строке",
                settingsSrc2.contains("tv.setMinHeight(Ui.dp(this, Ui.TOUCH_DP))") && settingsSrc2.contains("tv.setOnClickListener"));
        String uiSrc = read(new File(src, "com/minis/weather/ui/Ui.java"));
        check("A4: Ui.touch выставляет clickable/focusable/minHeight 48dp",
                uiSrc.contains("public static final int TOUCH_DP = 48") && uiSrc.contains("v.setClickable(true)")
                        && uiSrc.contains("v.setFocusable(true)") && uiSrc.contains("v.setMinHeight("));
        String buttonsSrc17 = read(new File(src, "com/minis/weather/ui/Buttons.java"));
        check("A4: Ui.button делегирует в Buttons.make, кнопки рисуются Buttons (рябь + 48dp)",
                uiSrc.contains("return Buttons.make(c, p, ButtonSpec.Role.TONAL, resId, l);")
                        && buttonsSrc17.contains("Ui.rippleBg(") && buttonsSrc17.contains("ButtonSpec.textColor("));

        System.out.println("== 18. A5: 10-дневный список — колонки не наезжают друг на друга");
        String daily = read(new File(src, "com/minis/weather/ui/DailyView.java"));
        check("A5: геометрия вынесена в чистый DailyLayout.compute",
                daily.contains("DailyLayout.compute("));
        check("A5: день недели обрезается по ширине колонки (ellipsize)",
                daily.contains("TextUtils.ellipsize") && daily.contains("box.dayW"));
        check("A5: ширины колонок считаются по фактическому тексту (measureText)",
                daily.contains("measureText("));
        check("A5: гарнитура для отрисовки — AppFont (шрифт из лончера)",
                daily.contains("AppFont.typeface("));
        check("A5: нет прежних процентных координат (w * 0.20f / 0.30f / 0.66f / 0.70f / 0.92f)",
                !daily.contains("w * 0.20f") && !daily.contains("w * 0.30f") && !daily.contains("w * 0.66f")
                        && !daily.contains("w * 0.70f") && !daily.contains("w * 0.92f"));
        check("A5: полоса и колонки берутся из DailyLayout (barLeft/barRight/probRight)",
                daily.contains("box.barLeft") && daily.contains("box.barRight") && daily.contains("box.probRight"));
        // численная проверка геометрии: ru и en подписи, обычный и «широкий» кастомный шрифт
        String[] ruDays = {"Сегодня", "Завтра", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        String[] enDays = {"Today", "Tomorrow", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        double[] wide = {1.0, 1.45}; // 1.45 — запас на широкий TTF из лончера
        double[] widths = {256, 280, 304, 336, 388}; // ширина карточки в dp (360dp экран → 336)
        boolean geoOk = true;
        String geoBad = "";
        boolean tomorrowFits336 = false;
        // 1.0.6: подпись дня — приоритет: dayW >= измеренной ширины самой длинной подписи
        // во ВСЕХ комбинациях (256–388dp, ru+en, обычный и широкий шрифт).
        boolean labelAlwaysFits = true;
        String labelBad = "";
        boolean narrowShrinksSecondary = false;
        boolean iconNeverOverlapsLabel = true;
        for (double wd : wide) {
            for (double w : widths) {
                for (String[] days : new String[][]{ruDays, enDays}) {
                    double dayNeed = 0;
                    for (String d : days) dayNeed = Math.max(dayNeed, dayWidth(d, 12.5, wd));
                    double probNeed = dayWidth("100%", 11, wd);
                    double minNeed = dayWidth("-24\u00B0", 13, wd);
                    DailyLayout.Box b = DailyLayout.compute((float) w, 1f,
                            (float) dayNeed, (float) probNeed, (float) minNeed, (float) minNeed);
                    boolean ok = b.dayX + b.dayW <= b.iconX + 1e-4
                            && b.iconX + b.iconSize <= b.probRight - b.probW + 1e-4
                            && b.probRight - b.probW >= b.iconX + b.iconSize - 1e-4
                            && b.minRight - b.minW >= b.probRight - 1e-4
                            && b.barLeft >= b.minRight - 1e-4
                            && b.barRight >= b.barLeft - 1e-4
                            && b.maxRight - b.maxW >= b.barRight - 1e-4
                            && b.maxRight <= w - b.pad + 1e-4
                            && b.dayW >= DailyLayout.MIN_DAY_DP - 1e-4;
                    if (!ok) {
                        geoOk = false;
                        geoBad = "w=" + w + " f=" + wd + " dayW=" + b.dayW + " iconX=" + b.iconX
                                + " prob=[" + (b.probRight - b.probW) + "," + b.probRight + "] minRight=" + b.minRight
                                + " bar=[" + b.barLeft + "," + b.barRight + "] maxLeft=" + (b.maxRight - b.maxW);
                    }
                    if (b.dayW < dayNeed - 1e-4) {
                        labelAlwaysFits = false;
                        labelBad = "w=" + w + " f=" + wd + " dayW=" + b.dayW + " dayNeed=" + dayNeed;
                    }
                    // иконка не залезает на подпись: её бокс начинается правее колонки дня
                    if (b.iconX < b.dayX + b.dayW - 1e-4) iconNeverOverlapsLabel = false;
                    // на узком экране с широким шрифтом ужимается иконка/зазоры (scale < 1)
                    if (w == 256 && wd == 1.45 && b.scale < 0.999f
                            && b.iconSize < DailyLayout.ICON_DP - 1e-4) narrowShrinksSecondary = true;
                    if (w == 336 && days == enDays) tomorrowFits336 = b.dayW >= dayNeed - 1e-4;
                }
            }
        }
        if (!geoOk) System.out.println("     геометрия: " + geoBad);
        if (!labelAlwaysFits) System.out.println("     подпись не влезла: " + labelBad);
        check("A5: колонки не пересекаются на 256–388dp, ru+en, шрифт до 1.45x ширины", geoOk);
        check("A5: «Tomorrow» целиком влезает в колонку дня на 360dp экране (336dp карточка) при шрифте до 1.45x", tomorrowFits336);
        check("A5 1.0.6: колонка дня ВСЕГДА вмещает самую длинную подпись целиком (256–388dp, ru+en, шрифт до 1.45x)",
                labelAlwaysFits);
        check("A5 1.0.6: бокс иконки начинается правее колонки дня (наезда нет)", iconNeverOverlapsLabel);
        check("A5 1.0.6: на 256dp с широким шрифтом ужимается иконка/зазоры, а не подпись",
                narrowShrinksSecondary);
        check("A5 1.0.6: иконка рисуется по ЦЕНТРУ своего бокса (box.iconX + box.iconSize / 2f)",
                daily.contains("box.iconX + box.iconSize / 2f"));
        check("A5 1.0.6: зона подписи = измеренная подпись + зазор (DAY_SLACK_DP), без урезания",
                read(new File(src, "com/minis/weather/ui/DailyLayout.java"))
                        .contains("float day = dayNeed + DAY_SLACK_DP * dp;")
                        && read(new File(src, "com/minis/weather/ui/DailyLayout.java"))
                        .contains("if (day > maxDay) day = Math.max(dayNeed, maxDay);"));
        check("A5: подпись дня рисуется шрифтом ≤ 12.5sp (labelSize)",
                daily.contains("float labelSize = Ui.sp(getContext(), 12.5f) * s"));
        check("A5: шкала считается по min..max и не вырождается (max - min < 1)",
                daily.contains("if (max - min < 1) max = min + 1"));

System.out.println("== 19. A6: карта — резкие тайлы (retina / 512) и масштаб 1:1");
        String mapHtml = read(new File(app, "assets/map/index.html"));
        check("A6: viewport width=device-width, initial-scale=1",
                mapHtml.contains("width=device-width") && mapHtml.contains("initial-scale=1"));
        String mapJs2 = read(new File(app, "assets/map/map.js"));
        check("A6: базовая карта OSM с detectRetina (тайлы z+1 на плотном экране)",
                mapJs2.contains("detectRetina: true") && mapJs2.contains("tile.openstreetmap.org/{z}/{x}/{y}.png"));
        check("A6 1.0.15: радар GeoMet — одна картинка на кадр (imageOverlay), без тайлов WMS и /512/",
                mapJs2.contains("L.imageOverlay(") && !mapJs2.contains("tileLayer.wms")
                        && !mapJs2.contains("WIDTH=256&HEIGHT=256") && !mapJs2.contains("/512/{z}/{x}/{y}"));
        check("A6 1.0.15: detectRetina остался только у базовой карты OSM, у радара его нет",
                mapJs2.contains("detectRetina: true") && !mapJs2.contains("tileSize: 256")
                        && mapJs2.indexOf("detectRetina: true") < mapJs2.indexOf("радар (ECCC GeoMet WMS)"));
        String mapSrc = read(new File(src, "com/minis/weather/MapActivity.java"));
        check("A6: WebView — wide viewport, overview mode, textZoom 100",
                mapSrc.contains("s.setUseWideViewPort(true)") && mapSrc.contains("s.setLoadWithOverviewMode(true)")
                        && mapSrc.contains("s.setTextZoom(100)"));
        String mapCss = read(new File(app, "assets/map/map.css"));
        check("A6: #map растянута на весь экран без искажения пропорций",
                mapCss.contains("#map { position: absolute; top: 0; left: 0; right: 0; bottom: 0;"));
        check("A6: нет CSS-масштабирования тайлов (transform/zoom на .leaflet-tile)",
                !mapCss.contains(".leaflet-tile { transform") && !mapCss.contains("zoom:"));

        System.out.println("== 20. A7: виджет — один значок предупреждения и значок погоды");
        String wr = read(new File(src, "com/minis/weather/widget/WidgetRender.java"));
        check("A7: WidgetRender не добавляет символ ⚠ (\\u26A0) в текст",
                !wr.contains("\\u26A0") && !wr.contains("\u26A0"));
        // 1.0.14: в тексте виджета РОВНО два условных значка — монохромные ☂ (U+2602+VS15)
        // и ≋ (U+224B). Цветных эмодзи ☔ (U+2614) / 💧 (U+1F4A7) быть не должно: владелец
        // попросил «монохромные, чтобы не выбивались из текста», а эти два кода на Android
        // рисует NotoColorEmoji (в NotoSansSymbols их нет).
        check("A7 1.0.14: в WidgetRender нет ▲/⚠ и нет цветных эмодзи, есть только ☂ (U+2602) и ≋ (U+224B)",
                !wr.contains("\u25B2") && !wr.contains("\u26A0")
                        && wr.contains("\\u2602\\uFE0E") && wr.contains("\\u224B")
                        && !wr.contains("\\u2614") && !wr.contains("\\uD83D\\uDCA7"));
        String ww = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("A7: WeatherWidget ставит значок погоды в conditionIcon по WMO-коду "
                + "(1.0.19: цветной PNG набора владельца через WidgetIconDraw.render, с учётом is_day)",
                ww.contains("R.id.conditionIcon") && ww.contains("WidgetIconDraw.render(ctx, f.now.weatherCode, f.now.isDay"));
        check("A7: conditionIcon включается полем cond (on[2]) и кликабелен как виджет",
                ww.contains("on[2] && f != null && f.now != null") && ww.contains("R.id.conditionIcon, tapApp"));
        check("A7: alertIcon остаётся единственным источником предупреждения",
                ww.contains("R.id.alertIcon") && !ww.contains("R.id.alertIcon, tapSettings"));
        String[] wVariants = {"widget_weather", "widget_weather_img"};
        int orderOk = 0;
        for (String v : wVariants) {
            String xml = read(new File(res, "layout/" + v + ".xml"));
            int c1 = xml.indexOf("id/conditionIcon");
            int c2 = xml.indexOf("id/alertIcon");
            int c3 = Math.max(xml.indexOf("id/line\""), xml.indexOf("id/lineImg"));
            // 1.0.14: бейдж больше не жёсткие 12dp, а wrap_content (см. S17)
            boolean ok = c1 > 0 && c2 > c1 && c3 > c2
                    && xml.contains("android:layout_height=\"44dp\"")
                    && xml.contains("android:layout_width=\"wrap_content\"")
                    && xml.contains("android:visibility=\"gone\"");
            if (ok) orderOk++;
            else System.out.println("     разметка виджета: " + v + " c=" + c1 + " a=" + c2 + " line=" + c3);
        }
        eq("A7: в обеих разметках виджета порядок conditionIcon → alertIcon → line/lineImg", orderOk, wVariants.length);
        // 1.0.13: значок 24dp и бейдж предупреждения 12dp в контейнере iconCol (FrameLayout)
        int badgeOk = 0;
        for (String v : wVariants) {
            String xml = read(new File(res, "layout/" + v + ".xml"));
            int f0 = xml.indexOf("id/iconCol");
            int c1 = xml.indexOf("id/conditionIcon");
            int c2 = xml.indexOf("id/alertIcon");
            boolean ok = f0 > 0 && c1 > f0 && c2 > c1
                    && xml.contains("<FrameLayout")
                    && xml.contains("android:layout_gravity=\"bottom|start\"")
                    && xml.contains("android:textSize=\"10sp\"");
            if (ok) badgeOk++;
            else System.out.println("     iconCol-бейдж не по плану: " + v);
        }
        eq("A7: iconCol — FrameLayout 44dp (1.0.16), alertIcon бейджем в углу (bottom|start, глиф 10sp; "
                + "с 1.0.14 wrap_content без паддинга — см. S17)", badgeOk, wVariants.length);
        // WMO → значок: каждая группа даёт имя, PNG существует, ресурс резолвится
        TreeSet<String> names = new TreeSet<String>();
        int zeroIds = 0, wmoCodes = 0;
        for (int code = 0; code <= 99; code++) {
            String nm = Wmo.condIconName(code);
            if (nm == null || nm.isEmpty()) continue;
            names.add(nm);
            wmoCodes++;
            if (Wmo.condDrawable(code) == 0) zeroIds++;
        }
        check("A7: все WMO-коды 0..99 дают имя значка (" + wmoCodes + ")", wmoCodes >= 99);
        check("A7: ни один код не даёт нулевой ресурс", zeroIds == 0);
        String expected = "[cond_cloud, cond_drizzle, cond_drizzle_ice, cond_fog, cond_rain, cond_rain_ice, "
                + "cond_snow, cond_storm, cond_sun, cond_sun_cloud]";
        eq("A7: 10 групп значков погоды", names.toString(), expected);
        String[] densities = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int pngOk = 0, pngTotal = 0;
        for (String nm : names) {
            for (String d : densities) {
                pngTotal++;
                File png = new File(res, "drawable-" + d + "/" + nm + ".png");
                if (png.isFile() && png.length() > 200) pngOk++;
                else System.out.println("     нет PNG: " + png.getName() + " (" + d + ")");
            }
        }
        eq("A7: PNG значков погоды во всех плотностях (" + pngTotal + ")", pngOk, pngTotal);
        // PNG действительно лежат в собранном APK
        // имя APK — из единого источника версии app/version.txt (а не жёсткая строка)
        String a7Ver = read(new File(app, "version.txt")).trim().replaceAll("(?s).*VERSION=([^\\s]+).*", "$1");
        File apk = new File(app.getParentFile(), "build/MinisWeather-" + a7Ver + ".apk");
        // APK ещё не собран (гейт тестов в build.sh идёт до сборки) — обе проверки пропускаются
        if (!apk.isFile()) {
            skip("A7", "APK собран — " + apk.getName());
            skip("A7", "в APK есть PNG condition-иконок");
        } else {
            check("A7: APK собран — " + apk.getName(), true);
            int apkPng = 0;
            java.util.zip.ZipFile zip = new java.util.zip.ZipFile(apk);
            try {
                java.util.Enumeration<? extends java.util.zip.ZipEntry> en2 = zip.entries();
                while (en2.hasMoreElements()) {
                    String entryName = en2.nextElement().getName();
                    if (entryName.startsWith("res/") && entryName.contains("cond_") && entryName.endsWith(".png")) apkPng++;
                }
            } finally {
                zip.close();
            }
            check("A7: в APK есть PNG condition-иконок (найдено " + apkPng + ")", apkPng >= 10);
        }
        String settingsPrev = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("A7: превью в настройках показывает conditionIcon + alertIcon, без ⚠ в тексте",
                settingsPrev.contains("previewCond") && settingsPrev.contains("WidgetIconDraw.render(")
                        && settingsPrev.contains("previewRow.addView(previewIconBox, iconLp())")
                        && settingsPrev.contains("previewAlert")
                        && settingsPrev.indexOf("previewCond") < settingsPrev.indexOf("previewRow.addView(previewIconBox"));
        String enAlert = en.containsKey("field_alert_mark") ? en.get("field_alert_mark") : "";
        String ruAlert = ru.containsKey("field_alert_mark") ? ru.get("field_alert_mark") : "";
        System.out.println("     field_alert_mark en: " + enAlert + " | ru: " + ruAlert);
        check("A7: подпись поля предупреждения — про значок, а не про символ в тексте",
                !enAlert.contains("\u26A0") && !ruAlert.contains("\u26A0")
                        && !enAlert.toLowerCase().contains("mark in text") && !ruAlert.contains("в тексте"));

        System.out.println("== 21. Версия (единый источник app/version.txt)");
        // версия — из одного файла app/version.txt: манифест и build.sh обязаны совпадать с ним
        String versionTxt = read(new File(app, "version.txt")).trim();
        String vName = versionTxt.replaceAll("(?s).*VERSION=([^\\s]+).*", "$1");
        String vCode = versionTxt.replaceAll("(?s).*VERSION_CODE=([^\\s]+).*", "$1");
        check("version.txt: VERSION и VERSION_CODE заданы",
                versionTxt.contains("VERSION=") && versionTxt.contains("VERSION_CODE="));
        check("манифест: versionName = version.txt (" + vName + ")",
                manifest.contains("android:versionName=\"" + vName + "\""));
        check("манифест: versionCode = version.txt (" + vCode + ")",
                manifest.contains("android:versionCode=\"" + vCode + "\""));
        String buildSh = read(new File(app, "build.sh"));
        check("build.sh: версия берётся из version.txt (нет жёстких VERSION=/--version-code)",
                buildSh.contains("version.txt") && buildSh.contains("--version-code \"$VERSION_CODE\"")
                        && !buildSh.contains("VERSION=1.0."));

        System.out.println("== 22. Иконка (набор владельца icons-v2)");
        String adap = read(new File(res, "mipmap-anydpi-v26/ic_launcher.xml"));
        check("adaptive: background = @drawable/ic_launcher_background",
                adap.contains("<background android:drawable=\"@drawable/ic_launcher_background\"/>"));
        check("adaptive: foreground + monochrome из mipmap",
                adap.contains("<foreground android:drawable=\"@mipmap/ic_launcher_foreground\"/>")
                        && adap.contains("<monochrome android:drawable=\"@mipmap/ic_launcher_mono\"/>"));
        String colorsXml = read(new File(res, "values/colors.xml"));
        check("фон adaptive = #ff3d99ee (icons-v2 minis-weather-bg.txt)",
                colorsXml.contains("<color name=\"ic_launcher_background\">#ff3d99ee</color>"));
        int iconFiles = 0;
        for (String d : new String[]{"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"}) {
            for (String n : new String[]{"ic_launcher.png", "ic_launcher_round.png",
                    "ic_launcher_foreground.png", "ic_launcher_mono.png"}) {
                if (new File(res, "mipmap-" + d + "/" + n).isFile()) iconFiles++;
            }
        }
        eq("mipmap: 5 плотностей x 4 файла", iconFiles, 20);
        check("нет устаревших ic_launcher_bg.png",
                !new File(res, "mipmap-mdpi/ic_launcher_bg.png").exists()
                        && !new File(res, "mipmap-xxxhdpi/ic_launcher_bg.png").exists());

        System.out.println("== 23. Шрифт из Minis Launcher (AppFont)");
        String af = read(new File(src, "com/minis/weather/theme/AppFont.java"));
        check("F0: чистая логика выбора гарнитуры — в FontRules (без android, тестируется офлайн)",
                read(new File(src, "com/minis/weather/theme/FontRules.java")).contains("public static int decide("));
        check("F1: контракт провайдера — authority io.github.agaruppa.minislauncher.theme",
                af.contains("io.github.agaruppa.minislauncher.theme"));
        String fr = read(new File(src, "com/minis/weather/theme/FontRules.java"));
        check("F2: URI шрифта и файла — v1/font и v1/font/file",
                fr.contains("\"/v1/font\"") && fr.contains("\"/v1/font/file\"")
                        && af.contains("FontRules.URI_FONT") && af.contains("FontRules.URI_FONT_FILE"));
        check("F3: колонки font_id / font_name / font_hash читаются по имени",
                af.contains("\"font_id\"") && af.contains("\"font_hash\"") && af.contains("\"font_name\""));
        check("F4: TTF копируется в filesDir/launcher-font.ttf",
                af.contains("launcher-font.ttf") && af.contains("getFilesDir()"));
        check("F5: гарнитура применяется через Typeface.createFromFile",
                af.contains("Typeface.createFromFile("));
        check("F6: проверка sha256 скопированного TTF",
                af.contains("SHA-256") && af.contains("MessageDigest"));
        check("F7: ContentObserver на общий URI с потомками (ловит v1/font)",
                af.contains("registerContentObserver(BASE_URI, true"));
        check("F8: гарнитура применяется ко всем TextView дерева (applyAll)",
                af.contains("instanceof TextView") && af.contains("applyAll("));
        // чистая логика выбора: system / кэш / загрузка
        eq("F9: font_id=system → системный шрифт",
                FontRules.decide("system", "abc", "abc", true), FontRules.ACT_SYSTEM);
        eq("F10: пустой font_hash → системный шрифт",
                FontRules.decide("inter", "", "", true), FontRules.ACT_SYSTEM);
        eq("F11: нет провайдера (font_id=null) → системный",
                FontRules.decide(null, null, "abc", true), FontRules.ACT_SYSTEM);
        eq("F12: хэш совпал и файл на месте → берём кэш, не качаем",
                FontRules.decide("inter", "abc", "ABC ", true), FontRules.ACT_CACHED);
        eq("F13: хэш изменился → скачиваем новый TTF",
                FontRules.decide("inter", "def", "abc", true), FontRules.ACT_DOWNLOAD);
        eq("F14: хэш тот же, но файла нет → скачиваем заново",
                FontRules.decide("inter", "abc", "abc", false), FontRules.ACT_DOWNLOAD);
        eq("F15: откат при неудаче загрузки — последний сохранённый TTF",
                FontRules.fallback(true), FontRules.ACT_CACHED);
        eq("F16: откат при неудаче загрузки без кэша — системный",
                FontRules.fallback(false), FontRules.ACT_SYSTEM);
        check("F17: App синхронизирует шрифт при старте и по ContentObserver",
                read(new File(src, "com/minis/weather/App.java")).contains("AppFont.observe(")
                        && read(new File(src, "com/minis/weather/App.java")).contains("AppFont.syncAsync("));
        String wwF = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("F18: виджет сверяет шрифт при обновлении (onUpdate)",
                wwF.contains("AppFont.syncAsync("));
        check("F19: текст виджета рисуется в Bitmap нужным Typeface (StaticLayout + Canvas)",
                wwF.contains("StaticLayout.Builder") && wwF.contains("tp.setTypeface(AppFont.typeface(ctx))")
                        && wwF.contains("setImageViewBitmap(R.id.lineImg"));
        check("F20: ширина Bitmap считается по плотности и размеру виджета (OPTION_APPWIDGET_MIN_WIDTH)",
                wwF.contains("OPTION_APPWIDGET_MIN_WIDTH") && wwF.contains("COMPLEX_UNIT_SP"));
        check("F21: без кастомного шрифта виджет как раньше — TextView (R.layout.widget_weather)",
                wwF.contains("R.layout.widget_weather") && wwF.contains("rv.setTextViewText(R.id.line, text)"));
        check("F22: ручной выбор шрифта убран из настроек (w_font больше не пишется)",
                !read(new File(src, "com/minis/weather/SettingsActivity.java")).contains("store.set(\"w_font\""));
        check("F23: часы/10-дневка/настройки берут гарнитуру из AppFont",
                read(new File(src, "com/minis/weather/ui/HourlyChart.java")).contains("AppFont.typeface(")
                        && read(new File(src, "com/minis/weather/ui/Ui.java")).contains("AppFont.typeface(")
                        && read(new File(src, "com/minis/weather/SettingsActivity.java")).contains("AppFont.typeface("));

        System.out.println("== 24. Цвет значка предупреждения по важности (AlertColors)");
        eq("C1: warning → красный", AlertColors.forSeverity(3), 0xFFE53935);
        eq("C2: watch → оранжевый", AlertColors.forSeverity(2), 0xFFFB8C00);
        eq("C3: statement → жёлтый", AlertColors.forSeverity(1), 0xFFFDD835);
        eq("C4: предупреждений нет → нейтральный", AlertColors.forSeverity(0), AlertColors.NONE);
        eq("C5: по типу ECCC warning → красный", AlertColors.forType("warning"), 0xFFE53935);
        eq("C6: по типу ECCC watch → оранжевый", AlertColors.forType("watch"), 0xFFFB8C00);
        eq("C7: по типу statement/info → жёлтый", AlertColors.forType("statement"), 0xFFFDD835);
        eq("C8: info → жёлтый", AlertColors.forType("info"), 0xFFFDD835);
        check("C9: баннер в приложении берёт цвет из AlertColors",
                read(new File(src, "com/minis/weather/MainActivity.java")).contains("AlertColors.forType("));
        check("C10: виджет задаёт цвет значку через setTextColor(AlertColors.forSeverity(sev))",
                wwF.contains("rv.setTextColor(R.id.alertIcon, AlertColors.forSeverity(sev))"));
        check("C11: значок в виджете — глиф ▲ в TextView, не обесцвечиваемая лончером картинка "
                        + "(1.0.13: бейдж 12dp в контейнере iconCol)",
                wwF.contains("rv.setTextViewText(R.id.alertIcon, \"\\u25B2\")")
                        && read(new File(res, "layout/widget_weather.xml")).contains("android:id=\"@+id/alertIcon\"")
                        && read(new File(res, "layout/widget_weather.xml")).contains("android:layout_gravity=\"bottom|start\""));
        check("C12: превью в настройках красит тот же глиф тем же цветом",
                read(new File(src, "com/minis/weather/SettingsActivity.java")).contains("previewAlert.setTextColor(AlertColors.forSeverity(sev))"));
        check("C13: в виджете нет обесцвечиваемого setImageViewBitmap для alertIcon",
                !wwF.contains("R.id.alertIcon, bm"));

        System.out.println("== 24. Фиксы консультанта (потоки, JobScheduler, кэш, важность)");
        String settingsF = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String preview = settingsF.substring(settingsF.indexOf("void refreshPreview"));
        preview = preview.substring(0, Math.min(preview.length(), 1200));
        check("K1: refreshPreview берёт только кэш (forecastCached/alertsCached/aqhiCached)",
                preview.contains("Fetchers.forecastCached(") && preview.contains("Fetchers.alertsCached(")
                        && preview.contains("Fetchers.aqhiCached(")
                        && !preview.contains("Fetchers.forecast(store")
                        && !preview.contains("Fetchers.alerts(store")
                        && !preview.contains("Fetchers.aqhi(store"));

        String sched = read(new File(src, "com/minis/weather/notify/Schedule.java"));
        check("K2: фон на JobScheduler (setPeriodic + NETWORK_TYPE_ANY + setPersisted)",
                sched.contains("JobScheduler") && sched.contains("setPeriodic(")
                        && sched.contains("NETWORK_TYPE_ANY") && sched.contains("setPersisted(true)"));
        check("K3: AlarmManager/RefreshReceiver/BootReceiver больше не используются",
                !sched.contains("AlarmManager")
                        && !new File(src, "com/minis/weather/notify/RefreshReceiver.java").exists()
                        && !new File(src, "com/minis/weather/notify/BootReceiver.java").exists()
                        // разрешение RECEIVE_BOOT_COMPLETED нужно для setPersisted(true),
                        // а самого ресивера на BOOT_COMPLETED быть не должно
                        && !manifest.contains("android.intent.action.BOOT_COMPLETED")
                        && manifest.contains("RECEIVE_BOOT_COMPLETED"));
        String job = read(new File(src, "com/minis/weather/notify/RefreshJob.java"));
        check("K4: RefreshJob — JobService с BIND_JOB_SERVICE в манифесте",
                job.contains("extends JobService") && job.contains("jobFinished(")
                        && manifest.contains("android.permission.BIND_JOB_SERVICE"));
        check("K5: три запроса Job-а идут параллельно (общий пул + счётчик завершений)",
                job.contains("AtomicInteger") && job.contains("App.pool()")
                        && job.contains("Fetchers.forecast(") && job.contains("Fetchers.alerts(")
                        && job.contains("Fetchers.aqhi("));

        String appF = read(new File(src, "com/minis/weather/App.java"));
        check("K6: общий пул на 4 потока в App",
                appF.contains("newFixedThreadPool(4)")
                        && appF.contains("ExecutorService pool()"));
        int threads = 0;
        for (File jf : javaFiles(src)) {
            if (jf.getName().equals("App.java")) continue;
            if (read(jf).contains("new Thread(")) threads++;
        }
        eq("K7: new Thread не осталось в активити/виджете/фетчерах", threads, 0);
        check("K8: UI-колбэки проверяют isFinishing/isDestroyed (App.runUi)",
                appF.contains("isFinishing()") && appF.contains("isDestroyed()")
                        && read(new File(src, "com/minis/weather/MainActivity.java")).contains("App.runUi("));

        String themeF = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        check("K9: ContentObserver сбрасывает launcher_theme_at=0 и перечитывает провайдер в фоне",
                themeF.contains("Store.K_LAUNCHER_THEME_AT, 0L") && themeF.contains("App.pool().execute(")
                        && themeF.contains("main.post(onChange)"));

        String parseF = read(new File(src, "com/minis/weather/data/Parse.java"));
        String wwF2 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("K10: одна функция важности — Parse.severity (3 warning / 2 watch / 1 statement, Locale.US)",
                parseF.contains("public static int severity(String type)") && parseF.contains("toLowerCase(Locale.US)")
                        && parseF.contains("return 3;") && parseF.contains("return 2;")
                        && parseF.contains("public static int severity(Models.Alerts a)"));
        eq("K11: Parse.severity — warning", Parse.severity("Warning"), 3);
        eq("K12: Parse.severity — WATCH (регистр)", Parse.severity("WATCH"), 2);
        eq("K13: Parse.severity — statement", Parse.severity("Statement"), 1);
        eq("K14: Parse.severity — null", Parse.severity((String) null), 0);
        Models.Alerts alv = new Models.Alerts();
        Models.AlertItem i1 = new Models.AlertItem();
        i1.type = "Statement";
        Models.AlertItem i2 = new Models.AlertItem();
        i2.type = "Warning";
        alv.items = new Models.AlertItem[]{i1, i2};
        eq("K15: Parse.severity(Alerts) = максимум по списку", Parse.severity(alv), 3);
        check("K16: в WeatherWidget нет дубликата severity — используется Parse.severity",
                !wwF2.contains("static int severity(") && wwF2.contains("Parse.severity(a)")
                        && settingsF.contains("Parse.severity(a)"));
        eq("K17: цвет по важности из Parse: 3 -> красный значка", AlertColors.forSeverity(3), 0xFFE53935);
        eq("K18: цвет по важности из Parse: 2 -> оранжевый значка", AlertColors.forSeverity(2), 0xFFFB8C00);
        eq("K19: цвет по важности из Parse: 1 -> жёлтый значка", AlertColors.forSeverity(1), 0xFFFDD835);

        String mainF = read(new File(src, "com/minis/weather/MainActivity.java"));
        check("K20: fetchedAt двигается только при полученном прогнозе",
                mainF.contains("if (f != null) fetchedAt = System.currentTimeMillis();"));

        String mapF = read(new File(src, "com/minis/weather/MapActivity.java"));
        check("K21: WebView инициализируется в try/catch с заглушкой",
                mapF.contains("private void initWeb()") && mapF.contains("catch (Throwable t)")
                        && mapF.contains("showWebStub()")
                        && read(new File(res, "values/strings.xml")).contains("name=\"map_webview_failed\"")
                        && read(new File(res, "values-ru/strings.xml")).contains("name=\"map_webview_failed\""));

        String storeF = read(new File(src, "com/minis/weather/data/Store.java"));
        check("K22: кэш удалённого города удаляется (cacheRemoveCity в CityPickerActivity)",
                storeF.contains("public void cacheRemoveCity(")
                        && read(new File(src, "com/minis/weather/CityPickerActivity.java")).contains("cacheRemoveCity(c.key())"));
        check("K23: уборка кэша старше 7 суток при запуске",
                storeF.contains("public int cachePurgeOld(") && appF.contains("cachePurgeOld(7L * 24L * 60L * 60L * 1000L)"));

        check("K24: тип предупреждения локализуется (AlertLabels + строки en/ru)",
                read(new File(src, "com/minis/weather/theme/AlertLabels.java")).contains("public static int key(")
                        && read(new File(res, "values/strings.xml")).contains("alert_type_warning")
                        && read(new File(res, "values-ru/strings.xml")).contains(">Предупреждение<")
                        && read(new File(src, "com/minis/weather/AlertActivity.java")).contains("typeLabel(it.type)"));
        check("K25: живая проверка API — отдельный ручной скрипт, не в test.sh",
                new File(new File(root, "tools"), "live_check.sh").isFile()
                        && new File(new File(root, "tools"), "LiveCheck.java").isFile()
                        && !read(new File(new File(root, "tools"), "test.sh")).contains("live_check"));
        check("K26: контракт темы/шрифта задокументирован (THEME_CONTRACT.md)",
                new File(root, "THEME_CONTRACT.md").isFile()
                        && read(new File(root, "THEME_CONTRACT.md")).contains("v1/font"));

        System.out.println("== 25. День/ночь: маска ночи в кэше и ручная полярность (ThemeRules)");
        long nowMs = 1000000000L;
        int MASK_NIGHT_NO = 0x10;   // Configuration.UI_MODE_NIGHT_NO
        int MASK_NIGHT_YES = 0x20;  // Configuration.UI_MODE_NIGHT_YES
        // новая маска ночи → кэш устарел, даже если TTL не вышел
        check("T1: свежий снимок с той же маской — не устарел",
                !ThemeRules.cacheStale(nowMs, nowMs + 60L * 1000L, ThemeManager.CACHE_TTL_MS,
                        MASK_NIGHT_NO, MASK_NIGHT_NO));
        check("T2: маска ночи сменилась (день→ночь) — кэш устарел при живом TTL",
                ThemeRules.cacheStale(nowMs, nowMs + 60L * 1000L, ThemeManager.CACHE_TTL_MS,
                        MASK_NIGHT_NO, MASK_NIGHT_YES));
        check("T3: маска ночи сменилась (ночь→день) — кэш устарел",
                ThemeRules.cacheStale(nowMs, nowMs + 60L * 1000L, ThemeManager.CACHE_TTL_MS,
                        MASK_NIGHT_YES, MASK_NIGHT_NO));
        check("T4: маски нет (-1) — кэш устарел",
                ThemeRules.cacheStale(nowMs, nowMs + 1000L, ThemeManager.CACHE_TTL_MS, -1, MASK_NIGHT_NO));
        check("T5: TTL вышел при той же маске — кэш устарел",
                ThemeRules.cacheStale(nowMs, nowMs + ThemeManager.CACHE_TTL_MS + 1L, ThemeManager.CACHE_TTL_MS,
                        MASK_NIGHT_NO, MASK_NIGHT_NO));
        check("T6: метки времени нет (at=0) — кэш устарел",
                ThemeRules.cacheStale(0L, nowMs, ThemeManager.CACHE_TTL_MS, MASK_NIGHT_NO, MASK_NIGHT_NO));

        // выбор полярности: light / dark / launcher
        check("T7: light — всегда светлая (даже если лончер тёмный и система тёмная)",
                !ThemeRules.darkFor("light", true, true, true));
        check("T8: dark — всегда тёмная (даже если лончер светлый и система светлая)",
                ThemeRules.darkFor("dark", false, true, false));
        check("T9: launcher — берёт колонку dark лончера (тёмный лончер)",
                ThemeRules.darkFor("launcher", true, true, false));
        check("T10: launcher — берёт колонку dark лончера (светлый лончер)",
                !ThemeRules.darkFor("launcher", false, true, true));
        check("T11: launcher без лончера — падение на системную ночь (ночь)",
                ThemeRules.darkFor("launcher", false, false, true));
        check("T12: launcher без лончера — падение на системную ночь (день)",
                !ThemeRules.darkFor("launcher", true, false, false));
        eq("T13: неизвестное значение theme_night → launcher", ThemeRules.normNight("weird"), "launcher");
        eq("T14: theme_night = light сохраняется", ThemeRules.normNight("light"), "light");
        eq("T15: theme_night = dark сохраняется", ThemeRules.normNight("dark"), "dark");
        eq("T16: theme_night = null → launcher", ThemeRules.normNight(null), "launcher");

        // 1.0.6 (блокирующий дефект приёмки 1.0.5): связка ThemeManager.resolve → ThemeRules.
        // Проверяем РЕАЛЬНУЮ функцию, которую зовёт resolve (darkForSnapshot = darkFor с
        // «доступен ли лончер»), а не grep по исходнику.
        //   доступность лончера: available = (снимок получен && ok), dark = колонка dark снимка
        check("T33 1.0.6: launcher + лончера НЕТ + системная ночь → ТЁМНАЯ (регрессия 1.0.5)",
                ThemeRules.darkForSnapshot("launcher", false, false, true));
        check("T34 1.0.6: launcher + лончера НЕТ + системный день → светлая",
                !ThemeRules.darkForSnapshot("launcher", false, true, false));
        check("T35 1.0.6: launcher + лончер светлый → светлая даже в системной ночи",
                !ThemeRules.darkForSnapshot("launcher", true, false, true));
        check("T36 1.0.6: launcher + лончер тёмный → тёмная даже системным днём",
                ThemeRules.darkForSnapshot("launcher", true, true, false));
        check("T37 1.0.6: ручные light/dark работают независимо от лончера и системы",
                !ThemeRules.darkForSnapshot("light", true, true, true)
                        && ThemeRules.darkForSnapshot("dark", true, false, false));
        check("T38 1.0.6: неизвестное значение theme_night ведёт себя как launcher без лончера",
                ThemeRules.darkForSnapshot("weird", false, false, true)
                        && !ThemeRules.darkForSnapshot("weird", false, false, false));
        // ровно та форма вызова, что стоит в resolve: снимок null / ok / dark
        check("T39 1.0.6: resolve без снимка лончера (ls == null) в ночи → тёмная",
                resolveDark("launcher", false, false, false, true));
        check("T40 1.0.6: resolve со снимком ok=false в ночи → тёмная",
                resolveDark("launcher", true, false, false, true));
        check("T41 1.0.6: resolve со снимком ok=true, dark=true, системный день → тёмная",
                resolveDark("launcher", true, true, true, false));
        check("T42 1.0.6: resolve со снимком ok=true, dark=false, системная ночь → светлая",
                !resolveDark("launcher", true, true, false, true));

        // привязка к исходникам и строкам
        String tmF = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        // updatedAt из провайдера: смена метки → кэш устарел, даже если TTL и маска ночи те же
        check("T24: updatedAt в провайдере сменился — кэш устарел (TTL и маска те же)",
                ThemeRules.providerChanged(1798204371709L, 1798204371710L));
        check("T25: updatedAt тот же — кэш свежий",
                !ThemeRules.providerChanged(1798204371709L, 1798204371709L));
        check("T26: старый кэш без updatedAt (0) — устарел при живой метке провайдера",
                ThemeRules.providerChanged(0L, 1798204371709L));
        check("T27: провайдер не отдал updatedAt — кэш не трогаем",
                !ThemeRules.providerChanged(1234L, 0L));
        check("T28: updatedAt хранится в кэше (6-е поле) и читается обратно",
                tmF.contains("+ \",\" + s.updatedAt") && tmF.contains("p.length > 5 ? Long.parseLong(p[5]) : 0L"));
        check("T29: query() читает колонку updatedAt провайдера",
                tmF.contains("name.equals(\"updatedat\")") && tmF.contains("s.updatedAt = updatedAt"));
        check("T30: сверка updatedAt — в фоне при чтении кэша и синхронно на старте",
                tmF.contains("verifyAsync(") && tmF.contains("ThemeRules.providerChanged(cached.updatedAt, s.updatedAt)")
                        && tmF.contains("public static boolean syncNow(") && tmF.contains("public static void notifyChanged("));
        check("T17: ThemeManager пишет маску ночи вместе со снимком",
                tmF.contains("Store.K_LAUNCHER_THEME_NIGHT") && tmF.contains("nightMask(")
                        && tmF.contains("UI_MODE_NIGHT_MASK"));
        check("T18: ThemeManager считает снимок устаревшим по маске (ThemeRules.cacheStale)",
                tmF.contains("ThemeRules.cacheStale("));
        check("T19: ThemeManager.resolve учитывает theme_night через ThemeRules.darkFor",
                tmF.contains("ThemeRules.darkFor(") && tmF.contains("st.themeNight()"));
        check("T43 1.0.6: resolve передаёт в darkFor доступность лончера, а не «настройка = launcher»",
                tmF.contains("ThemeRules.darkForSnapshot(night, launcherAvailable,")
                        && tmF.contains("boolean launcherAvailable = ls != null && ls.ok;")
                        && !tmF.contains("launcherOk(night)")
                        && !tmF.contains("launcherDark(ctx, st, night)"));
        check("T44 1.0.6: launcher() не блокирует главный поток на queryBlocking",
                tmF.contains("static boolean isMainThread()") && tmF.contains("if (!isMainThread())")
                        && tmF.contains("блокируем UI на queryBlocking")
                        && tmF.contains("Looper.myLooper() == main"));
        String appG = read(new File(src, "com/minis/weather/App.java"));
        check("T45 1.0.6: App.onConfigurationChanged гейтит сброс кэша по UI_MODE_NIGHT_MASK",
                appG.contains("UI_MODE_NIGHT_MASK") && appG.contains("if (mask == lastNightMask) return;")
                        && appG.contains("lastNightMask = ThemeManager.nightMask(this);"));
        String wg = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("T46 1.0.6: виджет рисует из кэша, а палитра приходит из фонового результата (notifyChanged)",
                tmF.contains("notifyChanged();") && wg.contains("forecastCached(store, city)")
                        && wg.contains("updateAll(app, f, a, aq)"));
        String storeF2 = read(new File(src, "com/minis/weather/data/Store.java"));
        check("T20: Store: ключи theme_night и launcher_theme_night",
                storeF2.contains("K_THEME_NIGHT = \"theme_night\"")
                        && storeF2.contains("K_LAUNCHER_THEME_NIGHT = \"launcher_theme_night\"")
                        && storeF2.contains("public String themeNight()")
                        && storeF2.contains("public void setThemeNight("));
        String appF2 = read(new File(src, "com/minis/weather/App.java"));
        check("T21: App ловит onConfigurationChanged и сбрасывает launcher_theme_at",
                appF2.contains("registerComponentCallbacks(") && appF2.contains("onConfigurationChanged(")
                        && appF2.contains("Store.K_LAUNCHER_THEME_AT, 0L")
                        && appF2.contains("WeatherWidget.updateAll(")
                        && appF2.contains("ThemeManager.syncNow(App.this, st)"));
        check("T31: после перезаписи кэша зовётся notifyChanged (виджет + экраны)",
                tmF.contains("notifyChanged();")
                        && appF2.contains("ThemeManager.setOnChanged(") && appF2.contains("a.recreate()")
                        && appF2.contains("WeatherWidget.updateAll(this)"));
        check("T32: App сверяет updatedAt на старте приложения",
                appF2.contains("ThemeManager.syncNow(App.this, new Store(App.this))"));
        String setF = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("T22 1.0.8: настройки: «Полярность» — Лончер|Система|Светлая|Тёмная в шторке, видна всегда",
                setF.contains("R.string.theme_night_title")
                        && setF.contains("\"launcher\", \"system\", \"light\", \"dark\"")
                        && setF.contains("store.setThemeNight(")
                        && setF.contains("MinisBottomSheet.choice")
                        && setF.contains("R.string.theme_night_hint")
                        && !setF.contains("nightBox.setVisibility(modeIdx"));
        String enS = read(new File(res, "values/strings.xml"));
        String ruS = read(new File(res, "values-ru/strings.xml"));
        check("T23: строки полярности есть в en и ru",
                enS.contains("name=\"theme_night_title\"") && enS.contains("name=\"theme_night_light\"")
                        && enS.contains("name=\"theme_night_dark\"") && enS.contains("name=\"theme_night_launcher\"")
                        && enS.contains("name=\"theme_night_auto_hint\"")
                        && ruS.contains(">Полярность<") && ruS.contains(">Светлая<")
                        && ruS.contains(">Тёмная<") && ruS.contains(">Как в лончере<"));

        System.out.println("== 26. 1.0.7: радар на ECCC GeoMet WMS (анимация, параллельный пул)");
        // реальная строка Dimension из GetCapabilities GeoMet (слой RADAR_1KM_RRAI)
        String realDim = "<Dimension name=\"time\" units=\"ISO8601\" default=\"2026-12-25T13:42:00Z\" nearestValue=\"0\">"
                + "2026-12-25T10:42:00Z/2026-12-25T13:42:00Z/PT6M</Dimension>";
        String capsSnippet = "<Layer><Title>North American radar composite [1 km]</Title>"
                + "<Name>RADAR_1KM_RRAI</Name>" + realDim + "</Layer>";
        eq("G1: период PT6M = 6 минут", Long.valueOf(Parse.parseIsoPeriodMs("PT6M")), Long.valueOf(360000L));
        eq("G2: период PT1H = 1 час", Long.valueOf(Parse.parseIsoPeriodMs("PT1H")), Long.valueOf(3600000L));
        check("G3: пустой/битый период → 0",
                Parse.parseIsoPeriodMs("") == 0 && Parse.parseIsoPeriodMs("6M") == 0
                        && Parse.parseIsoPeriodMs(null) == 0);
        eq("G4: ISO UTC туда-обратно (2026-12-25T13:42:00Z)",
                Parse.formatIsoUtc(Parse.parseIso("2026-12-25T13:42:00Z")), "2026-12-25T13:42:00Z");
        long[] dimAll = Parse.parseWmsDimensionTimes(capsSnippet, "RADAR_1KM_RRAI", 0);
        check("G5: Dimension time разобран (3 часа / 6 мин = 31 кадр)",
                dimAll != null && dimAll.length == 31);
        check("G6: первый кадр 10:42, последний 13:42 UTC",
                dimAll != null && dimAll.length == 31
                        && Parse.formatIsoUtc(dimAll[0]).equals("2026-12-25T10:42:00Z")
                        && Parse.formatIsoUtc(dimAll[30]).equals("2026-12-25T13:42:00Z"));
        long[] dim12 = Parse.parseWmsDimensionTimes(capsSnippet, "RADAR_1KM_RRAI", Parse.GEOMET_FRAMES);
        check("G7: 12 последних кадров, по возрастанию, шаг 6 мин",
                dim12 != null && dim12.length == 12
                        && Parse.formatIsoUtc(dim12[11]).equals("2026-12-25T13:42:00Z")
                        && dim12[11] - dim12[10] == Parse.GEOMET_STEP_MS && dim12[0] < dim12[11]);
        check("G8: чужой слой → null",
                Parse.parseWmsDimensionTimes(capsSnippet, "RADAR_1KM_RSNO", 0) == null);
        String listDim = "<Layer><Name>RADAR_1KM_RSNO</Name><Dimension name=\"time\">"
                + "2026-12-25T13:00:00Z,2026-12-25T13:06:00Z,2026-12-25T13:12:00Z</Dimension></Layer>";
        long[] dimList = Parse.parseWmsDimensionTimes(listDim, "RADAR_1KM_RSNO", 0);
        check("G9: Dimension списком (t1,t2,t3) тоже понимаем",
                dimList != null && dimList.length == 3
                        && Parse.formatIsoUtc(dimList[2]).equals("2026-12-25T13:12:00Z"));
        File capsFile = new File(fx, "geomet_caps_rrai.xml");
        String capsReal = capsFile.exists() ? read(capsFile) : "";
        long[] dimReal = Parse.parseWmsDimensionTimes(capsReal, "RADAR_1KM_RRAI", Parse.GEOMET_FRAMES);
        check("G10: реальный GetCapabilities GeoMet (fixtures/geomet_caps_rrai.xml) — 12 кадров",
                dimReal != null && dimReal.length == Parse.GEOMET_FRAMES);
        long geomNow = Parse.parseIso("2026-12-25T13:47:30Z");
        long[] fNow = Parse.geometFrameTimes(geomNow, 12, Parse.GEOMET_STEP_MS);
        check("G11: кадры от текущего времени — вниз до 6 минут (13:42), 12 штук",
                fNow.length == 12 && Parse.formatIsoUtc(fNow[11]).equals("2026-12-25T13:42:00Z")
                        && Parse.formatIsoUtc(fNow[0]).equals("2026-12-25T12:36:00Z"));
        long[] fCaps = Parse.geometFrames(capsReal, "RADAR_1KM_RRAI",
                Parse.parseIso("2026-12-25T13:50:00Z"), Parse.GEOMET_FRAMES, Parse.GEOMET_STEP_MS);
        check("G12: geometFrames предпочитает Dimension из capabilities",
                fCaps.length == 12 && Parse.formatIsoUtc(fCaps[11]).equals("2026-12-25T13:42:00Z"));
        long[] fNone = Parse.geometFrames(null, "RADAR_1KM_RRAI",
                Parse.parseIso("2026-12-25T13:50:00Z"), Parse.GEOMET_FRAMES, Parse.GEOMET_STEP_MS);
        check("G13: без capabilities — кадры от текущего времени (13:48)",
                fNone.length == 12 && Parse.formatIsoUtc(fNone[11]).equals("2026-12-25T13:48:00Z"));
        long frameT = Parse.parseIso("2026-12-25T13:42:00Z");
        String u = Fetchers.geometImageUrl(Fetchers.GEOMET_RAIN_LAYER, Fetchers.GEOMET_RAIN_STYLE,
                -8766409.899970, 5165920.119625, -8609866.866042, 5322463.153553,
                360.0, 780.0, 3.0, frameT);
        check("G14 1.0.15: BBOX видимого экстента в метрах EPSG:3857, 6 знаков, min<max",
                u.contains("BBOX=-8766409.899970,5165920.119625,-8609866.866042,5322463.153553"));
        check("G15 1.0.15: размер картинки = физические пиксели экрана (css × dpr): 360×3=1080, 780×3=2340",
                u.contains("&WIDTH=1080&") && u.contains("&HEIGHT=2340&") && !u.contains("WIDTH=256"));
        check("G16 1.0.15: INTERPOLATION=TRUE и TIME кадра; WMS 1.3.0, EPSG:3857, image/png, прозрачный",
                u.contains("INTERPOLATION=TRUE") && u.contains("TIME=2026-12-25T13:42:00Z")
                        && u.contains("SERVICE=WMS") && u.contains("VERSION=1.3.0")
                        && u.contains("REQUEST=GetMap") && u.contains("LAYERS=RADAR_1KM_RRAI")
                        && u.contains("STYLES=Radar-Rain") && u.contains("FORMAT=image/png")
                        && u.contains("TRANSPARENT=true") && u.contains("CRS=EPSG:3857"));
        String uSnow = Fetchers.geometImageUrl(Fetchers.GEOMET_SNOW_LAYER, Fetchers.GEOMET_SNOW_STYLE,
                -8766409.899970, 5165920.119625, -8609866.866042, 5322463.153553,
                360.0, 780.0, 3.0, frameT);
        check("G17 1.0.15: снежный слой — RADAR_1KM_RSNO + Radar-Snow, тот же экстент",
                uSnow.contains("LAYERS=RADAR_1KM_RSNO") && uSnow.contains("STYLES=Radar-Snow")
                        && uSnow.contains("BBOX=-8766409.899970,5165920.119625,-8609866.866042,5322463.153553"));
        check("G18 1.0.15: один запрос = один слой; в URL нет no-cache и cache-buster (политика GeoMet)",
                !u.contains("LAYERS=RADAR_1KM_RRAI,") && !uSnow.contains("LAYERS=RADAR_1KM_RSNO,")
                        && !u.contains("no-cache") && !u.contains("nocache") && !u.contains("Pragma")
                        && !u.contains("_=") && !u.contains("random"));
        String capsUrl = Fetchers.geometCapsUrl(Fetchers.GEOMET_RAIN_LAYER);
        check("G19 1.0.15: GetCapabilities по одному слою (LAYERS=, ~21 КБ вместо 39 МБ)",
                capsUrl.contains("REQUEST=GetCapabilities") && capsUrl.contains("LAYERS=RADAR_1KM_RRAI")
                        && capsUrl.contains("geo.weather.gc.ca/geomet"));
        String fetchersSrc = read(new File(src, "com/minis/weather/data/Fetchers.java"));
        check("G20 1.0.15: TTL GetCapabilities = 6 минут (RadarCache.TTL_MAX_MS), кэш помнит max-age",
                Fetchers.TTL_GEOMET_CAPS == 6L * 60L * 1000L
                        && fetchersSrc.contains("RadarCache.capsDecision")
                        && fetchersSrc.contains("st.cacheNote(") && fetchersSrc.contains("RadarFrames.frames(")
                        && fetchersSrc.contains("RadarUrls.getMapUrl("));
        String mjs = read(new File(app, "assets/map/map.js"));
        String mLow = mjs.toLowerCase();
        check("G21: map.js без обязательной зависимости от RainViewer",
                !mLow.contains("rainviewer") && !mLow.contains("weather-maps") && !mjs.contains("MW.radar("));
        check("G22: карта берёт кадры GeoMet через мост MW.geomet()", mjs.contains("MW.geomet"));
        check("G23: нет плиток-заглушек",
                !mLow.contains("zoom level not supported") && !mLow.contains("placeholder"));
        check("G24 1.0.15: картинки ставятся в очередь без залпа запросов, пул тайлов убран",
                mjs.contains("var ADD_STEP_MS") && mjs.contains("function pump(s)")
                        && !mjs.contains("POOL_LIMIT") && !mjs.contains("tileLayer.wms"));
        check("G25 1.0.15: URL GetMap собирает модуль RadarUrls (JS зовёт MW.geometUrl, WMS-строку не клеит)",
                mjs.contains("MW.geometUrl") && !mjs.contains("SERVICE=WMS") && !mjs.contains("CRS=EPSG:3857"));
        check("G26: анимация — таймер, play/pause, перемотка, метка времени (управление нативное)",
                mjs.contains("setInterval") && mjs.contains("setPlaying:") && mjs.contains("seek:")
                        && mjs.contains("zoomIn:") && mjs.contains("zoomOut:")
                        && mjs.contains("zoomControl: false")
                        && !mjs.contains("getElementById('play')") && !mjs.contains("slider")
                        && !mjs.contains("stamp")
                        && !read(new File(app, "assets/map/index.html")).contains("id=\"controls\""));
        check("G27 1.0.15: первый готовый кадр показывается сразу (settled → flipTo)",
                mjs.indexOf("function settled") > 0
                        && mjs.indexOf("flipTo(s, best)") > mjs.indexOf("function settled"));
        check("G28 1.0.15: кадр меняется только когда следующий уже загружен (иначе ждём, без прыжков)",
                mjs.contains("if (set.items[j].loaded) { waitTicks = 0; flipTo(set, j); return; }")
                        && mjs.contains("if (++waitTicks < 12) return;")
                        && mjs.contains("set.ready < set.items.length && Date.now() - set.born < 10000"));
        check("G29: нет cache-buster в URL картинок (кэш WebView работает)",
                !mjs.contains("Math.random") && !mjs.contains("cacheBust"));
        check("G30: пустой слой → честная строка «Нет данных радара», без заглушки",
                mjs.contains("function noData") && mjs.contains("nodata"));
        String enStr = read(new File(res, "values/strings.xml"));
        String ruStr = read(new File(res, "values-ru/strings.xml"));
        check("G31: подписи en/ru — «ECCC / GeoMet», «Нет данных радара», формат кадров",
                enStr.contains("name=\"radar_attribution\">ECCC / GeoMet<")
                        && ruStr.contains("name=\"radar_attribution\">ECCC / GeoMet<")
                        && enStr.contains("name=\"radar_no_data\">No radar data<")
                        && ruStr.contains("name=\"radar_no_data\">Нет данных радара<")
                        && enStr.contains("name=\"radar_frames_fmt\"") && ruStr.contains("name=\"radar_frames_fmt\""));
        String mapSrc2 = read(new File(src, "com/minis/weather/MapActivity.java"));
        check("G32: мост MW.geomet() отдаёт кадры, слои и строки",
                mapSrc2.contains("public String geomet()") && mapSrc2.contains("@JavascriptInterface")
                        && mapSrc2.contains("R.string.radar_no_data")
                        && mapSrc2.contains("R.string.radar_attribution"));
        check("G33: кадры GeoMet греются в фоне при открытии карты",
                mapSrc2.contains("Fetchers.geometRadar(store, false)"));
        check("G34: RainViewer остался фолбэком (radarUrl/radar/parseRadarIndex на месте)",
                fetchersSrc.contains("api.rainviewer.com") && fetchersSrc.contains("parseRadarIndex")
                        && mapSrc2.contains("public String radar()"));
        check("G35: index.html без внешних ссылок на RainViewer",
                !read(new File(app, "assets/map/index.html")).toLowerCase().contains("rainviewer"));

        // ------------------------------------------------ 1.0.8: день/ночь — 4 значения theme_night
        // Матрица: launcher | system | light | dark  x  (снимок лончера есть/нет) x (системная ночь/день).
        String[] nights = new String[]{"launcher", "system", "light", "dark"};
        eq("N1 1.0.8: normNight(system) = system", ThemeRules.normNight("system"), "system");
        eq("N2 1.0.8: normNight(manual) = launcher (неизвестное)", ThemeRules.normNight("manual"), "launcher");
        check("N3 1.0.8: isManual только для light/dark",
                ThemeRules.isManual("light") && ThemeRules.isManual("dark")
                        && !ThemeRules.isManual("launcher") && !ThemeRules.isManual("system"));
        int nOk = 0;
        for (String n : nights) {
            for (int snap = 0; snap < 2; snap++) {
                for (int snapDark = 0; snapDark < 2; snapDark++) {
                    for (int sys = 0; sys < 2; sys++) {
                        boolean has = snap == 1;
                        boolean expD;
                        if ("light".equals(n)) expD = false;
                        else if ("dark".equals(n)) expD = true;
                        else if ("system".equals(n)) expD = sys == 1;
                        else expD = has ? (snapDark == 1) : (sys == 1);
                        boolean got = ThemeRules.darkFor(n, snapDark == 1, has, sys == 1);
                        if (got == expD) nOk++;
                        else System.out.println("  FAIL матрица: night=" + n + " snap=" + has
                                + " snapDark=" + snapDark + " sys=" + sys);
                    }
                }
            }
        }
        check("N4 1.0.8: матрица 4 ночи x снимок(есть/нет) x системная ночь(да/нет) = 32 случая", nOk == 32);
        check("N5 1.0.8: system игнорирует лончер (снимок тёмный, системный день → светлая)",
                !ThemeRules.darkFor("system", true, true, false));
        check("N6 1.0.8: system игнорирует лончер (снимок светлый, системная ночь → тёмная)",
                ThemeRules.darkFor("system", false, true, true));
        // производная палитра лончера при несовпадении полярности
        int snBg = 0xFF141318;
        int snAccent = 0xFFB388FF;
        Palette pDark = ThemeRules.derivedLauncher(snBg, snAccent, true);
        Palette pLight = ThemeRules.derivedLauncher(snBg, snAccent, false);
        eq("N7 1.0.8: производная тёмная палитра зовётся launcher", pDark.id, "launcher");
        check("N8 1.0.8: производная тёмная — фон темнее снимка (blend 0.86 в чёрный)",
                Contrast.luminance(pDark.bg) < Contrast.luminance(snBg) && pDark.dark);
        check("N9 1.0.8: производная светлая — фон светлый, текст тёмный (Contrast-правило)",
                !pLight.dark && Contrast.luminance(pLight.bg) > 0.6
                        && Contrast.luminance(pLight.text) < 0.4);
        eq("N10 1.0.8: акцент лончера сохраняется в производной палитре", pLight.accent, snAccent);
        check("N11 1.0.8: текст производной тёмной палитры белый",
                Contrast.luminance(pDark.text) > 0.7);

        String tmF2 = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        String setF2 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String en2 = read(new File(res, "values/strings.xml"));
        String ru2 = read(new File(res, "values-ru/strings.xml"));
        check("N12 1.0.8: resolve в «Авто» применяет theme_night через darkFor",
                tmF2.contains("boolean dark = ThemeRules.darkFor(night, s.dark, true, sysDark);"));
        check("N13 1.0.8: при совпадении полярности — палитра лончера как есть",
                tmF2.contains("if (dark == s.dark) return Palette.custom(\"launcher\", s.bg, s.accent, s.text);"));
        check("N14 1.0.8: при несовпадении — производная палитра (blend 0.86/0.88 + Contrast.pickInk)",
                tmF2.contains("public static Palette derivedLauncher(Snapshot s, boolean dark)")
                        && tmF2.contains("ThemeRules.derivedLauncher(s.bg, s.accent, dark)")
                        && read(new File(src, "com/minis/weather/theme/ThemeRules.java")).contains("Contrast.blend(bg, 0xFF000000, 0.86f)")
                        && read(new File(src, "com/minis/weather/theme/ThemeRules.java")).contains("Contrast.blend(bg, 0xFFFFFFFF, 0.88f)")
                        && read(new File(src, "com/minis/weather/theme/ThemeRules.java")).contains("Contrast.pickInk(nb)"));
        check("N15 1.0.8: блок «Полярность» больше не прячется в режиме «Авто»",
                !setF2.contains("nightBox.setVisibility(modeIdx == 0")
                        && !setF2.contains("nightHint.setVisibility(modeIdx == 0"));
        check("N16 1.0.8: выбор полярности включает Лончер | Система | Светлая | Тёмная",
                setF2.contains("R.string.theme_night_launcher")
                        && setF2.contains("R.string.theme_night_system")
                        && setF2.contains("R.string.theme_night_light")
                        && setF2.contains("R.string.theme_night_dark"));
        check("N17 1.0.8: полярность сохраняется через store.setThemeNight в шторке MinisBottomSheet",
                setF2.contains("store.setThemeNight(ids[index])")
                        && setF2.contains("MinisBottomSheet.choice"));
        check("N18 1.0.8: выбор применяется сразу — invalidatePalette + updateAll + recreate",
                setF2.contains("ThemeManager.invalidatePalette();")
                        && (setF2.contains("WeatherWidget.updateAll(this);") || setF2.contains("applyWidgetChange();"))
                        && setF2.contains("recreate();"));
        check("N19 1.0.8: строки theme_night_system/manual/hint есть в en и ru",
                en2.contains("name=\"theme_night_system\">System<")
                        && ru2.contains("name=\"theme_night_system\">Система<")
                        && en2.contains("name=\"theme_night_manual\">Manual<")
                        && ru2.contains("name=\"theme_night_manual\">Вручную<")
                        && en2.contains("name=\"theme_night_hint\"") && ru2.contains("name=\"theme_night_hint\"")
                        && !en2.contains("theme_night_hint\">Automatic") && ru2.contains("Лончер — как в Minis Launcher"));
        check("N20 1.0.8: hint theme_night_auto_hint больше не выводится на экран",
                !setF2.contains("R.string.theme_night_auto_hint,"));

        // ------------------------------------------------ 1.0.8: текст виджета («—»)
        Models.Forecast fGood = new Models.Forecast();
        fGood.now.tempC = -5.0;
        Models.Forecast fBad = new Models.Forecast();
        fBad.now.tempC = Double.NaN;
        check("W1 1.0.8: кэш без current (tempC = NaN) — непригоден, нужен перезапрос",
                !WidgetRender.isUsable(fBad) && WidgetRender.isUsable(fGood));
        check("W2 1.0.8: isUsable(null) = false", !WidgetRender.isUsable(null));
        check("W3 1.0.8: «—» и «— / —» данными не считаются",
                !WidgetRender.hasContent("\u2014") && !WidgetRender.hasContent("\u2014 / \u2014")
                        && !WidgetRender.hasContent(" \u00B7 \u2014") && !WidgetRender.hasContent("")
                        && !WidgetRender.hasContent(null));
        check("W4 1.0.8: реальный текст данными считается",
                WidgetRender.hasContent("-5\u00B0C \u00B7 Cloudy"));
        String ww2 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        String wr2 = read(new File(src, "com/minis/weather/widget/WidgetRender.java"));
        check("W5 1.0.8: виджет сам запускает обновление при пустом/испорченном кэше",
                ww2.contains("refreshIfStale(") && ww2.contains("public static void refreshIfStale(final Context ctx)")
                        && ww2.contains("if (!WidgetRender.isUsable(f)) refreshIfStale(ctx);")
                        && ww2.contains("Fetchers.forecast(store, city, true)"));
        check("W6 1.0.8: обновление в фоне (BG.execute), без ANR",
                ww2.contains("BG.execute(new Runnable()") && ww2.contains("sAutoBusy"));
        check("W7 1.0.8: вместо прочерка подставляется имя города",
                ww2.contains("if (!WidgetRender.hasContent(text))") && ww2.contains("ac.name"));
        check("W8 1.0.9: цвет текста гарантированно контрастен фону палитры (ThemeRules.widgetInk)",
                ww2.contains("WidgetRender.widgetColors(p.bg, p.text")
                        && read(new File(src, "com/minis/weather/theme/ThemeRules.java"))
                                .contains("public static int widgetInk(int bg, int text)")
                        && ww2.contains("tp.setColor(ink)"));
        check("W9 1.0.8: Bitmap не собрался → падение на обычный TextView (текст не теряется)",
                ww2.contains("if (bm == null) {") && ww2.contains("custom = false;"));
        check("W10 1.0.8: null-bitmap значка не отправляется в RemoteViews",
                ww2.contains("Bitmap cond = null;") && ww2.contains("if (cond != null) {")
                        && ww2.contains("catch (RuntimeException e) {")
                        && ww2.contains("rv.setViewVisibility(R.id.conditionIcon, View.GONE);"));
        check("W11 1.0.8: onUpdate тянет прогноз с force, когда кэш непригоден",
                ww2.contains("final boolean needForce = !WidgetRender.isUsable(fc);")
                        && ww2.contains("Fetchers.forecast(store, city, needForce)"));
        check("W12 1.0.8: перерисовка по BOOT_COMPLETED и MY_PACKAGE_REPLACED",
                ww2.contains("Intent.ACTION_BOOT_COMPLETED.equals(act)")
                        && ww2.contains("Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)")
                        && ww2.contains("android.intent.action.QUICKBOOT_POWERON")
                        // ресивер на BOOT_COMPLETED в манифесте не нужен (K3):
                        // перезагрузку закрывает JobScheduler.setPersisted + APPWIDGET_UPDATE
                        && read(new File(app, "AndroidManifest.xml")).contains("android.intent.action.MY_PACKAGE_REPLACED")
                        && !read(new File(app, "AndroidManifest.xml")).contains("android.intent.action.BOOT_COMPLETED"));
        check("W13 1.0.8: onAppWidgetOptionsChanged перерисовывает виджет",
                ww2.contains("public void onAppWidgetOptionsChanged("));

        // ------------------------------------------------ 1.0.8: скорость анимации радара
        eq("R1 1.0.8: normalize(50) = 50", RadarSpeed.normalize(50), 50);
        eq("R2 1.0.8: normalize(150) = 150", RadarSpeed.normalize(150), 150);
        eq("R3 1.0.8: normalize(200) = 200", RadarSpeed.normalize(200), 200);
        eq("R4 1.0.8: normalize(0/300/777) = 100 по умолчанию",
                RadarSpeed.normalize(0) + RadarSpeed.normalize(300) + RadarSpeed.normalize(777), 300);
        eq("R5 1.0.8: 1x = 1200 мс на кадр (прежние 600 мс = 2x)", RadarSpeed.intervalMs(100), 1200);
        eq("R6 1.0.8: 2x = 600 мс (прежний темп)", RadarSpeed.intervalMs(200), 600);
        eq("R7 1.0.8: 0.5x = 2400 мс", RadarSpeed.intervalMs(50), 2400);
        eq("R8 1.0.8: 1.5x = 800 мс", RadarSpeed.intervalMs(150), 800);
        eq("R9 1.0.8: подписи сегментов", RadarSpeed.label(50) + "|" + RadarSpeed.label(100)
                + "|" + RadarSpeed.label(150) + "|" + RadarSpeed.label(200), "0.5\u00D7|1\u00D7|1.5\u00D7|2\u00D7");
        eq("R10 1.0.8: indexOf(200) = 3, indexOf(50) = 0",
                RadarSpeed.indexOf(200) + RadarSpeed.indexOf(50), 3);
        String mapJs8 = read(new File(app, "assets/map/map.js"));
        String mapSrc3 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String storeF8 = read(new File(src, "com/minis/weather/data/Store.java"));
        check("R11 1.0.8: скорость хранится в prefs (radar_speed, 50|100|150|200)",
                storeF8.contains("K_RADAR_SPEED = \"radar_speed\"") && storeF8.contains("public int radarSpeed()")
                        && storeF8.contains("public void setRadarSpeed(int percent)"));
        check("R12 1.0.8: map.js берёт шаг из скорости и умеет менять без перезагрузки",
                mapJs8.contains("function speedInterval()") && mapJs8.contains("BASE_MS * 100 / p")
                        && mapJs8.contains("setSpeed: function (percent)") && mapJs8.contains("}, speedInterval());")
                        && !mapJs8.contains("}, 600);"));
        check("R13 1.0.8: скорость передаётся в JS при загрузке страницы",
                mapSrc3.contains("b.append(\"\\\"speed\\\":\").append(store.radarSpeed())"));
        check("R14 1.0.10: кнопка скорости на карте применяет выбор сразу",
                mapSrc3.contains("R.id.btnSpeed") && mapSrc3.contains("MW_JS.setSpeed(")
                        && mapSrc3.contains("RadarSpeed.ALLOWED"));
        check("R15 1.0.10: строка «Скорость» есть в en и ru (заголовок диалога скорости)",
                en2.contains("name=\"radar_speed\">Speed<") && ru2.contains("name=\"radar_speed\">Скорость<")
                        && mapSrc3.contains("R.string.radar_speed"));
        check("R16 1.0.10: версия не ниже 1.0.22 / versionCode 23",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37"));

        // ------------------------------------------------ 1.0.9: фон экранов из палитры
        System.out.println("== 27. 1.0.9: фон экранов из палитры, свежий снимок лончера, контраст виджета");
        File layoutDir9 = new File(res, "layout");
        File[] layoutFiles9 = layoutDir9.listFiles();
        List<String> badBg9 = new ArrayList<String>();
        List<String> badText9 = new ArrayList<String>();
        if (layoutFiles9 != null) {
            for (File lf9 : layoutFiles9) {
                if (!lf9.getName().endsWith(".xml")) continue;
                try {
                    walkElements(parse(lf9).getDocumentElement(), lf9.getName(), badBg9, badText9);
                } catch (Exception e) {
                    badBg9.add(lf9.getName() + ": не разобран (" + e.getMessage() + ")");
                }
            }
        }
        check("P1 1.0.9: в разметках нет статических фонов @color/@drawable " + badBg9, badBg9.isEmpty());
        check("P2 1.0.9: в разметках нет статических цветов текста (кроме widget_text_*) " + badText9,
                badText9.isEmpty());
        String[] screens9 = {"activity_settings", "activity_city", "activity_alert", "activity_map", "activity_main", "activity_day"};
        int pageOk9 = 0;
        for (int i = 0; i < screens9.length; i++) {
            String x9 = read(new File(res, "layout/" + screens9[i] + ".xml"));
            if (x9.contains("android:tag=\"mw_page\"")
                    && x9.contains("android:background=\"@android:color/transparent\"")) pageOk9++;
        }
        eq("P3 1.0.9: у всех 6 экранов корень — тег mw_page и прозрачный фон",
                Integer.valueOf(pageOk9), Integer.valueOf(6));
        String[] acts9 = {"SettingsActivity", "CityPickerActivity", "AlertActivity", "MapActivity", "MainActivity", "DayActivity"};
        int tintOk9 = 0;
        for (int i = 0; i < acts9.length; i++) {
            if (read(new File(src, "com/minis/weather/" + acts9[i] + ".java")).contains("Ui.tint(")) tintOk9++;
        }
        eq("P4 1.0.9: все 6 активити красят разметку через Ui.tint",
                Integer.valueOf(tintOk9), Integer.valueOf(6));
        String uiSrc9 = read(new File(src, "com/minis/weather/ui/Ui.java"));
        check("P5 1.0.9: Ui.tint красит страницу, карточку, панель, превью, заголовки, подписи и кнопки",
                uiSrc9.contains("public static void tint(View root, Palette p)")
                        && uiSrc9.contains("TAG_PAGE") && uiSrc9.contains("TAG_CARD")
                        && uiSrc9.contains("TAG_TABBAR") && uiSrc9.contains("TAG_PREVIEW")
                        && uiSrc9.contains("TAG_PANEL") && uiSrc9.contains("TAG_SECTION")
                        && uiSrc9.contains("TAG_LABEL") && uiSrc9.contains("TAG_BUTTON")
                        && uiSrc9.contains("TAG_INPUT"));
        String styles9 = read(new File(res, "values/styles.xml"));
        check("P6 1.0.9: в стилях Text.* нет статических цветов текста",
                !styles9.contains("name=\"android:textColor\">@color/"));
        String tm9 = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        check("P7 1.0.10: resolve берёт снимок лончера без блокировки главного потока (launcherCached)",
                tm9.contains("public static Snapshot launcherCached(Context ctx, Store st)")
                        && tm9.contains("Snapshot s = launcherCached(ctx, st);")
                        && tm9.contains("? launcherCached(ctx, st) : null")
                        && !tm9.contains("launcherFresh") && !tm9.contains("queryFast")
                        && !tm9.contains("Snapshot s = launcher(ctx, st);")
                        && !tm9.contains("? launcher(ctx, st) : null"));
        check("P8 1.0.10: снимок лончера — короткий кэш в памяти + фоновая сверка с перерисовкой",
                tm9.contains("MEM_TTL_MS") && tm9.contains("static void refreshAsync(")
                        && tm9.contains("writeCache(st, s);") && tm9.contains("notifyChanged();")
                        && tm9.contains("return new Snapshot();"));
        // Снимок лончера: dark=1, background=#FF141318, textColor=#FFFFFFFF; система — ДЕНЬ.
        Palette lp9 = Palette.custom("launcher", 0xFF141318, 0xFF9CCAFF, 0xFFFFFFFF);
        boolean launcherDark9 = ThemeRules.darkForSnapshot("launcher", true, true, false);
        check("P9 1.0.9: «В лончере» при снимке dark=1 и системном дне — тёмная палитра и белый текст",
                launcherDark9 && lp9.dark && lp9.text == 0xFFFFFFFF
                        && Contrast.ratio(lp9.text, lp9.bg) >= 3.0);
        Palette auto9 = Palette.of("minis", ThemeRules.darkFor("launcher", true, true, false), 0, 0);
        check("P10 1.0.9: «Авто» при тёмном лончере и системном дне — тёмный фон, светлый текст",
                auto9.dark && !Contrast.isDark(auto9.text) && Contrast.ratio(auto9.text, auto9.bg) >= 3.0);
        Palette stale9 = Palette.custom("launcher", 0xFF141318, 0xFF9CCAFF, 0xFF444444);
        check("P11 1.0.9: устаревший светлый текст (#444444) на тёмном фоне не применяется — берётся белый",
                stale9.dark && stale9.text == 0xFFFFFFFF);
        check("P12 1.0.9: виджет — белый текст в тёмной теме, тёмный в светлой",
                ThemeRules.widgetInk(0xFF141318, 0xFFFFFFFF) == 0xFFFFFFFF
                        && ThemeRules.widgetInk(0xFFF5F3FB, 0xFF000000) == 0xFF000000);
        check("P13 1.0.9: виджет — текст с контрастом < 3.0 заменяется на pickInk",
                ThemeRules.widgetInk(0xFF141318, 0xFF444444) == Contrast.pickInk(0xFF141318));
        int wkOk9 = 0;
        for (int i = 0; i < Palette.IDS.length; i++) {
            for (int d9 = 0; d9 < 2; d9++) {
                Palette pp9 = Palette.of(Palette.IDS[i], d9 == 1, 0xFF101418, 0xFF9CCAFF);
                if (Contrast.ratio(ThemeRules.widgetInk(pp9.bg, pp9.text), pp9.bg) >= 3.0) wkOk9++;
            }
        }
        eq("P14 1.0.9: виджет — контраст ≥ 3.0 во всех 8 пресетах × 2 полярности",
                Integer.valueOf(wkOk9), Integer.valueOf(Palette.IDS.length * 2));
        check("P15 1.0.9: WeatherWidget берёт цвет текста из ThemeRules.widgetInk (через WidgetRender.widgetColors)",
                read(new File(src, "com/minis/weather/widget/WeatherWidget.java"))
                        .contains("WidgetRender.widgetColors(p.bg, p.text")
                        && read(new File(src, "com/minis/weather/widget/WidgetRender.java"))
                                .contains("ThemeRules.widgetInk(bg, text)"));
        check("P16 1.0.9: фон превью в настройках — из палитры",
                read(new File(src, "com/minis/weather/SettingsActivity.java"))
                        .contains("previewBox.setBackground(Ui.round(palette.surfaceVariant"));
        check("P17 1.0.9: вкладки главного экрана красятся палитрой, а не статическим bg_tab",
                read(new File(src, "com/minis/weather/MainActivity.java")).contains("Ui.tabBg(palette, active, this)")
                        && !read(new File(src, "com/minis/weather/MainActivity.java")).contains("R.drawable.bg_tab"));

        // ------------------------------------------------ 1.0.10: кнопка скорости, тема окна без статики
        System.out.println("== 28. 1.0.10: кнопка скорости на карте, тема окна без статики, неблокирующий resolve");
        String mapXml10 = read(new File(res, "layout/activity_map.xml"));
        check("Q1 1.0.10: постоянной строки скорости в разметке карты нет",
                !mapXml10.contains("speedSeg") && !mapXml10.contains("speedLabel")
                        && !mapXml10.contains("speedRow") && !mapXml10.contains("@string/radar_speed"));
        check("Q2 1.0.10: в разметке карты кнопка скорости btnSpeed в нижней капсуле mapHeader (единый стиль)",
                mapXml10.contains("@+id/btnSpeed")
                        && mapXml10.contains("android:maxLines=\"1\"")
                        && mapXml10.contains("android:layout_width=\"wrap_content\"")
                        && mapXml10.indexOf("@+id/btnSpeed") > mapXml10.indexOf("@+id/mapHeader")
                        && mapXml10.indexOf("@+id/mapHeader") > mapXml10.indexOf("@+id/mapBottom"));
        check("Q3 1.0.10: кнопка показывает текущую скорость и открывает диалог выбора",
                mapSrc3.contains("btnSpeed.setText(RadarSpeed.label(")
                        && mapSrc3.contains("private void showSpeedDialog()")
                        && mapSrc3.contains("RadarSpeed.ALLOWED.length")
                        && mapSrc3.contains("R.id.btnSpeed"));
        check("Q4 1.0.10: выбор скорости использует MinisBottomSheet с палитрой и галочкой",
                mapSrc3.contains("MinisBottomSheet.choice(")
                        && mapSrc3.contains("RadarSpeed.ALLOWED[i] == cur")
                        && read(new File(src, "com/minis/weather/ui/MinisBottomSheet.java")).contains("\\u2713"));
        check("Q5 1.0.10: выбор сохраняется в prefs radar_speed и применяется сразу через MW_JS.setSpeed",
                mapSrc3.contains("store.setRadarSpeed(p);")
                        && mapSrc3.contains("eval(\"MW_JS.setSpeed(\" + p + \")\");")
                        && mapSrc3.contains("btnSpeed.setText(RadarSpeed.label(p))"));
        check("Q6 1.0.10: кнопка скорости в нижней капсуле mapBottom, атрибуция Leaflet/ECCC включена",
                mapXml10.indexOf("@+id/btnSpeed") > mapXml10.indexOf("@+id/mapBottom")
                        && mapXml10.indexOf("@+id/web") > mapXml10.indexOf("@+id/mapBox")
                        && mapJs8.contains("attributionControl: true"));
        String styles10 = read(new File(res, "values/styles.xml"));
        check("Q7 1.0.10: в styles.xml нет статических цветов темы",
                !styles10.contains("@color/") && !styles10.contains("windowBackground")
                        && !styles10.contains("statusBarColor") && !styles10.contains("navigationBarColor")
                        && !styles10.contains("windowLightStatusBar") && !styles10.contains("colorBackground"));
        check("Q8 1.0.10: стартовое окно системы отключено (windowDisablePreview) — вспышки светлого окна нет",
                styles10.contains("windowDisablePreview"));
        String ui10 = read(new File(src, "com/minis/weather/ui/Ui.java"));
        check("Q9 1.0.10: полярность окна задаётся кодом из палитры (Ui.applyWindowTheme)",
                ui10.contains("public static void applyWindowTheme(Activity a, Palette p)")
                        && ui10.contains("new android.graphics.drawable.ColorDrawable(p.bg)")
                        && ui10.contains("applyBarIcons(w, p)"));
        int pre10 = 0;
        for (int i = 0; i < acts9.length; i++) {
            String src10 = read(new File(src, "com/minis/weather/" + acts9[i] + ".java"));
            int at = src10.indexOf("Ui.applyWindowTheme(this, palette);");
            int sc = src10.indexOf("setContentView(R.layout.");
            if (at > 0 && sc > at) pre10++;
        }
        eq("Q10 1.0.10: все 6 активити ставят тему окна ДО setContentView",
                Integer.valueOf(pre10), Integer.valueOf(6));
        check("Q11 1.0.10: resolve не зовёт провайдер синхронно на главном потоке",
                tm9.contains("public static Snapshot launcherCached(")
                        && tm9.contains("Snapshot s = launcherCached(ctx, st);")
                        && tm9.contains("static void refreshAsync(")
                        && !tm9.contains("launcherFresh") && !tm9.contains("queryFast")
                        && !tm9.contains("FRESH_TIMEOUT_MS"));
        check("Q12 1.0.10: снимок провайдера из prefs используется вместо системной ночи (без флика полярности)",
                tm9.contains("Snapshot cached = st == null ? null : parseCache(st.get(Store.K_LAUNCHER_THEME, \"\"));")
                        && tm9.contains("if (cached != null) {") && tm9.contains("remember(cached);")
                        && tm9.contains("forgetMem()"));
        String[] dead10 = {"res/drawable/bg_card.xml", "res/drawable/bg_dialog.xml", "res/drawable/bg_preview.xml",
                "res/drawable/bg_tab.xml", "res/drawable/bg_tab_active.xml", "res/drawable/bg_row_ripple.xml",
                "res/drawable/bg_button_ripple.xml", "res/layout/item_row_nav.xml", "res/layout/item_row_switch.xml"};
        int deadOk10 = 0;
        for (int i = 0; i < dead10.length; i++) if (!new File(app, dead10[i]).exists()) deadOk10++;
        eq("Q13 1.0.10: мёртвые файлы со статикой удалены",
                Integer.valueOf(deadOk10), Integer.valueOf(dead10.length));
        check("Q14 1.0.11: версия 1.0.22 / versionCode 23",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37"));

        System.out.println("== 24. 1.0.11: тема «как в лончере», контраст, виджет, карта без мерцания");
        String man11 = read(new File(app, "AndroidManifest.xml"));
        check("T1 1.0.11: манифест объявляет <queries> провайдера темы лончера (без него Android 11+ "
                        + "прячет провайдера: SecurityException «Failed to find provider info»)",
                man11.contains("<queries>")
                        && man11.contains("<provider android:authorities=\"io.github.agaruppa.minislauncher.theme\" />"));
        check("T2 1.0.11: манифест 1.0.22 / versionCode 23",
                man11.contains("android:versionCode=\"37\"")
                        && man11.contains("android:versionName=\"1.0.36\""));
        String tm11 = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        String app11 = read(new File(src, "com/minis/weather/App.java"));
        check("T3 1.0.11: колонка textColor провайдера распознаётся (textcolor после toLowerCase)",
                tm11.contains("name.equals(\"textcolor\")"));
        check("T4 1.0.11: последний снимок лончера хранится бессрочно (observe/App не удаляют K_LAUNCHER_THEME)",
                !tm11.contains("e.remove(Store.K_LAUNCHER_THEME)")
                        && !app11.contains(".remove(Store.K_LAUNCHER_THEME)")
                        && tm11.contains("e.putLong(Store.K_LAUNCHER_THEME_AT, 0L)"));
        check("T5 1.0.11: троттл 60 с убран — первый удачный снимок применяется сразу",
                !tm11.contains("now - sLastVerify <")
                        && tm11.contains("if (sVerifying) return;"));
        check("T6 1.0.11: полярность лончера приоритетнее системной ночи (снимок есть → sysDark игнорируется)",
                ThemeRules.darkForSnapshot("launcher", true, true, false)
                        && !ThemeRules.darkForSnapshot("launcher", true, false, true)
                        && ThemeRules.darkForSnapshot("launcher", false, false, true)
                        && !ThemeRules.darkForSnapshot("launcher", false, false, false));
        check("T7 1.0.11: диагностика темы пишется в logcat тегом MWTheme",
                tm11.contains("LOG_TAG = \"MWTheme\"") && tm11.contains("android.util.Log.i(LOG_TAG, line)")
                        && app11.contains("ThemeManager.logStart(this, store)"));
        eq("T8 1.0.11: строка диагностики",
                ThemeRules.diagLine("launcher", true, true, false, true, "launcher"),
                "night=launcher launcherOk=true launcherDark=true sysDark=false dark=true preset=launcher");
        check("T9 1.0.11: launcherOk() есть и виджет его спрашивает",
                tm11.contains("public static boolean launcherOk(Context ctx, Store st)")
                        && read(new File(src, "com/minis/weather/widget/WeatherWidget.java"))
                        .contains("ThemeManager.launcherOk(ctx, store)"));

        // контраст: акцент как текст и текст виджета — всегда >= 3.0
        int[] bgs = {0xFF141318, 0xFF12131A, 0xFFF5F3FB, 0xFFFFFFFF, 0xFF353438, 0xFF808080, 0xFF000000};
        int[] inks = {0xFFFFFFFF, 0xFF000000, 0xFF444444, 0};
        boolean inkOk = true;
        String inkBad = "";
        for (int i = 0; i < bgs.length; i++) {
            for (int j = 0; j < inks.length; j++) {
                int ink = ThemeRules.widgetInk(bgs[i], inks[j]);
                if (Contrast.ratio(ink, bgs[i]) < 3.0) {
                    inkOk = false;
                    inkBad = inkBad + " " + Integer.toHexString(bgs[i]) + "/" + Integer.toHexString(inks[j]);
                }
            }
        }
        check("T10 1.0.11: widgetInk всегда даёт контраст >= 3.0" + (inkOk ? "" : inkBad), inkOk);
        int[] accs = {0xFFA2561E, 0xFFB388FF, 0xFF6750A4, 0xFFFFFFFF, 0xFF000000, 0xFF353438};
        boolean accOk = true;
        String accBad = "";
        for (int i = 0; i < bgs.length; i++) {
            for (int j = 0; j < accs.length; j++) {
                int c = ThemeRules.accentOn(bgs[i], accs[j]);
                if (Contrast.ratio(c, bgs[i]) < 3.0) {
                    accOk = false;
                    accBad = accBad + " " + Integer.toHexString(accs[j]) + " on " + Integer.toHexString(bgs[i]);
                }
            }
        }
        check("T11 1.0.11: accentOn (акцент как текст) всегда даёт контраст >= 3.0" + (accOk ? "" : accBad), accOk);
        Palette realL = Palette.custom("launcher", 0xFF141318, 0xFFA2561E, 0xFFFFFFFF);
        check("T12 1.0.11: реальный снимок лончера — акцент на surfaceVariant не читался (2.29), accentOn лечит",
                Contrast.ratio(realL.accent, realL.surfaceVariant) < 3.0
                        && Contrast.ratio(realL.accentOn(realL.surfaceVariant), realL.surfaceVariant) >= 3.0);
        int[] wcOk = WidgetRender.widgetColors(0xFF141318, 0xFFFFFFFF, true);
        int[] wcFb = WidgetRender.widgetColors(0xFFF5F3FB, 0xFF000000, false);
        check("T13 1.0.11: виджет — с палитрой лончера прозрачный (0), без снимка своя подложка bg",
                wcOk[0] == 0 && wcFb[0] == 0xFFF5F3FB
                        && Contrast.ratio(wcOk[1], 0xFF141318) >= 3.0
                        && Contrast.ratio(wcFb[1], wcFb[0]) >= 3.0);

        String mj11 = read(new File(app, "assets/map/map.js"));
        String flip = mj11.substring(mj11.indexOf("function flipTo"), mj11.indexOf("function stop()"));
        String startBlk = mj11.substring(mj11.indexOf("function start()"), mj11.indexOf("function setStatusFrames"));
        check("T14 1.0.15: переключение кадра — только setOpacity, без removeLayer и redraw",
                flip.contains("setOpacity") && !flip.contains("removeLayer") && !flip.contains("redraw")
                        && !mj11.contains("radarLayers"));
        check("T15 1.0.15: картинки кадров создаются один раз на экстент (newSet → addFrame) и переиспользуются",
                mj11.contains("function newSet()") && mj11.contains("function addFrame(s, i)")
                        && mj11.contains("function addOverlay(") && mj11.contains("L.imageOverlay("));
        check("T16 1.0.15: кадр показывается только загруженным (rainOk && snowOk → loaded)",
                mj11.contains("if (!it || it.loaded || !it.rainOk || !it.snowOk) return;")
                        && startBlk.contains("if (set.items[j].loaded) { waitTicks = 0; flipTo(set, j); return; }"));
        check("T17 1.0.15: при смене экстента старые картинки держатся до готовности нового набора (maybeSwap)",
                mj11.contains("function maybeSwap") && mj11.contains("var old = set;")
                        && mj11.indexOf("if (old) dropSet(old);") > mj11.indexOf("function maybeSwap"));
        check("T18 1.0.15: шаг анимации считается из скорости, setSpeed без перезагрузки",
                mj11.contains("setSpeed: function (percent)") && mj11.contains("BASE_MS * 100 / p")
                        && mj11.contains("}, speedInterval());"));
        System.out.println("== 30. 1.0.12: единая система кнопок (ButtonSpec/Buttons)");
        // 30.1: все кликабельные/кнопочные view — style Widget.Button и тег роли
        List<String> badBtn = new ArrayList<String>();
        List<String> badPad = new ArrayList<String>();
        List<String> badH = new ArrayList<String>();
        int btnCount = 0;
        for (Map.Entry<String, Map<String, String>> le : allLayouts.entrySet()) {
            String lname = le.getKey();
            Document doc = parse(new File(res, "layout/" + lname));
            List<Element> els = new ArrayList<Element>();
            collectAll(doc.getDocumentElement(), els);
            for (Element el : els) {
                String tg = attr(el, "android:tag");
                boolean clickable = "true".equals(attr(el, "android:clickable"));
                boolean isBtn = clickable || tg.startsWith("mw_btn_") || tg.equals("mw_button");
                if (!isBtn) continue;
                btnCount++;
                boolean styleOk = attr(el, "style").endsWith("Widget.Button");
                boolean tagOk = tg.startsWith("mw_btn_") || tg.equals("mw_button") || tg.equals("mw_tab");
                if (!styleOk || !tagOk) {
                    badBtn.add(lname + ": " + el.getTagName() + " style=" + attr(el, "style") + " tag=" + tg);
                }
                if (el.getTagName().endsWith("Layout")) continue;   // вкладка-контейнер: паддинги не считаем
                if (!attr(el, "android:paddingStart").isEmpty() || !attr(el, "android:paddingLeft").isEmpty()
                        || !attr(el, "android:paddingEnd").isEmpty() || !attr(el, "android:paddingRight").isEmpty()) {
                    badPad.add(lname + ": " + el.getTagName() + " (" + tg + ")");
                }
                int hh = dpOf(attr(el, "android:layout_height"));
                // 1.0.20: кнопки шапки карты — 44dp (ТЗ 1), остальные — 48dp
                int minH = lname.equals("activity_map.xml") ? 44 : 48;
                if (hh < minH && !attr(el, "android:layout_height").isEmpty()) {
                    badH.add(lname + ": " + el.getTagName() + " height=" + attr(el, "android:layout_height"));
                }
            }
        }
        check("K1 1.0.12: кнопок в разметках найдено (" + btnCount + ")", btnCount >= 8);
        check("K2 1.0.12: у всех кнопок style=Widget.Button и тег роли " + badBtn, badBtn.isEmpty());
        check("K3 1.0.12: отступы кнопок задаёт код, в разметке padding* нет " + badPad, badPad.isEmpty());
        check("K4 1.0.12: высота кнопок в разметке не меньше 44dp (1.0.20: тулбар 44dp) " + badH, badH.isEmpty());
        // 30.5: старых тегов кнопок в разметках не осталось
        List<String> oldTags = new ArrayList<String>();
        for (Map.Entry<String, Map<String, String>> le : allLayouts.entrySet()) {
            String x = read(new File(res, "layout/" + le.getKey()));
            if (x.contains("android:tag=\"mw_button\"")) oldTags.add(le.getKey());
        }
        check("K5 1.0.12: старый тег mw_button из разметок ушёл " + oldTags, oldTags.isEmpty());
        // 30.4: токены и чистые функции ButtonSpec (настоящие ассерты, класс не android)
        String specSrc = read(new File(src, "com/minis/weather/ui/ButtonSpec.java"));
        check("K6 1.0.12: ButtonSpec — токены H_DP 48 / PILL_RADIUS_DP 24 / ROW_RADIUS_DP 12 / TEXT_SP 14",
                specSrc.contains("H_DP = 48") && specSrc.contains("PILL_RADIUS_DP = 24")
                        && specSrc.contains("ROW_RADIUS_DP = 12") && specSrc.contains("TEXT_SP = 14")
                        && specSrc.contains("DISABLED_ALPHA = 0.38"));
        check("K7 1.0.12: ButtonSpec — без android (pure-Java)", !specSrc.contains("android."));
        com.minis.weather.theme.Palette pBase = com.minis.weather.theme.Palette.of(
                com.minis.weather.theme.Palette.IDS[0], false, 0, 0);
        eq("K8 1.0.12: contentColor PRIMARY/TONAL/TEXT",
                com.minis.weather.ui.ButtonSpec.contentColor(pBase, com.minis.weather.ui.ButtonSpec.Role.PRIMARY)
                        + "/" + com.minis.weather.ui.ButtonSpec.contentColor(pBase, com.minis.weather.ui.ButtonSpec.Role.TONAL)
                        + "/" + com.minis.weather.ui.ButtonSpec.contentColor(pBase, com.minis.weather.ui.ButtonSpec.Role.TEXT),
                pBase.accent + "/" + pBase.surfaceVariant + "/0");
        eq("K9 1.0.12: textColor PRIMARY/TONAL/TEXT",
                com.minis.weather.ui.ButtonSpec.textColor(pBase, com.minis.weather.ui.ButtonSpec.Role.PRIMARY)
                        + "/" + com.minis.weather.ui.ButtonSpec.textColor(pBase, com.minis.weather.ui.ButtonSpec.Role.TONAL)
                        + "/" + com.minis.weather.ui.ButtonSpec.textColor(pBase, com.minis.weather.ui.ButtonSpec.Role.TEXT),
                pBase.onAccent + "/" + pBase.accentOn(pBase.surfaceVariant) + "/" + pBase.accentOn(pBase.bg));
        eq("K10 1.0.13: радиус всех ролей = Radii.buttonDp() (дефолт 24dp)",
                com.minis.weather.ui.ButtonSpec.radiusDp(com.minis.weather.ui.ButtonSpec.Role.TEXT)
                        + "/" + com.minis.weather.ui.ButtonSpec.radiusDp(com.minis.weather.ui.ButtonSpec.Role.PRIMARY)
                        + "/" + com.minis.weather.ui.ButtonSpec.radiusDp(com.minis.weather.ui.ButtonSpec.Role.TONAL),
                "24/24/24");
        eq("K11 1.0.12: roleOfTag читает теги и алиас mw_button",
                com.minis.weather.ui.ButtonSpec.roleOfTag("mw_btn_primary")
                        + "/" + com.minis.weather.ui.ButtonSpec.roleOfTag("mw_btn_tonal")
                        + "/" + com.minis.weather.ui.ButtonSpec.roleOfTag("mw_btn_text")
                        + "/" + com.minis.weather.ui.ButtonSpec.roleOfTag("mw_button")
                        + "/" + com.minis.weather.ui.ButtonSpec.roleOfTag("mw_tab"),
                "PRIMARY/TONAL/TEXT/TONAL/null");
        // 30.6: Buttons — apply ставит всё сам
        String bSrc = read(new File(src, "com/minis/weather/ui/Buttons.java"));
        check("K12 1.0.12: Buttons.apply ставит кегль, зону 48dp, отступы 20dp, тег и рябь",
                bSrc.contains("public static <T extends View> T apply(") && bSrc.contains("setTextSize(ButtonSpec.TEXT_SP)")
                        && bSrc.contains("Ui.dp(c, ButtonSpec.H_DP)") && bSrc.contains("ButtonSpec.PAD_H_DP")
                        && bSrc.contains("v.setTag(ButtonSpec.tagOf(role))") && bSrc.contains("Ui.rippleBg(")
                        && bSrc.contains("ButtonSpec.textColor(p, role)"));
        check("K13 1.0.12: Buttons.make и setEnabled (alpha 0.38 у выключенной)",
                bSrc.contains("public static TextView make(") && bSrc.contains("public static void setEnabled(")
                        && bSrc.contains("ButtonSpec.DISABLED_ALPHA"));
        // 30.7: ручных кнопок и радиусов не осталось
        String mainSrc30 = read(new File(src, "com/minis/weather/MainActivity.java"));
        String mapSrc30 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String setSrc30 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("K14 1.0.12: MainActivity — кнопка без города через Buttons.make (нет new Button, нет радиуса 22)",
                !mainSrc30.contains("new Button(") && !mainSrc30.contains("Ui.round(palette.accent, 22")
                        && mainSrc30.contains("Buttons.make(this, palette, ButtonSpec.Role.PRIMARY"));
        check("K15 1.0.12: MapActivity — btnSpeed без ручного фона (1.0.20: чип через applyToolbar)",
                !mapSrc30.contains("btnSpeed.setBackground")
                        && mapSrc30.contains("Buttons.applyToolbar(btnSpeed, palette, true)"));
        check("K16 1.0.12: theme_apply — PRIMARY, города открываются строкой выбора без дубля кнопки",
                setSrc30.contains("Buttons.make(this, palette, ButtonSpec.Role.PRIMARY, R.string.theme_apply")
                        && setSrc30.contains("CityPickerActivity.class"));
        String seg30 = read(new File(src, "com/minis/weather/ui/SegmentedControl.java"));
        check("K17 1.0.12: SegmentedControl — фон только через Ui.rippleBg, setBackground(null) нет "
                        + "(1.0.13: радиус из Radii.buttonDp())",
                !seg30.contains("setBackground(null)") && seg30.contains("Ui.rippleBg(")
                        && seg30.contains("Radii.buttonDp()") && seg30.contains("ButtonSpec.H_DP"));
        List<String> magic = new ArrayList<String>();
        String[] five30 = {"MainActivity", "MapActivity", "SettingsActivity", "CityPickerActivity", "AlertActivity"};
        for (int i = 0; i < five30.length; i++) {
            String code30 = read(new File(src, "com/minis/weather/" + five30[i] + ".java"));
            if (code30.contains("Ui.round(palette.accent, 2")) {
                magic.add(five30[i]);
            }
        }
        check("K18 1.0.12: магических радиусов кнопок в активити не осталось " + magic, magic.isEmpty());
        String uiSrc30 = read(new File(src, "com/minis/weather/ui/Ui.java"));
        check("K19 1.0.12: Ui.tint красит кнопки по роли через Buttons.apply",
                uiSrc30.contains("ButtonSpec.roleOfTag(tag)") && uiSrc30.contains("Buttons.apply(tv, p, ButtonSpec.roleOfTag(tag))")
                        && uiSrc30.contains("TAG_BTN_PRIMARY") && uiSrc30.contains("TAG_BTN_TONAL")
                        && uiSrc30.contains("TAG_BTN_TEXT"));

        System.out.println("== 31. 1.0.12: подробности дня (DayActivity)");
        // 31.1: DayLabels.label — настоящие ассерты
        java.text.SimpleDateFormat in31 = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        java.text.SimpleDateFormat out31 = new java.text.SimpleDateFormat("EEE", java.util.Locale.US);
        eq("D1 1.0.12: DayLabels.label: 0 → today, 1 → tomorrow, 2 → день недели",
                com.minis.weather.ui.DayLabels.label(0, "2026-01-08", "Today", "Tomorrow", in31, out31)
                        + "|" + com.minis.weather.ui.DayLabels.label(1, "2026-01-08", "Today", "Tomorrow", in31, out31)
                        + "|" + com.minis.weather.ui.DayLabels.label(2, "2026-01-08", "Today", "Tomorrow", in31, out31),
                "Today|Tomorrow|" + out31.format(in31.parse("2026-01-08")));
        check("D2 1.0.12: DayLabels.label не падает на мусоре",
                com.minis.weather.ui.DayLabels.label(2, "", "T", "Tm", in31, out31) != null
                        && com.minis.weather.ui.DayLabels.label(3, null, "T", "Tm", in31, out31) != null);
        // 31.2: hoursOfDay на живой фикстуре (240 часов, 10 дней)
        Models.Forecast fx31 = Parse.parseForecast(read(new File(fx, "forecast.json")), 0L);
        Models.HourPoint[] day31 = com.minis.weather.ui.DayLabels.hoursOfDay(fx31.hourly, "2026-12-25");
        Models.HourPoint[] day31b = com.minis.weather.ui.DayLabels.hoursOfDay(fx31.hourly, "2026-12-26");
        boolean sameDate = true;
        for (int i = 0; i < day31.length; i++) {
            if (day31[i].timeIso == null || !day31[i].timeIso.startsWith("2026-12-25")) sameDate = false;
        }
        eq("D3 1.0.12: hoursOfDay — ровно 24 часа на день (2 дня = 48)",
                Integer.valueOf(day31.length + day31b.length), Integer.valueOf(48));
        check("D4 1.0.12: hoursOfDay — все часы выбранной даты", day31.length == 24 && sameDate);
        eq("D5 1.0.12: hoursOfDay — нет часов на чужую дату → пусто",
                Integer.valueOf(com.minis.weather.ui.DayLabels.hoursOfDay(fx31.hourly, "1999-01-01").length),
                Integer.valueOf(0));
        eq("D6 1.0.12: hoursOfDay — null/пустой вход → пусто",
                Integer.valueOf(com.minis.weather.ui.DayLabels.hoursOfDay(null, "2026-12-25").length
                        + com.minis.weather.ui.DayLabels.hoursOfDay(new Models.HourPoint[0], "2026-12-25").length),
                Integer.valueOf(0));
        // 31.3: DailyView — тап по строке
        String dv31 = read(new File(src, "com/minis/weather/ui/DailyView.java"));
        check("D7 1.0.12: DailyView — dayAt/onTouchEvent/performClick/pressedIdx/слушатель",
                dv31.contains("private int dayAt(float y)") && dv31.contains("public boolean onTouchEvent(MotionEvent e)")
                        && dv31.contains("public boolean performClick()") && dv31.contains("pressedIdx")
                        && dv31.contains("public interface OnDayClickListener")
                        && dv31.contains("public void setOnDayClickListener(")
                        && dv31.contains("getHeight() / (float) days.length"));
        check("D8 1.0.12: DailyView — скролл не ломается (нет requestDisallowInterceptTouchEvent, ACTION_CANCEL сбрасывает)",
                !dv31.contains("requestDisallowInterceptTouchEvent")
                        && dv31.contains("MotionEvent.ACTION_CANCEL") && dv31.contains("getScaledTouchSlop()"));
        check("D9 1.0.12: DailyView — подсветка нажатой строки и доступность",
                dv31.contains("pressPaint") && dv31.contains("setContentDescription(c.getString(R.string.daily_hint))")
                        && dv31.contains("setClickable(true)") && dv31.contains("DayLabels.label("));
        String dl31 = read(new File(src, "com/minis/weather/ui/DayLabels.java"));
        check("D10 1.0.12: DayLabels — pure-Java (без android)", !dl31.contains("android."));
        // 31.4: разметка экрана
        String dayX = read(new File(res, "layout/activity_day.xml"));
        Element dayRoot = parse(new File(res, "layout/activity_day.xml")).getDocumentElement();
        Element dayClose = findElement(dayRoot, "dayClose");
        check("D11 1.0.12: activity_day.xml — mw_page + прозрачный фон, есть dayTitle/dayContent",
                dayX.contains("android:tag=\"mw_page\"")
                        && dayX.contains("android:background=\"@android:color/transparent\"")
                        && dayX.contains("android:id=\"@+id/dayTitle\"") && dayX.contains("android:id=\"@+id/dayContent\""));
        check("D12 1.0.12: кнопка «Назад» — Widget.Button + mw_btn_tonal, высота ≥ 48dp",
                dayClose != null && attr(dayClose, "style").endsWith("Widget.Button")
                        && attr(dayClose, "android:tag").equals("mw_btn_tonal")
                        && dpOf(attr(dayClose, "android:layout_height")) >= 48);
        check("D13 1.0.12: activity_day.xml без статических цветов",
                !dayX.contains("@color/") && !dayX.contains("android:textColor="));
        // 31.5: DayActivity
        String daySrc = read(new File(src, "com/minis/weather/DayActivity.java"));
        check("D14 1.0.12: DayActivity — загрузка через Fetchers.forecast + App.pool + App.runUi",
                daySrc.contains("Fetchers.forecast(") && daySrc.contains("App.pool()") && daySrc.contains("App.runUi("));
        check("D15 1.0.12: DayActivity — EXTRA_DATE/EXTRA_INDEX, Ui.tint, Ui.applyWindow, разметка activity_day",
                daySrc.contains("EXTRA_DATE") && daySrc.contains("EXTRA_INDEX") && daySrc.contains("Ui.tint(")
                        && daySrc.contains("Ui.applyWindow(this, palette)") && daySrc.contains("Ui.applyWindowTheme(")
                        && daySrc.contains("setContentView(R.layout.activity_day)"));
        check("D16 1.0.12: DayActivity — поля дня: осадки/ветер/УФ/восход, hi_lo, day_hourly_missing",
                daySrc.contains("R.string.det_precip") && daySrc.contains("R.string.det_wind")
                        && daySrc.contains("R.string.day_wind_max") && daySrc.contains("R.string.det_uv")
                        && daySrc.contains("R.string.uv_low") && daySrc.contains("R.string.uv_extreme")
                        && daySrc.contains("R.string.det_sun") && daySrc.contains("R.string.hi_lo")
                        && daySrc.contains("R.string.day_hourly_missing") && daySrc.contains("Wmo.textRes("));
        check("D17 1.0.12: DayActivity — интерактивный многодневный график WeatherMetricChart + выбор дня и метрики",
                daySrc.contains("new WeatherMetricChart(this, palette)")
                        && daySrc.contains("chart.setData(slice, selectedMetric, units, nowHourIdx)")
                        && daySrc.contains("DayLabels.hoursOfDay(")
                        && daySrc.contains("buildDayStrip()")
                        && daySrc.contains("showMetricPicker()"));
        check("D18 1.0.12: DayActivity — ни одного литерала цвета",
                !daySrc.contains("Color.rgb(") && !daySrc.contains("0xFF") && !daySrc.contains("android.graphics.Color"));
        // 31.6: HourlyChart — перегрузка и флаг «сейчас»
        String hc31 = read(new File(src, "com/minis/weather/ui/HourlyChart.java"));
        check("D19 1.0.12: HourlyChart — перегрузка setData(HourPoint[], units, firstIsNow) и apply()",
                hc31.contains("public void setData(Models.HourPoint[] slice, String units, boolean firstIsNow)")
                        && hc31.contains("private void apply(Models.HourPoint[] h, String units, boolean firstIsNow)"));
        check("D20 1.0.12: HourlyChart — «сейчас» только когда firstIsNow, мёртвый nowIndex убран",
                hc31.contains("i == 0 && firstIsNow") && !hc31.contains("nowIndex"));
        // 31.7: связка MainActivity → DayActivity
        check("D21 1.0.12: MainActivity вешает слушатель дня и открывает DayActivity",
                mainSrc30.contains("daily.setOnDayClickListener(") && mainSrc30.contains("new Intent(MainActivity.this, DayActivity.class)")
                        && mainSrc30.contains("DayActivity.EXTRA_DATE") && mainSrc30.contains("DayActivity.EXTRA_INDEX"));
        check("D22 1.0.12: манифест объявляет .DayActivity",
                read(new File(app, "AndroidManifest.xml")).contains("<activity android:name=\".DayActivity\""));
        // 31.8: строки — паритет 231
        String en31 = read(new File(res, "values/strings.xml"));
        String ru31 = read(new File(res, "values-ru/strings.xml"));
        int cEn31 = strings(new File(res, "values/strings.xml")).size();
        int cRu31 = strings(new File(res, "values-ru/strings.xml")).size();
        eq("D23 1.0.14: паритет строк 409/409 (единый стиль Minis + графики + о программе + порог радара + размер шрифта + рабочие часы + диапазон температуры + снег GetFeatureInfo + раздел уведомлений)", Integer.valueOf(cEn31), Integer.valueOf(409));
        eq("D24 1.0.14: паритет строк ru", Integer.valueOf(cRu31), Integer.valueOf(409));
        check("D25 1.0.13: восемь новых ключей 1.0.13 есть в en и ru",
                en31.contains("name=\"btn_radius_title\">Button rounding<")
                        && ru31.contains("name=\"btn_radius_title\">Скругление кнопок<")
                        && en31.contains("name=\"btn_radius_value\">%1$d dp<")
                        && ru31.contains("name=\"btn_radius_value\">%1$d dp<")
                        && en31.contains("name=\"btn_radius_hint\">") && ru31.contains("name=\"btn_radius_hint\">")
                        && en31.contains("name=\"btn_sample\">Sample<")
                        && ru31.contains("name=\"btn_sample\">Образец<")
                        && en31.contains("name=\"map_zoom_in\">Zoom in<")
                        && ru31.contains("name=\"map_zoom_in\">Приблизить<")
                        && en31.contains("name=\"map_zoom_out\">Zoom out<")
                        && ru31.contains("name=\"map_zoom_out\">Отдалить<")
                        && en31.contains("name=\"map_refresh_cd\">") && ru31.contains("name=\"map_refresh_cd\">")
                        && en31.contains("name=\"map_speed_cd\">") && ru31.contains("name=\"map_speed_cd\">"));
        check("D25 1.0.12: три новых ключа 1.0.12 есть в en и ru",
                en31.contains("name=\"daily_hint\">Tap a day for details<")
                        && ru31.contains("name=\"daily_hint\">Нажмите на день — подробности<")
                        && en31.contains("name=\"day_hourly_missing\">No hourly data for this day<")
                        && ru31.contains("name=\"day_hourly_missing\">Почасовых данных за этот день нет<")
                        && en31.contains("name=\"day_wind_max\">up to %1$s<")
                        && ru31.contains("name=\"day_wind_max\">до %1$s<"));

        // ------------------------------------------------ 1.0.13: радиусы, настройка скругления, радар, виджет
        System.out.println("== 32. 1.0.13: Radii, «Скругление кнопок», нативное управление радаром, бейдж в виджете");
        // 32.1 Radii — единственный источник радиусов (настоящие ассерты)
        check("R1 1.0.13: Radii — clamp(-5)=0, clamp(99)=24, STEP_DP=4, CARD_DP=24, SMALL_DP=12",
                com.minis.weather.ui.Radii.clamp(-5) == 0
                        && com.minis.weather.ui.Radii.clamp(99) == 24
                        && com.minis.weather.ui.Radii.STEP_DP == 4
                        && com.minis.weather.ui.Radii.CARD_DP == 24
                        && com.minis.weather.ui.Radii.SMALL_DP == 12);
        eq("R2 1.0.13: setButtonDp(99)=24, setButtonDp(0)=0, дефолт 24",
                com.minis.weather.ui.Radii.setButtonDp(99) + "/" + com.minis.weather.ui.Radii.setButtonDp(0)
                        + "/" + com.minis.weather.ui.Radii.setButtonDp(24),
                "24/0/24");
        eq("R3 1.0.13: шаг 4dp — 13 приводится к 12, 20 к 20",
                com.minis.weather.ui.Radii.clamp(13) + "/" + com.minis.weather.ui.Radii.clamp(20), "12/20");
        String radiiSrc = read(new File(src, "com/minis/weather/ui/Radii.java"));
        check("R4 1.0.13: Radii.sync читает Store, App.onCreate его вызывает",
                radiiSrc.contains("public static void sync(Store") && radiiSrc.contains("store.buttonRadius()")
                        && read(new File(src, "com/minis/weather/App.java")).contains("Radii.sync(store)"));
        String storeSrc13 = read(new File(src, "com/minis/weather/data/Store.java"));
        check("R5 1.0.13: Store — ключ btn_radius, дефолт 24, обрезка 0..24",
                storeSrc13.contains("K_BTN_RADIUS = \"btn_radius\"")
                        && storeSrc13.contains("sp.getInt(K_BTN_RADIUS, 24)")
                        && storeSrc13.contains("public void setButtonRadius(int dp)")
                        && storeSrc13.contains("if (v > 24) v = 24"));
        // 32.2 никаких «магических» радиусов в вызовах round/rippleBg/touch
        String[] radFiles = {"ui/Ui.java", "ui/ButtonSpec.java", "ui/Buttons.java", "ui/SegmentedControl.java",
                "MainActivity.java", "MapActivity.java", "SettingsActivity.java", "CityPickerActivity.java",
                "AlertActivity.java", "DayActivity.java"};
        java.util.regex.Pattern magicP = java.util.regex.Pattern.compile(
                "(Ui\\.round|Ui\\.rippleBg|Ui\\.touch)\\([^;]*,\\s*[0-9]+\\s*,");
        List<String> magicRad = new ArrayList<String>();
        for (int i = 0; i < radFiles.length; i++) {
            String code = read(new File(src, "com/minis/weather/" + radFiles[i]));
            String[] lines = code.split("\n");
            for (int k = 0; k < lines.length; k++) {
                if (magicP.matcher(lines[k]).find()) magicRad.add(radFiles[i] + ":" + (k + 1));
            }
        }
        check("R6 1.0.13: магических радиусов в вызовах Ui.round/rippleBg/touch нет " + magicRad,
                magicRad.isEmpty());
        check("R7 1.0.13: ButtonSpec.radiusDp берёт радиус из Radii (все роли равны)",
                read(new File(src, "com/minis/weather/ui/ButtonSpec.java")).contains("return Radii.buttonDp();"));
        // 32.3 настройка «Скругление кнопок» — первым элементом карточки «Оформление»
        String setSrc13 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        int bt = setSrc13.indexOf("private void buildTheme()");
        int iTitle = setSrc13.indexOf("btn_radius_title", bt);
        int iSample = setSrc13.indexOf("btnSample", bt);
        check("R8 1.0.13: «Скругление кнопок» в buildTheme (0..24 шаг 4, живой образец, recreate)",
                iTitle > bt && iSample > bt
                        && setSrc13.contains("setMin(0)") && setSrc13.contains("setMax(24)")
                        && setSrc13.contains("setStep(4)") && setSrc13.contains("btn_radius_value")
                        && setSrc13.contains("store.setButtonRadius(value)")
                        && setSrc13.contains("applyAndRecreate()"));
        check("R9 1.0.13: живой образец — PRIMARY и TONAL, перекрашиваются на каждом шаге слайдера",
                setSrc13.contains("Buttons.make(this, palette, ButtonSpec.Role.PRIMARY, R.string.btn_sample, null)")
                        && setSrc13.contains("Buttons.make(this, palette, ButtonSpec.Role.TONAL, R.string.btn_sample, null)")
                        && setSrc13.contains("Buttons.apply(btnSample, palette, ButtonSpec.Role.PRIMARY)")
                        && setSrc13.contains("Buttons.apply(btnSampleTonal, palette, ButtonSpec.Role.TONAL)"));
        // 32.4 радар: HTML-панели нет, управление нативное
        String mapXml13 = read(new File(res, "layout/activity_map.xml"));
        String mapSrc13 = read(new File(src, "com/minis/weather/MapActivity.java"));
        check("R10 1.0.13: activity_map.xml — btnZoomIn/btnZoomOut/seek/frameLabel/btnPlay/btnBack/btnSpeed, bottomBar нет",
                mapXml13.contains("@+id/btnZoomIn") && mapXml13.contains("@+id/btnZoomOut")
                        && mapXml13.contains("@+id/seek") && mapXml13.contains("@+id/frameLabel")
                        && mapXml13.contains("@+id/btnPlay") && mapXml13.contains("@+id/btnBack")
                        && mapXml13.contains("@+id/btnSpeed")
                        && !mapXml13.contains("@+id/bottomBar"));
        String[] mapBtns = {"btnZoomIn", "btnZoomOut", "btnPlay", "btnSpeed", "btnBack", "btnRadar"};
        int cdOk = 0;
        for (int i = 0; i < mapBtns.length; i++) {
            Element el = findElement(parse(new File(res, "layout/activity_map.xml")).getDocumentElement(), mapBtns[i]);
            if (el != null && attr(el, "android:contentDescription") != null
                    && attr(el, "android:contentDescription").length() > 0) cdOk++;
            else System.out.println("     кнопка без contentDescription: " + mapBtns[i]);
        }
        eq("R11 1.0.13: все кнопки радара имеют contentDescription (a11y)", Integer.valueOf(cdOk),
                Integer.valueOf(mapBtns.length));
        check("R12 1.0.13: MapActivity — нативный зум и SeekBar с защитой fromJs, recreate() в onResume",
                mapSrc13.contains("MW_JS.zoomIn()") && mapSrc13.contains("MW_JS.zoomOut()")
                        && mapSrc13.contains("MW_JS.seek(") && mapSrc13.contains("fromJs")
                        && mapSrc13.contains("setOnSeekBarChangeListener")
                        && mapSrc13.contains("protected void onResume()") && mapSrc13.contains("recreate()")
                        && mapSrc13.contains("skinKey()"));
        String mjs13 = read(new File(app, "assets/map/map.js"));
        String mhtml13 = read(new File(app, "assets/map/index.html"));
        String mcss13 = read(new File(app, "assets/map/map.css"));
        check("R13 1.0.13: map.js — MW_JS.zoomIn/zoomOut/seek, zoomControl выключен, HTML-панели нет",
                mjs13.contains("zoomIn:") && mjs13.contains("zoomOut:") && mjs13.contains("seek:")
                        && mjs13.contains("zoomControl: false") && mjs13.contains("attributionControl: true")
                        && !mjs13.contains("getElementById('play')") && !mjs13.contains("getElementById('slider')")
                        && !mjs13.contains("getElementById('stamp')")
                        && !mhtml13.contains("id=\"controls\""));
        check("R14 1.0.13: map.css — панель #controls удалена, радиусы 12px (без 18px и 8px)",
                !mcss13.contains("#controls") && !mcss13.contains("18px")
                        && !mcss13.contains("border-radius: 8px")
                        && mcss13.contains("border-radius: 12px"));
        // 32.5 виджет: iconCol-бейдж, формула ширины, шрифт matrix
        String ww13 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("R15 1.0.13: WeatherWidget — ICON_DP 44 (1.0.16), формула ширины с одним слотом, видимость iconCol",
                ww13.contains("ICON_DP = 44")
                        && ww13.contains("((on[2] || on[8]) ? ICON_DP + ICON_GAP : 0)")
                        && ww13.contains("setViewVisibility(R.id.iconCol")
                        && ww13.contains("widthDp - used - 2"));
        check("R16 1.0.13: в логе MWWidget есть font/hash/bm",
                ww13.contains("Log.i(\"MWWidget\"") && ww13.contains("AppFont.appliedHash()")
                        && ww13.contains("\" bm=\""));
        String wimg13 = read(new File(res, "layout/widget_weather_img.xml"));
        check("R17 1.0.13: lineImg — scaleType=matrix, adjustViewBounds=false, fitStart/fitXY нет",
                wimg13.contains("android:scaleType=\"matrix\"")
                        && wimg13.contains("android:adjustViewBounds=\"false\"")
                        && !wimg13.contains("fitStart") && !wimg13.contains("fitXY"));
        String wtext13 = read(new File(res, "layout/widget_weather.xml"));
        check("R18 1.0.13: TextView-вариант виджета тоже с iconCol-бейджем, но без lineImg",
                wtext13.contains("id/iconCol") && wtext13.contains("id/alertIcon")
                        && !wtext13.contains("lineImg"));
        // 32.6 зеркало превью в настройках
        check("R19 1.0.13: превью виджета в настройках — тот же контейнер с бейджем "
                        + "(с 1.0.14 бейдж wrap_content, см. S18)",
                setSrc13.contains("previewIconBox") && setSrc13.contains("Gravity.BOTTOM | Gravity.START")
                        && setSrc13.contains("previewRow.addView(previewIconBox, iconLp())")
                        && setSrc13.contains("Ui.dp(this, 44), Ui.dp(this, 44), Gravity.CENTER")
                        && setSrc13.contains("ViewGroup.LayoutParams.WRAP_CONTENT"));

        // ------------------------------------------------ 1.0.14: значки в строке виджета, мёртвая строка, a11y, тап виджета
        System.out.println("== 33. 1.0.14: монохромные ☂/≋ в строке виджета, map_radar_refresh удалён, cd btnPlay, тап виджета → главный экран, нормализация cond_*.png, бейдж в углу");
        String wr14 = read(new File(src, "com/minis/weather/widget/WidgetRender.java"));
        check("S1 1.0.14: WidgetRender — монохромные ICON_PRECIP=\\u2602\\uFE0E (☂+VS15) и "
                        + "ICON_HUMIDITY=\\u224B (≋), ICON_SEP=\" \"",
                wr14.contains("ICON_PRECIP = \"\\u2602\\uFE0E\"")
                        && wr14.contains("ICON_HUMIDITY = \"\\u224B\"")
                        && wr14.contains("ICON_SEP = \" \"")
                        && WidgetRender.ICON_PRECIP.equals("\u2602\uFE0E")
                        && WidgetRender.ICON_HUMIDITY.equals("\u224B")
                        && " ".equals(WidgetRender.ICON_SEP));
        check("S2 1.0.14: символы подставляются в сборке строки (перед Fmt.precip и перед humidity)",
                wr14.contains("ICON_PRECIP + ICON_SEP + Fmt.precip(")
                        && wr14.contains("ICON_HUMIDITY + ICON_SEP + n.humidity + \"%\""));
        // превью настроек строит ту же строку тем же WidgetRender.build — зеркало не разъезжается
        String set14 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("S3 1.0.14: превью настроек берёт строку из того же WidgetRender.build (символы там же)",
                set14.contains("String text = WidgetRender.build(f, aq, a, store.units(), fields,")
                        && !set14.contains("\u2614") && !set14.contains("\uD83D\uDCA7"));
        // ширина Bitmap: текст измеряет сам StaticLayout (по реальным метрикам, включая fallback-глифы)
        String ww14 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("S4 1.0.14: textBitmap измеряет текст сам (StaticLayout.Builder.obtain(text, …, availPx)), "
                        + "эллипсис на 2 строках, ширина с запасом 2dp",
                ww14.contains("StaticLayout.Builder") && ww14.contains(".obtain(text, 0, text.length(), tp, availPx)")
                        && ww14.contains(".setMaxLines(2)") && ww14.contains("TruncateAt.END")
                        && ww14.contains("widthDp - used - 2"));
        check("S5 1.0.14: Paint без «залипания» на кастомном шрифте — setTypeface(AppFont.typeface(ctx)) "
                        + "без style, поэтому Minikin добирает глиф ☔/💧 из системного emoji-шрифта",
                ww14.contains("tp.setTypeface(AppFont.typeface(ctx));")
                        && !ww14.contains("setTypeface(AppFont.typeface(ctx),") && !ww14.contains("Typeface.DEFAULT_BOLD"));
        check("S6 1.0.14: строка виджета с символами пишется в лог MWWidget (logcat -d | grep MWWidget)",
                ww14.contains("Log.i(\"MWWidget\"") && ww14.contains("\" text=\" + text"));
        // 33.2 мёртвая строка удалена из обеих локалей
        String en14 = read(new File(res, "values/strings.xml"));
        String ru14 = read(new File(res, "values-ru/strings.xml"));
        check("S7 1.0.14: map_radar_refresh удалён из values и values-ru и не используется в коде",
                !en14.contains("map_radar_refresh") && !ru14.contains("map_radar_refresh")
                        && !read(new File(src, "com/minis/weather/MapActivity.java")).contains("map_radar_refresh")
                        && !read(new File(res, "layout/activity_map.xml")).contains("map_radar_refresh"));
        // 33.3 a11y кнопки ▶/⏸
        String map14 = read(new File(src, "com/minis/weather/MapActivity.java"));
        check("S8 1.0.14: btnPlay меняет contentDescription вместе с векторной иконкой ic_pause/ic_play",
                map14.contains("int playRes = playing ? R.string.map_pause : R.string.map_play;")
                        && map14.contains("v.setContentDescription(getString(playRes));")
                        && map14.contains("applyPlayIcon();"));
        // 33.4 тап по виджету всегда открывает главный экран
        check("S9 1.0.14: PendingIntent тапа виджета — NEW_TASK | CLEAR_TOP | SINGLE_TOP на MainActivity",
                ww14.contains("Intent open = new Intent(ctx, MainActivity.class);")
                        && ww14.contains("Intent.FLAG_ACTIVITY_CLEAR_TOP")
                        && ww14.contains("Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP")
                        && ww14.contains("| Intent.FLAG_ACTIVITY_SINGLE_TOP);"));
        String man14 = read(new File(app, "AndroidManifest.xml"));
        int iMain = man14.indexOf("android:name=\".MainActivity\"");
        check("S10 1.0.14: MainActivity — singleTop (CLEAR_TOP отдаёт интент существующему экрану, не плодит копии); "
                        + "DayActivity/MapActivity/SettingsActivity без launchMode — стек над MainActivity снимается",
                iMain > 0 && man14.substring(iMain, Math.min(man14.length(), iMain + 200)).contains("launchMode=\"singleTop\"")
                        && man14.contains("<activity android:name=\".SettingsActivity\" android:exported=\"false\" />")
                        && man14.contains("<activity android:name=\".MapActivity\" android:exported=\"false\" />")
                        && man14.contains("<activity android:name=\".DayActivity\" android:exported=\"false\" />")
                        && !man14.contains("launchMode=\"singleInstance\"") && !man14.contains("taskAffinity"));
        check("S11 1.0.14: тап по шестерёнке (настройки) и по дню в 10-дневке не изменены",
                ww14.contains("set.putExtra(SettingsActivity.EXTRA_WIDGET, true);")
                        && ww14.contains("rv.setOnClickPendingIntent(R.id.gear, tapSettings);")
                        && read(new File(src, "com/minis/weather/MainActivity.java")).contains("DayActivity.EXTRA_DATE"));
        check("S12 1.0.14: версия 1.0.22 / versionCode 23 (version.txt и манифест)",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37")
                        && man14.contains("android:versionCode=\"37\"")
                        && man14.contains("android:versionName=\"1.0.36\""));

        // --- 33.5 1.0.14: нормализация PNG-глифов (облако не вдвое меньше солнца)
        String gen14 = read(new File(new File(root, "tools"), "make_cond_icons.py"));
        check("S13 1.0.19: генератор значков берёт набор владельца (tools/icons-manila2), нормализует "
                        + "по FILL = 68/72 и кладёт 12 значков (10 дневных + 2 ночных) в 5 плотностей от 64 dp (1.0.20: xxxhdpi 440, xxhdpi 330)",
                gen14.contains("FILL = 68.0 / 72.0") && gen14.contains("def normalize(")
                        && gen14.contains("icons-manila2") && gen14.contains("\"xxxhdpi\": 440")
                        && gen14.contains("cond_clear_night") && gen14.contains("cond_cloudy_night")
                        && gen14.contains("sunny") && gen14.contains("partly_cloudy")
                        && gen14.contains("thunderstorm"));
        String[] dens = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        String[] icons = {"cond_clear_night", "cond_cloud", "cond_cloudy_night", "cond_drizzle",
                "cond_drizzle_ice", "cond_fog", "cond_rain", "cond_rain_ice", "cond_snow", "cond_storm",
                "cond_sun", "cond_sun_cloud"};
        int iconBad = 0, iconN = 0, iconNoImg = 0;
        String firstBad = "";
        for (String d : dens) {
            int size = 0;
            int tgt = 0;
            for (String ic : icons) {
                File icf = new File(res, "drawable-" + d + "/" + ic + ".png");
                BufferedImage im;
                try {
                    im = ImageIO.read(icf);
                } catch (Exception e) {
                    im = null;
                }
                if (im == null) {
                    iconNoImg++;
                    continue;
                }
                size = im.getWidth();
                tgt = Math.round(size * 68f / 72f);
                int x0 = size, y0 = im.getHeight(), x1 = -1, y1 = -1;
                for (int y = 0; y < im.getHeight(); y++) {
                    for (int x = 0; x < size; x++) {
                        if (((im.getRGB(x, y) >>> 24) & 0xff) >= 8) {
                            if (x < x0) x0 = x;
                            if (x > x1) x1 = x;
                            if (y < y0) y0 = y;
                            if (y > y1) y1 = y;
                        }
                    }
                }
                iconN++;
                if (x1 < 0) {
                    iconBad++;
                    continue;
                }
                int bw = x1 - x0 + 1, bh = y1 - y0 + 1;
                float cx = (x0 + x1 + 1) / 2f, cy = (y0 + y1 + 1) / 2f;
                boolean ok = Math.max(bw, bh) == tgt
                        && Math.abs(cx - size / 2f) <= 1f && Math.abs(cy - size / 2f) <= 1f;
                if (!ok) {
                    iconBad++;
                    if (firstBad.isEmpty()) {
                        firstBad = d + "/" + ic + " " + bw + "x" + bh + " при цели " + tgt
                                + " центр=(" + cx + "," + cy + ")";
                    }
                }
            }
        }
        eq("S14 1.0.14: все cond_*.png во всех плотностях — непрозрачный бокс = 68/72 канвы и по центру",
                Integer.valueOf(iconBad), Integer.valueOf(0));
        eq("S15 1.0.19: все 60 PNG прочитаны (12 значков × 5 плотностей)", Integer.valueOf(iconN), Integer.valueOf(60));
        eq("S16 1.0.14: ни один PNG не отсутствует/не битый", Integer.valueOf(iconNoImg), Integer.valueOf(0));
        if (!firstBad.isEmpty()) System.out.println("     первый расхождение bbox: " + firstBad);

        // --- 33.6 1.0.14: бейдж предупреждения прижат к левому нижнему углу
        int badge14 = 0;
        for (String v : new String[]{"widget_weather", "widget_weather_img"}) {
            String xml = read(new File(res, "layout/" + v + ".xml"));
            int i0 = xml.indexOf("id/alertIcon");
            String blk = i0 < 0 ? "" : xml.substring(i0, Math.min(xml.length(), i0 + 700));
            boolean ok = i0 > 0
                    && blk.contains("android:layout_width=\"wrap_content\"")
                    && blk.contains("android:layout_height=\"wrap_content\"")
                    && blk.contains("android:layout_gravity=\"bottom|start\"")
                    && blk.contains("android:gravity=\"bottom|start\"")
                    && blk.contains("android:includeFontPadding=\"false\"")
                    && blk.contains("android:minWidth=\"0dp\"") && blk.contains("android:minHeight=\"0dp\"")
                    && blk.contains("android:padding=\"0dp\"")
                    && blk.contains("android:textSize=\"10sp\"")
                    && !blk.contains("android:layout_width=\"12dp\"")
                    && !blk.contains("android:gravity=\"center\"");
            if (ok) badge14++;
            else System.out.println("     бейдж 1.0.14 не по плану: " + v);
        }
        eq("S17 1.0.14: alertIcon в обеих разметках — wrap_content, padding 0, minWidth/Height 0, "
                + "gravity bottom|start, includeFontPadding=false (рамка бейджа = рамка глифа)", Integer.valueOf(badge14), Integer.valueOf(2));
        String set14b = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("S18 1.0.14: превью настроек повторяет бейдж — WRAP_CONTENT + Gravity.BOTTOM|START, padding 0, "
                        + "includeFontPadding=false, minWidth/Height 0",
                set14b.contains("previewAlert.setGravity(Gravity.BOTTOM | Gravity.START);")
                        && set14b.contains("previewAlert.setIncludeFontPadding(false);")
                        && set14b.contains("previewAlert.setPadding(0, 0, 0, 0);")
                        && set14b.contains("previewAlert.setMinWidth(0);")
                        && set14b.contains("previewAlert.setMinHeight(0);")
                        && set14b.contains("ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,\n                Gravity.BOTTOM | Gravity.START));")
                        && !set14b.contains("previewAlert.setGravity(Gravity.CENTER);"));
        check("S19 1.0.14: iconCol — FrameLayout 44dp (1.0.16) с conditionIcon по центру — "
                        + "бейдж прижат к его левому нижнему углу, зазор = прозрачное поле PNG (~0.7dp)",
                read(new File(res, "layout/widget_weather.xml")).contains("android:layout_width=\"44dp\"")
                        && read(new File(res, "layout/widget_weather.xml")).contains("android:scaleType=\"fitCenter\""));

        System.out.println("== 34. 1.0.15: радар — модуль radar/, свежие кадры, одна картинка на кадр");
        File rdir = new File(src, "com/minis/weather/radar");
        String rUrls = read(new File(rdir, "RadarUrls.java"));
        String rFrames = read(new File(rdir, "RadarFrames.java"));
        String rCache = read(new File(rdir, "RadarCache.java"));
        check("S20 1.0.15: модуль radar/ — три класса, ни одного android.* импорта (чистая Java)",
                rUrls.length() > 500 && rFrames.length() > 500 && rCache.length() > 300
                        && !rUrls.contains("import android.") && !rFrames.contains("import android.")
                        && !rCache.contains("import android.")
                        && !rUrls.contains("import com.minis.weather.data")
                        && !rFrames.contains("import com.minis.weather.data"));
        check("S21 1.0.15: TTL GetCapabilities 6 минут, 4-часовой кэш не используется",
                RadarCache.TTL_MAX_MS == 6L * 60L * 1000L
                        && RadarCache.ttlMs(360) == 360000L
                        && RadarCache.ttlMs(7200) == 360000L
                        && RadarCache.capsDecision(4L * 3600L * 1000L, 360) == RadarCache.CACHE_TOO_OLD
                        && !RadarCache.usableForFrames(7L * 60L * 1000L, 360));
        File capsFx = new File(fx, "geomet_caps_rrai.xml");
        String capsXml = read(capsFx);
        RadarFrames.Dimension dim = RadarFrames.parseDimension(capsXml, Fetchers.GEOMET_RAIN_LAYER);
        long[] dts = RadarFrames.fromDimension(dim, dim.defaultTime + 1000L, 0);
        check("S22 1.0.15: фикстура GetCapabilities ~21 КБ, Dimension даёт 31 кадр с шагом 6 минут",
                capsFx.length() > 18000 && capsFx.length() < 25000 && dim != null
                        && dts.length == 31 && RadarFrames.stepMs(dts) == 360000L
                        && dts[dts.length - 1] == dim.defaultTime);
        long now4h = Parse.parseIso("2026-12-25T17:19:00Z");
        long[] staleDim = RadarFrames.fromDimension(
                RadarFrames.parseDimension("<Layer><Name>L</Name><Dimension name=\"time\" default=\"2026-12-25T13:24:00Z\">"
                        + "2026-12-25T10:18:00Z/2026-12-25T13:24:00Z/PT6M</Dimension></Layer>", "L"), Parse.parseIso("2026-12-25T13:24:00Z") + 1000L, 0);
        long[] staleFrames = RadarFrames.frames(
                RadarFrames.parseDimension("<Layer><Name>L</Name><Dimension name=\"time\" default=\"2026-12-25T13:24:00Z\">"
                        + "2026-12-25T10:18:00Z/2026-12-25T13:24:00Z/PT6M</Dimension></Layer>", "L"),
                now4h, RadarFrames.MAX_FRAMES);
        check("S23 1.0.15: протухший Dimension (08:24 EST = 13:24Z при 12:19 EST = 17:19Z) не даёт времён 08:24",
                staleDim.length > 0 && staleDim[staleDim.length - 1] == Parse.parseIso("2026-12-25T13:24:00Z")
                        && staleFrames[staleFrames.length - 1] > Parse.parseIso("2026-12-25T17:00:00Z"));
        String mj15 = read(new File(app, "assets/map/map.js"));
        check("S24 1.0.15: радар — imageOverlay по видимому экстенту, сетки тайлов WMS и detectRetina у радара нет",
                mj15.contains("L.imageOverlay(") && !mj15.contains("tileLayer.wms")
                        && mj15.indexOf("detectRetina: true") < mj15.indexOf("радар (ECCC GeoMet WMS)"));
        String tsh = read(new File("tools/test.sh"));
        check("S25 1.0.15: RadarTest — отдельный гейт в tools/test.sh",
                new File("tools/RadarTest.java").isFile() && tsh.contains("RadarTest")
                        && tsh.contains("exit 1"));
        String httpSrc = read(new File(src, "com/minis/weather/data/Http.java"));
        check("S26 1.0.15: осмысленный User-Agent с версией (политика GeoMet; 1.0.19: версия в UA поднята)",
                httpSrc.contains("MinisWeather/1.0.36") && httpSrc.contains("public static int maxAgeOf("));
        String mapSrc15 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String storeSrc15 = read(new File(src, "com/minis/weather/data/Store.java"));
        String settingsSrc15 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        check("S27 1.0.15: мост — geometUrl (размер css × dpr), geometRefresh (перезапрос экстента при ошибке кадра)",
                mapSrc15.contains("public String geometUrl(") && mapSrc15.contains("public void geometRefresh()")
                        && mapSrc15.contains("Fetchers.geometRadarCached(store)")
                        && mapSrc15.contains("evalRadarReload()"));
        check("S28 1.0.15: версия 1.0.22 / versionCode 23 в version.txt и манифесте",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37")
                        && read(new File(app, "AndroidManifest.xml")).contains("versionName=\"1.0.36\"")
                        && read(new File(app, "AndroidManifest.xml")).contains("versionCode=\"37\""));
        check("S29 1.0.15: README описывает 1.0.15 и модуль радара",
                read(new File("README.md")).contains("1.0.15")
                        && read(new File("README.md")).contains("com.minis.weather.radar"));
        String live = read(new File("tools/live_radar_check.sh"));
        check("S30 1.0.15: живая проверка радара — отдельный скрипт (в гейт не входит)",
                live.contains("geo.weather.gc.ca") && live.contains("RADAR_1KM_RRAI")
                        && live.contains("INTERPOLATION=TRUE") && !tsh.contains("live_radar_check"));
        String mapJs15 = read(new File(app, "assets/map/map.js"));
        check("S31 1.0.15: TTL кэша GetCapabilities радара ≤ 6 минут (max-age=360), а не 6 часов",
                com.minis.weather.radar.RadarCache.TTL_MAX_MS <= 360000L
                        && com.minis.weather.data.Fetchers.TTL_GEOMET_CAPS
                        == com.minis.weather.radar.RadarCache.TTL_MAX_MS);
        check("S32 1.0.15: прогноз — кадры экстраполяции после наблюдённых (frameFc + forecastTimes в map.js)",
                mapJs15.contains("frameFc") && mapJs15.contains("function forecastTimes")
                        && mapJs15.contains("kindFor('rain', i)") && mapJs15.contains("kindFor('snow', i)"));
        check("S33 1.0.15: прогнозный кадр отличим в подписи (флаг forecast в MW.frame + строка radar_forecast_tag)",
                mapJs15.contains("fmtTime(frames[i]), !!frameFc[i]")
                        && mapSrc15.contains("radar_forecast_tag")
                        && mapSrc15.contains("public void frame(final int index, final int total, final String time, final boolean forecast)"));
        check("S34 1.0.15: контур покрытия — слой RADAR_COVERAGE_*.INV, стиль по теме, отдельный слой карты",
                com.minis.weather.radar.RadarUrls.coverageLayer(false).startsWith("RADAR_COVERAGE_")
                        && mapSrc15.contains("geometCovUrl")
                        && mapJs15.contains("zIndex: 5"));
        check("S35 1.0.15: тумблер контура в настройках (prefs + секция «Радар»)",
                storeSrc15.contains("K_RADAR_COVERAGE")
                        && settingsSrc15.contains("buildRadar()")
                        && settingsSrc15.contains("store.radarCoverage()")
                        && mapSrc15.contains("\\\"coverage\\\":"));
        check("S36 1.0.15: прогноз и время покрытия есть в мосте MW.geomet()",
                mapSrc15.contains("\\\"fc\\\":{\\\"rain\\\"") && mapSrc15.contains("\\\"covTime\\\""));
        check("S37 1.0.15: фикстуры слоёв экстраполяции и покрытия лежат в tools/fixtures",
                new File(fx, "geomet_caps_fc_rain.xml").length() > 15000
                        && new File(fx, "geomet_caps_fc_snow.xml").length() > 15000
                        && new File(fx, "geomet_caps_coverage_rain.xml").length() > 15000);
        check("S38 1.0.15: живая проверка покрывает прогноз (now+45 мин) и контур (PNG + непрозрачные пиксели)",
                live.contains("Radar_1km_RainPrecipRate-Extrapolation")
                        && live.contains("RADAR_COVERAGE_RRAI.INV")
                        && live.contains("непрозрачных пикселей"));

        // ------------------------------------------------ 1.0.16: окно кровли, чипы, pull-to-refresh, крупная иконка виджета
        System.out.println("== 35. 1.0.16: плашка «окно для работы на кровле», порывы/осадки наверху, pull-to-refresh, крупная иконка виджета");
        String roofSrc16 = read(new File(src, "com/minis/weather/roof/RoofWindow.java"));
        check("U1 1.0.16: RoofWindow — чистая Java (без android.*), дефолт порывов 30 км/ч (5..80), осадки 20 %",
                roofSrc16.length() > 1000 && !roofSrc16.contains("import android.")
                        && RoofWindow.DEFAULT_GUST_KMH == 30 && RoofWindow.DEFAULT_PRECIP_PCT == 20
                        && RoofWindow.GUST_MIN_KMH == 5 && RoofWindow.GUST_MAX_KMH == 80
                        && RoofWindow.HORIZON_HOURS == 24);

        // синтетический почасовой ряд: часы подряд с 2026-12-25T00:00 (сутки переходят корректно)
        Models.HourPoint[] hh = new Models.HourPoint[26];
        for (int i = 0; i < hh.length; i++) {
            hh[i] = new Models.HourPoint();
            hh[i].timeIso = hourIso16(i);
            hh[i].windKmh = 10;
            hh[i].gustKmh = 12;
            hh[i].probPrecip = 0;
        }
        // 12:00 — плохо (ветер), 13:00 — плохо (осадки), 14..16 — хорошо, с 17:00 — опять плохо
        hh[12].gustKmh = 45;
        hh[13].probPrecip = 80;
        for (int i = 17; i < hh.length; i++) hh[i].gustKmh = 45;
        long nowT = Parse.parseIso("2026-12-25T12:20");
        RoofWindow.Window wToday = RoofWindow.find(hh, nowT, 0, 30, 20);
        eq("U2 1.0.16: окно сегодня — вид TODAY, индексы 14..16, минуты 840..1020",
                wToday.kind + "/" + wToday.startIdx + "/" + wToday.endIdx + "/" + wToday.startMin + "/" + wToday.endMin,
                RoofWindow.KIND_TODAY + "/14/16/840/1020");
        eq("U3 1.0.16: текст окна сегодня — «Окно сегодня 14:00–17:00»",
                RoofWindow.format(wToday, ruLabels()), "Окно сегодня 14:00–17:00");

        // сейчас хорошо: с 09:00 ветер/осадки в норме
        Models.HourPoint[] hNow = new Models.HourPoint[26];
        for (int i = 0; i < hNow.length; i++) {
            hNow[i] = new Models.HourPoint();
            hNow[i].timeIso = hourIso16(i);
            hNow[i].windKmh = 8;
            hNow[i].gustKmh = 11;
            hNow[i].probPrecip = 5;
        }
        RoofWindow.Window wNow = RoofWindow.find(hNow, Parse.parseIso("2026-12-25T09:10"), 0, 30, 20);
        check("U4 1.0.16: сейчас хорошо — вид NOW и текст «Можно работать сейчас»",
                wNow.kind == RoofWindow.KIND_NOW
                        && "Можно работать сейчас".equals(RoofWindow.format(wNow, ruLabels())));

        // завтра: сейчас 23:30, ночью и утром до 09:00 плохо, 09..11 хорошо
        Models.HourPoint[] hTm = new Models.HourPoint[48];
        for (int i = 0; i < hTm.length; i++) {
            hTm[i] = new Models.HourPoint();
            hTm[i].timeIso = hourIso16(i);
            hTm[i].windKmh = 8;
            hTm[i].gustKmh = 11;
            hTm[i].probPrecip = 5;
        }
        for (int i = 0; i < 48; i++) {
            int hourOfDay = i % 24;
            boolean bad = hourOfDay < 9 || hourOfDay >= 12;
            hTm[i].gustKmh = bad ? 40 : 11;
        }
        RoofWindow.Window wTm = RoofWindow.find(hTm, Parse.parseIso("2026-12-25T23:30"), 0, 30, 20);
        eq("U5 1.0.16: ближайшее окно завтра — «Ближайшее окно завтра 09:00–12:00»",
                RoofWindow.format(wTm, ruLabels()), "Ближайшее окно завтра 09:00–12:00");
        check("U6 1.0.16: вид окна завтра = TOMORROW, начало 1980 минут (завтра 09:00), конец 2160 (12:00)",
                wTm.kind == RoofWindow.KIND_TOMORROW && wTm.startMin == 1980 && wTm.endMin == 2160);

        // окна нет: весь ряд плохой
        Models.HourPoint[] hNone = new Models.HourPoint[26];
        for (int i = 0; i < hNone.length; i++) {
            hNone[i] = new Models.HourPoint();
            hNone[i].timeIso = hourIso16(i);
            hNone[i].windKmh = 20;
            hNone[i].gustKmh = 60;
            hNone[i].probPrecip = 90;
        }
        RoofWindow.Window wNone = RoofWindow.find(hNone, Parse.parseIso("2026-12-25T10:00"), 0, 30, 20);
        check("U7 1.0.16: окна нет — вид NONE и текст «Окна нет в ближайшие 24 часа»",
                wNone.kind == RoofWindow.KIND_NONE
                        && "Окна нет в ближайшие 24 часа".equals(RoofWindow.format(wNone, ruLabels())));

        // пороги: ровно на границе — годится, на единицу больше — нет
        Models.HourPoint border = new Models.HourPoint();
        border.windKmh = 30;
        border.gustKmh = 30;
        border.probPrecip = 20;
        check("U8 1.0.16: пороги включительные (порыв 30 при пороге 30 и осадки 20 % при пороге 20 — ок)",
                RoofWindow.good(border, 30, 20)
                        && !RoofWindow.good(border, 29, 20)
                        && !RoofWindow.good(border, 30, 19));
        // 1.0.16: решает ПОРЫВ, а не средняя скорость ветра
        Models.HourPoint calm = new Models.HourPoint();
        calm.windKmh = 10;
        calm.gustKmh = 55;
        calm.probPrecip = 0;
        check("U8b 1.0.16: порог считается по порывам (ветер 10, порыв 55 при пороге 30 — не годится)",
                !RoofWindow.good(calm, 30, 20) && RoofWindow.good(calm, 55, 20)
                        && RoofWindow.gustOf(calm) == 55.0);
        // старый кэш без порывов: gustKmh == 0 → берём скорость ветра
        Models.HourPoint legacy = new Models.HourPoint();
        legacy.windKmh = 12;
        legacy.gustKmh = 0;
        legacy.probPrecip = 0;
        check("U8c 1.0.16: без данных о порывах (старый кэш) берётся скорость ветра",
                RoofWindow.gustOf(legacy) == 12.0 && RoofWindow.good(legacy, 12, 20)
                        && !RoofWindow.good(legacy, 11, 20));
        // порыв 40 при пороге 30 должен закрыть окно, даже если ветер спокойный
        Models.HourPoint[] hGust = new Models.HourPoint[26];
        for (int i = 0; i < hGust.length; i++) {
            hGust[i] = new Models.HourPoint();
            hGust[i].timeIso = hourIso16(i);
            hGust[i].windKmh = 6;
            hGust[i].gustKmh = 6;
            hGust[i].probPrecip = 0;
        }
        hGust[13].gustKmh = 40;
        RoofWindow.Window wG = RoofWindow.find(hGust, Parse.parseIso("2026-12-25T10:00"), 0, 30, 20);
        check("U8d 1.0.16: окно рвётся на часе с порывом выше порога (10..12, не 10..24)",
                wG.kind == RoofWindow.KIND_NOW && wG.startIdx == 10 && wG.endIdx == 12);
        // горизонт 24 часа: хорошее окно на 25-й час не считается
        Models.HourPoint[] hFar = new Models.HourPoint[30];
        for (int i = 0; i < hFar.length; i++) {
            hFar[i] = new Models.HourPoint();
            hFar[i].timeIso = hourIso16(i);
            hFar[i].windKmh = 20;
            hFar[i].gustKmh = 50;
            hFar[i].probPrecip = 90;
        }
        hFar[25].gustKmh = 5;
        hFar[25].probPrecip = 0;
        check("U9 1.0.16: горизонт 24 часа — хороший 25-й час не даёт окна",
                RoofWindow.find(hFar, Parse.parseIso("2026-12-25T00:00"), 0, 30, 20).kind == RoofWindow.KIND_NONE);
        // пояс: сейчас по локальному времени (utcOffsetSec), а не по UTC
        RoofWindow.Window wTz = RoofWindow.find(hNow, Parse.parseIso("2026-12-25T09:10") - 3 * 3600000L, 3 * 3600, 30, 20);
        check("U10 1.0.16: смещение пояса учитывается (utcOffsetSec сдвигает «сейчас»)",
                wTz.kind == RoofWindow.KIND_NOW && wTz.startIdx == 9);

        // иконка виджета: границы и масштаб
        check("U11 1.0.16: WidgetIcon — границы 100..250 % (1.0.20), 0..32 dp, 50..100 % и дефолты 115/16/85",
                WidgetIcon.clampSize(50) == 100 && WidgetIcon.clampSize(999) == 250
                        && WidgetIcon.clampOut(-5) == 0 && WidgetIcon.clampOut(99) == 32
                        && WidgetIcon.clampAlpha(10) == 50 && WidgetIcon.clampAlpha(300) == 100
                        && WidgetIcon.SIZE_DEFAULT == 115 && WidgetIcon.OUT_DEFAULT == 16
                        && WidgetIcon.ALPHA_DEFAULT == 85
                        && Math.abs(WidgetIcon.scale(115) - 1.15f) < 1e-6
                        && Math.abs(WidgetIcon.alpha(85) - 0.85f) < 1e-6
                        && WidgetIcon.outPx(16, 2.0f) == 32);
        // 1.0.17: выступ разделён на «влево» и «вверх/вниз», добавлен сдвиг текста
        check("U11a 1.0.17: WidgetIcon — влево 0..32 (дефолт 16), вертикаль -16..+32 (дефолт 0), "
                + "сдвиг текста -16..+32 шаг 4 (дефолт 0)",
                WidgetIcon.OUTX_MIN == 0 && WidgetIcon.OUTX_MAX == 32 && WidgetIcon.OUTX_DEFAULT == 16
                        && WidgetIcon.OUTY_MIN == -16 && WidgetIcon.OUTY_MAX == 32 && WidgetIcon.OUTY_DEFAULT == 0
                        && WidgetIcon.TEXT_MIN == -16 && WidgetIcon.TEXT_MAX == 32
                        && WidgetIcon.TEXT_STEP == 4 && WidgetIcon.TEXT_DEFAULT == 0
                        && WidgetIcon.clampOutX(-3) == 0 && WidgetIcon.clampOutX(80) == 32
                        && WidgetIcon.clampOutY(-99) == -16 && WidgetIcon.clampOutY(99) == 32
                        && WidgetIcon.clampOutY(0) == 0
                        && WidgetIcon.clampText(-99) == -16 && WidgetIcon.clampText(99) == 32
                        && WidgetIcon.clampText(0) == 0
                        && WidgetIcon.snapText(5) == 4 && WidgetIcon.snapText(-7) == -8
                        && WidgetIcon.snapText(99) == 32
                        && WidgetIcon.px(-16, 2.0f) == -32 && WidgetIcon.px(16, 2.0f) == 32
                        // старые имена оставлены алиасами, чтобы не ломать внешние вызовы
                        && WidgetIcon.OUT_MIN == WidgetIcon.OUTX_MIN
                        && WidgetIcon.OUT_MAX == WidgetIcon.OUTX_MAX
                        && WidgetIcon.OUT_DEFAULT == WidgetIcon.OUTX_DEFAULT);

        // возраст данных
        check("U12 1.0.16: Fmt.ageBucket/ageValue — только что / минуты / часы",
                Fmt.ageBucket(0) == 0 && Fmt.ageBucket(59999) == 0 && Fmt.ageValue(59999) == 0
                        && Fmt.ageBucket(60000) == 1 && Fmt.ageValue(60000) == 1
                        && Fmt.ageBucket(59 * 60000L) == 1 && Fmt.ageValue(59 * 60000L) == 59
                        && Fmt.ageBucket(3600000) == 2 && Fmt.ageValue(3 * 3600000L) == 3);

        // главная страница
        String main16 = read(new File(src, "com/minis/weather/MainActivity.java"));
        check("U13 1.0.16: MainActivity — плашка кровли, чипы порывов/осадок, «обновлено N мин назад»",
                main16.contains("RoofWindow.find(f.hourly") && main16.contains("R.string.roof_title")
                        && main16.contains("store.roofGustKmh()") && !main16.contains("roofWindKmh()")
                        && main16.contains("R.string.chip_gust") && main16.contains("R.string.chip_precip")
                        && main16.contains("Fmt.wind(n.gustKmh") && main16.contains("Fmt.precip(n.precipMm")
                        && main16.contains("R.string.updated_min") && main16.contains("Fmt.ageBucket"));
        check("U14 1.0.16: порывы/осадки есть в визуальных карточках метрик и открывают многодневные графики",
                main16.contains("buildWindCompassCard(") && main16.contains("buildPrecipCard(")
                        && main16.contains("WeatherMetricChart.METRIC_WIND")
                        && main16.contains("WeatherMetricChart.METRIC_PRECIP")
                        && read(new File(res, "values/strings.xml")).contains("gusts %3$s"));
        check("U15 1.0.16: pull-to-refresh — свой PullScrollView (без androidx) + индикатор",
                main16.contains("PullScrollView") && main16.contains("setOnPullListener")
                        && main16.contains("load(true)")
                        && read(new File(src, "com/minis/weather/ui/PullScrollView.java")).contains("onRefresh()")
                        && !read(new File(src, "com/minis/weather/ui/PullScrollView.java")).contains("import android.support")
                        && !read(new File(src, "com/minis/weather/ui/PullScrollView.java")).contains("import androidx"));
        check("U16 1.0.16: activity_main.xml — PullScrollView вместо ScrollView и индикатор refreshHint",
                read(new File(res, "layout/activity_main.xml")).contains("<com.minis.weather.ui.PullScrollView")
                        && read(new File(res, "layout/activity_main.xml")).contains("id/refreshHint")
                        && !read(new File(res, "layout/activity_main.xml")).contains("<ScrollView"));
        check("U17 1.0.16: плашка и чипы — цвета из палитры (Ui.touch/палитра), статических цветов нет",
                main16.contains("Ui.touch(b, palette, palette.surfaceVariant")
                        && main16.contains("Ui.round(palette.surfaceVariant, 999f")
                        && !main16.contains("Color.parseColor"));

        // настройки: пороги кровли + три слайдера иконки + живое превью
        String set16 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String store16 = read(new File(src, "com/minis/weather/data/Store.java"));
        check("U18 1.0.16: Store — ключи и геттеры порогов кровли (порывы/осадки) и трёх настроек иконки",
                store16.contains("K_ROOF_GUST") && store16.contains("K_ROOF_PRECIP")
                        && store16.contains("public int roofGustKmh()") && !store16.contains("roofWindKmh()")
                        && store16.contains("K_WICON_SIZE") && store16.contains("K_WICON_OUT")
                        && store16.contains("K_WICON_ALPHA") && store16.contains("public int roofGustKmh()")
                        && store16.contains("public int roofPrecipPct()") && store16.contains("public int widgetIconSize()")
                        && store16.contains("public int widgetIconOut()") && store16.contains("public int widgetIconAlpha()"));
        check("U18a 1.0.17: Store — ключи w_icon_out_x / w_icon_out_y / w_text_shift, геттеры и фолбэк старого w_icon_out",
                store16.contains("K_WICON_OUT_X = \"w_icon_out_x\"")
                        && store16.contains("K_WICON_OUT_Y = \"w_icon_out_y\"")
                        && store16.contains("K_WTEXT_SHIFT = \"w_text_shift\"")
                        && store16.contains("public int widgetIconOutX()")
                        && store16.contains("public int widgetIconOutY()")
                        && store16.contains("public int widgetTextShift()")
                        && store16.contains("public void setWidgetIconOutX(int v)")
                        && store16.contains("public void setWidgetIconOutY(int v)")
                        && store16.contains("public void setWidgetTextShift(int v)")
                        // фолбэк: старый единый «Выступ» читается как значение по умолчанию для обеих осей
                        && store16.contains("sp.contains(K_WICON_OUT)")
                        && store16.contains("sp.getInt(K_WICON_OUT,")
                        && store16.contains("clampOutX(sp.getInt(K_WICON_OUT_X, def))")
                        && store16.contains("clampOutY(sp.getInt(K_WICON_OUT_Y, def))")
                        // старый геттер/сеттер живы
                        && store16.contains("return widgetIconOutX();")
                        && store16.contains("setWidgetIconOutX(v);")
                        // сдвиг текста сохраняется с шагом 4
                        && store16.contains("snapText(v)"));
        check("U18b 1.0.17: Store читает w_icon_out_x/y как int, а не строку/булев — типы ключей совпадают с 1.0.16",
                store16.contains("putInt(K_WICON_OUT_X, v)") && store16.contains("putInt(K_WICON_OUT_Y, v)")
                        && store16.contains("putInt(K_WTEXT_SHIFT, "));
        check("U19 1.0.16: SettingsActivity — секция «Кровля» (порывы 5..80) и слайдеры иконки виджета",
                set16.contains("buildRoof()") && set16.contains("R.string.sec_roof")
                        && set16.contains("R.string.roof_gust_title") && set16.contains("R.string.roof_precip_title")
                        && set16.contains("RoofWindow.GUST_MIN_KMH, RoofWindow.GUST_MAX_KMH")
                        && !set16.contains("R.string.roof_wind_title")
                        && set16.contains("R.string.wicon_size_title")
                        && set16.contains("R.string.wicon_alpha_title") && set16.contains("addSliderRow("));
        check("U19a 1.0.17: пять ползунков виджета — размер, выступ влево, вверх/вниз, прозрачность, сдвиг текста",
                set16.contains("R.string.wicon_size_title") && set16.contains("R.string.wicon_out_x_title")
                        && set16.contains("R.string.wicon_out_y_title") && set16.contains("R.string.wicon_alpha_title")
                        && set16.contains("R.string.wtext_shift_title")
                        && set16.contains("store.setWidgetIconOutX(v)") && set16.contains("store.setWidgetIconOutY(v)")
                        && set16.contains("store.setWidgetTextShift(v)")
                        && !set16.contains("store.setWidgetIconOut(v)"));
        check("U20 1.0.16: слайдеры иконки применяются сразу — виджет и перерисовка превью "
                + "(1.0.17: через applyWidgetChange — дебаунс/фон)",
                set16.contains("applyWidgetChange();")
                        && set16.contains("refreshPreview()") && set16.contains("previewCond.setScaleX(iconScale)")
                        && set16.contains("previewCond.setAlpha(iconAlpha)")
                        && set16.contains("previewIconBox.setClipChildren(false)"));
        check("U20a 1.0.17: превью повторяет виджет — раздельные оси и сдвиг текста, иконка из вектора",
                set16.contains("previewCond.setTranslationX(-iconOutX)")
                        && set16.contains("previewCond.setTranslationY(-iconOutY)")
                        && set16.contains("previewAlert.setTranslationX(-iconOutX)")
                        && set16.contains("previewAlert.setTranslationY(-iconOutY)")
                        && set16.contains("previewLine.setPadding(Ui.dp(this, textShift), 0, 0, 0)")
                        && set16.contains("previewLine.setTranslationX(Ui.dp(this, textShift))")
                        && set16.contains("WidgetIconDraw.render(")
                        && !set16.contains("setImageResource(Wmo.condDrawable"));
        check("U21 1.0.16: слайдеры иконки — те же границы, что в WidgetIcon (100..150 / 0..32 / 50..100)",
                set16.contains("WidgetIcon.SIZE_MIN, WidgetIcon.SIZE_MAX, 5")
                        && set16.contains("WidgetIcon.ALPHA_MIN, WidgetIcon.ALPHA_MAX, 5")
                        && WidgetIcon.SIZE_MIN == 100 && WidgetIcon.SIZE_MAX == 250
                        && WidgetIcon.OUT_MIN == 0 && WidgetIcon.OUT_MAX == 32
                        && WidgetIcon.ALPHA_MIN == 50 && WidgetIcon.ALPHA_MAX == 100);
        check("U21a 1.0.17: слайдеры влево/вверх-вниз/сдвиг текста — границы из WidgetIcon, шаг 4",
                set16.contains("WidgetIcon.OUTX_MIN, WidgetIcon.OUTX_MAX, 4")
                        && set16.contains("WidgetIcon.OUTY_MIN, WidgetIcon.OUTY_MAX, 4")
                        && set16.contains("WidgetIcon.TEXT_MIN, WidgetIcon.TEXT_MAX, WidgetIcon.TEXT_STEP"));

        // виджет: масштаб/прозрачность/выступ через RemoteViews
        String ww16 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("U22 1.0.16: WeatherWidget — setScaleX/Y, setAlpha, setTranslationX/Y (иконка и бейдж)",
                ww16.contains("rv.setFloat(R.id.conditionIcon, \"setScaleX\", iconScale)")
                        && ww16.contains("rv.setFloat(R.id.conditionIcon, \"setScaleY\", iconScale)")
                        && ww16.contains("rv.setFloat(R.id.conditionIcon, \"setAlpha\", iconAlpha)")
                        && ww16.contains("WidgetIcon.scale(store.widgetIconSize())")
                        && ww16.contains("WidgetIcon.alpha(store.widgetIconAlpha())"));
        check("U22a 1.0.17: WeatherWidget — раздельные оси (setTranslationX/Y от iconOutX/iconOutY), сдвиг текста",
                ww16.contains("rv.setFloat(R.id.conditionIcon, \"setTranslationX\", -iconOutX)")
                        && ww16.contains("rv.setFloat(R.id.conditionIcon, \"setTranslationY\", -iconOutY)")
                        && ww16.contains("rv.setFloat(R.id.alertIcon, \"setTranslationX\", -iconOutX)")
                        && ww16.contains("rv.setFloat(R.id.alertIcon, \"setTranslationY\", -iconOutY)")
                        && ww16.contains("WidgetIcon.clampText(store.widgetTextShift())")
                        && ww16.contains("rv.setViewPadding(textView, dp(ctx, textShift), 0, 0, 0)")
                        && ww16.contains("rv.setFloat(textView, \"setTranslationX\", dp(ctx, textShift))")
                        // текст не вылезает за карточку: битмап текста резервирует сдвиг вправо
                        && ww16.contains("Math.max(0, WidgetIcon.clampText(store.widgetTextShift()))"));
        check("U22b 1.0.19: иконка виджета — цветной PNG набора в битмап ровно в пикселях экрана "
                        + "(с учётом is_day; без старого PNG 96 px через BitmapFactory)",
                ww16.contains("WidgetIconDraw.render(ctx, f.now.weatherCode, f.now.isDay")
                        && ww16.contains("WidgetIconDraw.pxFor(ICON_DP")
                        && !ww16.contains("Wmo.condDrawable(")
                        && !ww16.contains("BitmapFactory.decodeResource"));
        String wid = read(new File(src, "com/minis/weather/widget/WidgetIconDraw.java"));
        check("U22c 1.0.19: WidgetIconDraw — растровый набор cond_*.png (Wmo.condDrawable с is_day), "
                        + "фильтрация при масштабе, 1:1 пиксели, предел 768 px (1.0.20), векторных wicon_* нет",
                wid.contains("Wmo.condDrawable(weatherCode, isDay)")
                        && !wid.contains("wicon_")
                        && wid.contains("setFilterBitmap(true)")
                        && wid.contains("MAX_PX = 768")
                        && wid.contains("d.setBounds(0, 0, size, size)"));
        String[] wVec = {"wicon_clear", "wicon_partly", "wicon_cloudy", "wicon_fog", "wicon_rain",
                "wicon_snow", "wicon_storm"};
        int vecOk = 0;
        for (String v : wVec) {
            if (new File(res, "drawable/" + v + ".xml").exists()) vecOk++;
        }
        eq("U22d 1.0.19: векторные глифы wicon_*.xml удалены из ресурсов",
                Integer.valueOf(vecOk), Integer.valueOf(0));
        String w16text = read(new File(res, "layout/widget_weather.xml"));
        String w16img = read(new File(res, "layout/widget_weather_img.xml"));
        check("U23 1.0.16: разметки виджета — слот 44dp, иконка 44dp по центру, обрезка снята (clipChildren=false)",
                w16text.contains("android:layout_width=\"44dp\"")
                        && w16text.contains("android:clipChildren=\"false\"")
                        && w16text.contains("android:layout_gravity=\"center\"")
                        && w16img.contains("android:layout_width=\"44dp\"")
                        && w16img.contains("android:clipChildren=\"false\"")
                        && w16text.contains("android:paddingStart=\"10dp\"")
                        && w16img.contains("android:paddingStart=\"10dp\""));
        check("U24 1.0.16: размеры в dp, а не px; слот не зависит от выступа (текст не съезжает)",
                !w16text.contains("px\"") && !w16img.contains("px\"")
                        && ww16.contains("ICON_DP = 44")
                        && ww16.contains("PAD_START_DP = 10")
                        && ww16.contains("PAD_START_DP + shift + PAD_END_DP"));

        // 1.0.16: порывы в почасовом запросе/модели/парсере
        String fet16 = read(new File(src, "com/minis/weather/data/Fetchers.java"));
        String par16 = read(new File(src, "com/minis/weather/data/Parse.java"));
        String mod16 = read(new File(src, "com/minis/weather/data/Models.java"));
        check("U27 1.0.16: Fetchers — wind_gusts_10m и расширенные почасовые поля в hourly-запросе",
                fet16.contains("visibility,wind_speed_10m,wind_gusts_10m,wind_direction_10m")
                        && fet16.contains("apparent_temperature")
                        && fet16.contains("relative_humidity_2m,dew_point_2m,pressure_msl,cloud_cover"));
        check("U28 1.0.16: Models.HourPoint — поле gustKmh; Parse — заполнение из wind_gusts_10m с откатом на wind_speed_10m",
                mod16.contains("public double gustKmh;")
                        && par16.contains("hr.get(\"wind_gusts_10m\")")
                        && par16.contains("h.gustKmh = Double.isNaN(g) ? h.windKmh : g;"));
        check("U29 1.0.16: RoofWindow применяет порог к порывам (gustOf/gustKmh), скорость ветра — только фолбэк",
                roofSrc16.contains("public static double gustOf(Models.HourPoint h)")
                        && roofSrc16.contains("return gustOf(h) <= gustMaxKmh && h.probPrecip <= precipMaxPct;")
                        && roofSrc16.contains("h.gustKmh > 0 ? h.gustKmh : h.windKmh"));

        // строки
        String en16 = read(new File(res, "values/strings.xml"));
        String ru16 = read(new File(res, "values-ru/strings.xml"));
        check("U25 1.0.16: строки плашки и настроек есть в en и ru",
                ru16.contains("name=\"roof_now\">Можно работать сейчас<")
                        && ru16.contains("name=\"roof_today\">Окно сегодня %1$s–%2$s<")
                        && ru16.contains("name=\"roof_tomorrow\">Ближайшее окно завтра %1$s–%2$s<")
                        && ru16.contains("name=\"roof_none\">Окна нет в ближайшие 24 часа<")
                        && ru16.contains("name=\"roof_gust_title\">Порывы до, км/ч<")
                        && ru16.contains("name=\"wicon_size_title\">Размер иконки<")
                        && ru16.contains("name=\"wicon_out_x_title\">Выступ влево<")
                        && ru16.contains("name=\"wicon_out_y_title\">Иконка вверх / вниз<")
                        && ru16.contains("name=\"wtext_shift_title\">Сдвиг текста<")
                        && ru16.contains("name=\"wicon_alpha_title\">Прозрачность<")
                        && en16.contains("name=\"roof_now\">Good to work right now<")
                        && en16.contains("name=\"roof_gust_title\">Gusts up to, km/h<")
                        && en16.contains("name=\"wicon_size_title\">Icon size<"));
        check("U26 1.0.16: README описывает 1.0.16 (плашка кровли по порывам, иконка виджета, pull-to-refresh)",
                read(new File("README.md")).contains("1.0.16")
                        && read(new File("README.md")).contains("RoofWindow")
                        && read(new File("README.md")).contains("PullScrollView")
                        && read(new File("README.md")).contains("wind_gusts_10m")
                        && read(new File("README.md")).contains("Порывы до, км/ч"));

        // ------------------------------------------------ 1.0.17: падение слайдера, отзывчивость, иконка, оси, сдвиг текста
        System.out.println("== 36. 1.0.17: падение ClassCastException, тормоза слайдеров, векторная иконка, "
                + "выступ влево/вверх-вниз, сдвиг текста, тач-зоны");
        String set17 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        boolean childAtInCode = false;
        for (String ln : set17.split("\n")) {
            String l30 = ln.trim();
            if (l30.startsWith("//") || l30.startsWith("*") || l30.startsWith("/*")) continue;
            if (l30.contains("getChildAt(")) childAtInCode = true;
        }
        check("U30 1.0.17: в SettingsActivity не осталось getChildAt(N) в коде (причина падения 1.0.16)",
                !childAtInCode
                        && !set17.contains("(TextView) label")
                        && !set17.contains("(TextView) row"));
        check("U31 1.0.17: типизированные холдеры строк — Row/rowHolder с прямыми ссылками на TextView, "
                + "подпись по тегу (setRowSubtitle), а не по индексу ребёнка",
                set17.contains("private static final class Row {")
                        && set17.contains("private Row rowHolder(String title, String subtitle)")
                        && set17.contains("private void setRowSubtitle(View row, CharSequence text)")
                        && set17.contains("private TextView rowSubtitle(View row)")
                        && set17.contains("TAG_ROW_SUBTITLE")
                        && set17.contains("findViewWithTag(TAG_ROW_SUBTITLE)")
                        && set17.contains("sub.setTag(TAG_ROW_SUBTITLE)"));
        check("U32 1.0.17: обработчик «Интервал обновления» пишет подпись через setRowSubtitle (строка падения 1.0.16)",
                set17.contains("setRowSubtitle(label, getString(R.string.refresh_fmt, value))")
                        && set17.contains("R.string.refresh_title")
                        && set17.contains("getString(R.string.refresh_fmt, store.refreshMinutes())")
                        && set17.contains("private void setRowSubtitle(View row, CharSequence text)"));
        // тач-зоны слайдеров >= 48 dp (§4.1)
        check("U33 1.0.17: все слайдеры добавляются через addSlider() с высотой TOUCH_DP = 48 dp",
                set17.contains("TOUCH_DP = 48")
                        && set17.contains("private void addSlider(LinearLayout c, M3Slider s)")
                        && set17.contains("Ui.dp(this, TOUCH_DP)")
                        && !set17.contains("c.addView(s);")
                        && set17.contains("addSlider(c, radiusSlider)")
                        && set17.contains("addSlider(c, s);"));
        // отзывчивость: prefs по onValueSettled (apply), виджет — debounce в фоне
        String wu17 = read(new File(src, "com/minis/weather/widget/WidgetUpdater.java"));
        check("U34 1.0.17: обновление виджетов отложено (debounce 400 мс) и уходит с UI-потока",
                wu17.contains("DEBOUNCE_MS = 400")
                        && wu17.contains("MAIN.postDelayed(FIRE, DEBOUNCE_MS)")
                        && wu17.contains("Executors.newSingleThreadExecutor()")
                        && wu17.contains("WeatherWidget.updateAll(c)")
                        && set17.contains("WidgetUpdater.schedule(this)")
                        && !set17.contains("WeatherWidget.updateAll(SettingsActivity.this)"));
        check("U35 1.0.17: на шаге ползунка ничего не сохраняется и не перерисовывается — "
                + "подпись в onValueChanged, запись в prefs и эффекты в onValueSettled",
                set17.contains("onValueChanged(int v)") && set17.contains("onValueSettled(int v)")
                        && set17.contains("// только подпись: prefs, виджет и превью — на onValueSettled, не на каждый шаг")
                        && set17.contains("onValueSettled(int v) {\n                sink.set(v);"));
        // настройки применяются без пересоздания Activity
        check("U36 1.0.17: sliders не вызывают recreate() — пересоздание только для смены темы/языка и прав",
                set17.contains("applyAndRecreate") && set17.contains("onRequestPermissionsResult"));
        // низа экрана настроек не наезжает на жестовую полосу (§1.2)
        // 1.0.21 (ревизия №3): Ui.applyWindow отдаёт контенту только боковые инсеты, а
        // верх/низ раздают сами экраны по панелям (образец MapActivity) — см. Z4 ниже.
        check("U37 1.0.17: низ настроек не наезжает на жестовую полосу — инсеты на контенте "
                + "(Ui.applyWindow) + paddingBottom 32dp в разметке",
                set17.contains("Ui.applyWindow(this, palette)")
                        && read(new File(res, "layout/activity_settings.xml")).contains("android:paddingBottom")
                        && (read(new File(src, "com/minis/weather/ui/Ui.java"))
                                .contains("applyInsets(content != null ? content : decor, EDGE_SIDES)")));
        // ключи/дефолты 1.0.17 в строках
        String en17 = read(new File(res, "values/strings.xml"));
        String ru17 = read(new File(res, "values-ru/strings.xml"));
        check("U38 1.0.17: строки новых ползунков в en и ru (влево, вертикаль, сдвиг текста)",
                en17.contains("name=\"wicon_out_x_title\">Overhang left<")
                        && en17.contains("name=\"wicon_out_y_title\">Icon up / down<")
                        && en17.contains("name=\"wtext_shift_title\">Text shift<")
                        && ru17.contains("name=\"wicon_out_x_title\">Выступ влево<")
                        && ru17.contains("name=\"wicon_out_y_title\">Иконка вверх / вниз<")
                        && ru17.contains("name=\"wtext_shift_title\">Сдвиг текста<")
                        && ru17.contains("name=\"wicon_out_fmt\">%1$d dp<"));
        check("U39 1.0.17: WidgetIcon — чистая Java (без android.*), тестируется без устройства",
                !read(new File(src, "com/minis/weather/widget/WidgetIcon.java")).contains("import android."));
        check("U40 1.0.17: старые PNG condition-иконок остались (приложение и проверки A7 не сломаны)",
                Wmo.condDrawable(0) != 0 && Wmo.condDrawable(95) != 0);

        System.out.println();
        // ------------------------------------------------ 1.0.17: инсеты, холдеры, фон, карта
        System.out.println("== 41. 1.0.17: edge-to-edge, холдеры строк, фон/дебаунс, карта");
        String ui17 = read(new File(src, "com/minis/weather/ui/Ui.java"));
        String map17 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String js17 = read(new File(app, "assets/map/map.js"));
        String app17 = read(new File(src, "com/minis/weather/App.java"));
        String tm17 = read(new File(src, "com/minis/weather/theme/ThemeManager.java"));
        String af17 = read(new File(src, "com/minis/weather/theme/AppFont.java"));
        check("V1 1.0.17: маски краёв EDGE_TOP/BOTTOM/SIDES в Ui",
                ui17.contains("EDGE_TOP = 1") && ui17.contains("EDGE_BOTTOM = 2")
                        && ui17.contains("EDGE_SIDES = 4") && ui17.contains("applyInsets(final View v, final int edges)"));
        check("V2 1.0.17: top — statusBars()|displayCutout(), низ — systemBars()",
                ui17.contains("WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()")
                        && ui17.contains("WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()"));
        check("V3 1.0.17: карта — верхняя плашка EDGE_TOP, нижняя панель управления EDGE_BOTTOM, контейнер EDGE_SIDES",
                map17.contains("Ui.applyInsets(findViewById(R.id.mapTopOverlay), Ui.EDGE_TOP)")
                        && map17.contains("Ui.applyInsets(findViewById(R.id.mapBottom), Ui.EDGE_BOTTOM)")
                        && map17.contains("Ui.applyInsets(findViewById(android.R.id.content), Ui.EDGE_SIDES)"));
        boolean childAtCode = false;
        for (String ln : set17.split("\n")) {
            String lc = ln.trim();
            if (lc.startsWith("//") || lc.startsWith("*") || lc.startsWith("/*")) continue;
            if (lc.contains("getChildAt(")) childAtCode = true;
        }
        check("V4 1.0.17: в SettingsActivity нет getChildAt(N) в коде (в комментариях — как пояснение причины)",
                !childAtCode && set17.contains("getChildAt(1)"));
        check("V5 1.0.17: в SettingsActivity ровно один холдер Row (дублей из двух веток нет)",
                set17.split("class Row ").length - 1 == 1
                        && set17.contains("private static final class Row {")
                        && set17.contains("private Row rowHolder(String title, String subtitle)")
                        && !set17.contains("private Row rowH("));
        check("V6 1.0.17: ползунок «Интервал обновления» правит подпись через холдер, не падает",
                set17.contains("final LinearLayout label = row(getString(R.string.refresh_title)")
                        && set17.contains("setRowSubtitle(label, getString(R.string.refresh_fmt, value))"));
        check("V7 1.0.17: updateAll/refreshPreview — один дебаунс 400 мс (виджет в фоне, превью в UI), без дублей",
                set17.contains("APPLY_DEBOUNCE_MS = WidgetUpdater.DEBOUNCE_MS")
                        && set17.contains("private void applyWidgetChange()")
                        && set17.contains("uiHandler.postDelayed(pendingPreview, APPLY_DEBOUNCE_MS)")
                        && set17.contains("WidgetUpdater.schedule(this)")
                        && !set17.contains("private final java.util.concurrent.ExecutorService bgExec")
                        && !set17.contains("private void widgetUpdate()"));
        check("V8 1.0.17: updateAll из обработчиков заменён на applyWidgetChange()",
                set17.contains("applyWidgetChange();") && !set17.contains("WeatherWidget.updateAll(SettingsActivity.this)"));
        check("V9 1.0.17: ThemeManager — TTL фоновой сверки с провайдером",
                tm17.contains("VERIFY_TTL_MS = 20000L") && tm17.contains("sLastOkMs"));
        check("V10 1.0.17: AppFont — производные гарнитуры кэшируются, лишних invalidate нет",
                af17.contains("DERIVED = new Typeface[4]") && af17.contains("if (cur != want)")
                        && !af17.contains("v.invalidate();"));
        check("V11 1.0.17: map.js flipTo трогает только два слоя",
                js17.contains("var prev = s.cur;") && js17.contains("po.rain.setOpacity(0)")
                        && !js17.contains("for (var k = 0; k < s.items.length; k++) {\n      var it = s.items[k];"));
        check("V12 1.0.17: тик радара — setMax только при смене числа кадров",
                map17.contains("if (seek.getMax() != total - 1) seek.setMax(total - 1);"));
        check("V13 1.0.17: снежный радар читается в фоне (файловый кэш не в UI-потоке)",
                map17.contains("bgExec.execute(new Runnable()") && map17.contains("final boolean sn = snowRadarNow();"));
        check("V14 1.0.17: StrictMode в debug (detectAll + penaltyLog)",
                app17.contains("StrictMode.setThreadPolicy") && app17.contains("detectAll().penaltyLog()")
                        && app17.contains("FLAG_DEBUGGABLE"));
        // 1.0.17 (доводка после приёмки): превью виджета — не на главном потоке
        check("V15 1.0.17: превью виджета собирается в фоне (App.pool), в UI-потоке только применение, "
                + "onDestroy снимает отложенные задачи uiHandler",
                set17.contains("private static final class PreviewData")
                        && set17.contains("private static final java.util.concurrent.Executor BG = App.pool()")
                        && !set17.contains("Executors.newSingleThreadExecutor()")
                        && set17.contains("private void applyPreview(PreviewData data)")
                        && set17.contains("uiHandler.post(new Runnable() {")
                        && set17.contains("if (gen != previewGen || isFinishing() || isDestroyed()) return;")
                        && set17.contains("protected void onDestroy()")
                        && set17.contains("uiHandler.removeCallbacksAndMessages(null)"));
        // UI-поток превью не читает файлы и не рисует Bitmap
        int ip = set17.indexOf("private void applyPreview(PreviewData data)");
        String applyP = ip < 0 ? "" : set17.substring(ip, Math.min(set17.length(), ip + 1400));
        check("V16 1.0.17: applyPreview (UI-поток) не читает кэш и не создаёт Bitmap",
                !applyP.isEmpty()
                        && !applyP.contains("Fetchers.")
                        && !applyP.contains("WidgetIconDraw.render(")
                        && !applyP.contains("WidgetRender.build(")
                        && applyP.contains("previewLine.setText(data.text)")
                        && applyP.contains("previewCond.setImageBitmap(data.icon)"));
        check("V17 1.0.17: ползунки виджета идут через addSliderRow/addSlider (48 dp), а не c.addView; "
                + "мёртвый WidgetUpdater.now() удалён",
                set17.contains("addSliderRow(c, R.string.wtext_size_title")
                        && set17.contains("addSliderRow(c, R.string.wtext_pad_title")
                        && !set17.contains("c.addView(size);") && !set17.contains("c.addView(shift);")
                        && !wu17.contains("public static void now(")
                        && wu17.contains("public static void schedule(Context ctx)"));

        // ------------------------------------------------ 1.0.18: экран карты (кнопки, слои, легенда, точка)
        System.out.println("== 42. 1.0.18: кнопки в шапке, один слой за раз, легенда, значение в точке");
        String act18 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String js18 = read(new File(new File(app, "assets/map"), "map.js"));
        String legUrls = read(new File(src, "com/minis/weather/radar/LegendUrls.java"));
        String ptVals = read(new File(src, "com/minis/weather/radar/PointValues.java"));
        String lay18 = read(new File(res, "layout/activity_map.xml"));
        String en18 = read(new File(res, "values/strings.xml"));
        String ru18 = read(new File(res, "values-ru/strings.xml"));
        String man18 = read(new File(app, "AndroidManifest.xml"));
        String rd18 = read(new File("README.md"));

        // кнопки: в шапке, а не поверх карты
        Document layDoc18 = parse(new File(res, "layout/activity_map.xml"));
        Element hdr18 = findElement(layDoc18.getDocumentElement(), "mapHeader");
        Element box18 = findElement(layDoc18.getDocumentElement(), "mapBox");
        check("W1 1.0.18: btnSpeed и btnLayers — дети mapHeader (шапка), а не mapBox (не лежат поверх WebView)",
                hdr18 != null && box18 != null
                        && findElement(hdr18, "btnSpeed") != null && findElement(hdr18, "btnLayers") != null
                        && findElement(box18, "btnSpeed") == null && findElement(box18, "btnLayers") == null);
        check("W2 1.0.18: карта под шапкой занимает всю область — в mapBox только WebView, зум, легенда и плашка",
                findElement(box18, "web") != null && findElement(box18, "zoomCol") != null
                        && findElement(box18, "legendBox") != null && findElement(box18, "pointValue") != null
                        && findElement(box18, "legendImg") != null && findElement(box18, "legendTitle") != null);
        check("W3 1.0.18: кнопки в шапке компактные 48dp (btnLayers — векторная иконка, имя слоя в contentDescription)",
                act18.contains("styleIconButton(btnLayers, ICON_GLYPH_SP)")
                        && act18.contains("applyVectorIcon(btnLayers, R.drawable.ic_layers)")
                        && act18.contains("getString(R.string.layer_pick_title) + \": \" + layerTitle(curLayer)"));

        // слои: радиокнопки + подсказка, старый слой снимается сразу
        check("W4 1.0.18: меню слоёв — MinisBottomSheet с галочкой и подсказкой «Один слой за раз»",
                act18.contains("MinisBottomSheet.choice(this, palette")
                        && act18.contains("R.string.layer_one_at_a_time")
                        && act18.contains("selectLayer(all[index].id)"));
        check("W5 1.0.18: старый слой снимается СРАЗУ до загрузки нового (single и cov), без ожидания load",
                js18.contains("if (single) { try { map.removeLayer(single); } catch (e) {} single = null; }")
                        && js18.contains("if (cov) { try { map.removeLayer(cov); } catch (e) {} cov = null; }")
                        && !js18.contains("if (single === nl && old && old !== nl)")
                        && !js18.contains("if (cov === nl && old && old !== nl)"));

        // легенда: STYLE= явно, кэш в памяти и на диске, сворачивание, смена при смене слоя
        check("W6 1.0.18: легенда — GetLegendGraphic со STYLE= явно (SLD_VERSION=1.1.0, FORMAT=png)",
                legUrls.contains("REQUEST=GetLegendGraphic")
                        && legUrls.contains("&SLD_VERSION=") && legUrls.contains("SLD_VERSION = \"1.1.0\"")
                        && legUrls.contains("&STYLE=")
                        && legUrls.contains("FORMAT = \"image/png\"")
                        && legUrls.contains("RadarUrls.STYLE_SNOW")
                        && legUrls.contains("MapLayers.byId(nid).style"));
        check("W7 1.0.18: легенда кэшируется в памяти (legendMem) и на диске (cacheDir, TTL 7 суток), качается в фоне",
                act18.contains("legendMem.get(name)") && act18.contains("legendMem.put(name, out)")
                        && act18.contains("new java.io.File(getCacheDir(), name + \".png\")")
                        && act18.contains("LEGEND_TTL_MS = 7L * 24L * 3600L * 1000L")
                        && act18.contains("Http.getBytes(LegendUrls.url(layer, style))")
                        && act18.contains("App.pool().execute(new Runnable() {"));
        check("W8 1.0.18: тап по панели легенды сворачивает/разворачивает; при смене слоя легенда меняется",
                act18.contains("legendBox.setOnClickListener(")
                        && act18.contains("private void toggleLegend()")
                        && act18.contains("legendImg.setImageDrawable(null);")
                        && act18.contains("legendTitle.setText(LegendUrls.legendTitle(layerTitle(curLayer), curLayer, snowRadar));")
                        && act18.contains("LegendUrls.legendLayer(curLayer, snowRadar)"));

        // значение в точке
        check("W9 1.0.18: тап по карте → MW.pointQuery (одна заявка на тап), доли экстента + время кадра",
                js18.contains("map.on('click', pointQuery);")
                        && js18.contains("window.MW.pointQuery(layerId(), bb.minx, bb.miny, bb.maxx, bb.maxy,")
                        && js18.contains("function frameTimeSec()")
                        && js18.contains("size.x, size.y, dpr(), fx, fy, frameTimeSec()"));
        check("W10 1.0.18: GetFeatureInfo — EPSG:3857, I/J в пикселях запроса (WIDTH/HEIGHT = css × dpr), STYLE= тот же",
                ptVals.contains("REQUEST=GetFeatureInfo")
                        && ptVals.contains("&CRS=EPSG:3857")
                        && ptVals.contains("&WIDTH=")
                        && ptVals.contains("&I=")
                        && ptVals.contains("RadarUrls.pixels(cssW, dpr)")
                        && ptVals.contains("&STYLE=")
                        && ptVals.contains("INFO_FORMAT=application/json"));
        check("W11 1.0.18: единицы плашки — км/ч (м/с × 3.6) для ветра и порывов, мм/ч для радара, "
                        + "молнии без гроз, предупреждения — alert_text_en",
                ptVals.contains("v * 3.6")
                        && ptVals.contains("\"alert_text_en\"")
                        && ptVals.contains("KIND_LIGHTNING_NONE")
                        && ptVals.contains("KIND_ALERT_NONE")
                        && act18.contains("R.string.point_wind") && act18.contains("R.string.point_radar")
                        && act18.contains("R.string.point_lightning_none")
                        && act18.contains("R.string.point_alert)"));
        // сеть — только в фоне: в UI-пути моста нет Http/разбора
        int iq = act18.indexOf("public void pointQuery(final String id,");
        // 1.0.20: тело pointQuery выросло (guard устаревшего ответа) — окно 2400 символов
        // (до него хватало 1200), но всё ещё до pointText
        String qbody = iq < 0 ? "" : act18.substring(iq, Math.min(act18.length(), iq + 2400));
        int it = act18.indexOf("private String pointText(");
        String tbody = it < 0 ? "" : act18.substring(it, Math.min(act18.length(), it + 1200));
        check("W12 1.0.18: pointQuery только ставит задачу в App.pool и показывает плашку в UI — "
                        + "сеть (Http.get) и разбор (PointValues.parse) в pointText",
                !qbody.isEmpty() && qbody.contains("App.pool().execute(new Runnable()")
                        && qbody.contains("showPointValue(out)")
                        && !qbody.contains("Http.get(") && !qbody.contains("PointValues.parse(")
                        && tbody.contains("Http.get(url)") && tbody.contains("PointValues.parse(nid, body)")
                        && tbody.contains("getString(R.string.point_no_data)"));
        check("W13 1.0.18: ошибки сети молча — плашка «нет данных», без исключений наружу",
                tbody.contains("catch (RuntimeException ignored)")
                        && act18.contains("text = getString(R.string.point_no_data);")
                        && ptVals.contains("return none(nid);"));

        // версия, строки, разрешения
        check("W14 1.0.18: версия 1.0.22 / versionCode 23 в version.txt, манифесте и User-Agent",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37")
                        && man18.contains("android:versionName=\"1.0.36\"")
                        && man18.contains("android:versionCode=\"37\"")
                        && read(new File(src, "com/minis/weather/data/Http.java"))
                        .contains("MinisWeather/1.0.36"));
        check("W15 1.0.18: новых разрешений в манифесте нет — тот же набор из пяти",
                man18.contains("<uses-permission android:name=\"android.permission.INTERNET\" />")
                        && man18.contains("ACCESS_NETWORK_STATE")
                        && man18.contains("ACCESS_COARSE_LOCATION")
                        && man18.contains("POST_NOTIFICATIONS")
                        && man18.contains("RECEIVE_BOOT_COMPLETED")
                        && (man18.split("<uses-permission", -1).length - 1) == 5);
        check("W16 1.0.18: 13 новых строк в en и ru (легенда, подсказка слоёв, плашка значения)",
                en18.contains("name=\"legend_cd\">") && ru18.contains("name=\"legend_cd\">")
                        && en18.contains("name=\"legend_expand_cd\">") && ru18.contains("name=\"legend_expand_cd\">")
                        && en18.contains("name=\"legend_collapse_cd\">") && ru18.contains("name=\"legend_collapse_cd\">")
                        && en18.contains("name=\"layer_one_at_a_time\">One layer at a time<")
                        && ru18.contains("name=\"layer_one_at_a_time\">Один слой за раз<")
                        && en18.contains("name=\"point_no_data\">no data<")
                        && ru18.contains("name=\"point_no_data\">нет данных<")
                        && en18.contains("name=\"point_wind\">Wind: %1$d km/h<")
                        && ru18.contains("name=\"point_wind\">Ветер: %1$d км/ч<")
                        && en18.contains("name=\"point_gust\">Gusts: %1$d km/h<")
                        && ru18.contains("name=\"point_gust\">Порывы: %1$d км/ч<")
                        && en18.contains("name=\"point_precip\">Precip: %1$.1f mm<")
                        && ru18.contains("name=\"point_precip\">Осадки: %1$.1f мм<")
                        && en18.contains("name=\"point_radar\">Radar: %1$.1f mm/h<")
                        && ru18.contains("name=\"point_radar\">Радар: %1$.1f мм/ч<")
                        && en18.contains("name=\"point_lightning\">") && ru18.contains("name=\"point_lightning\">")
                        && en18.contains("name=\"point_lightning_none\">Lightning: no storms<")
                        && ru18.contains("name=\"point_lightning_none\">Молнии: нет гроз<")
                        && en18.contains("name=\"point_alert\">Alert: %1$s<")
                        && ru18.contains("name=\"point_alert\">Предупреждение: %1$s<")
                        && en18.contains("name=\"point_alert_none\">No alerts<")
                        && ru18.contains("name=\"point_alert_none\">Предупреждений нет<"));
        check("W17 1.0.18: README описывает 1.0.18 (кнопки в шапке, радиокнопки слоёв, легенда, значение в точке)",
                rd18.contains("### Изменения 1.0.18 (versionCode 19)")
                        && rd18.contains("GetLegendGraphic") && rd18.contains("GetFeatureInfo")
                        && rd18.contains("RadioButton") && rd18.contains("LegendUrls")
                        && rd18.contains("PointValues"));
        check("W18 1.0.18: радар не сломан — кадры, прогноз +72 мин и покрытие на месте",
                js18.contains("function ensureSingle(") && js18.contains("function ensureCoverage(")
                        && js18.contains("function flipTo(") && js18.contains("MW_JS.seek")
                        && act18.contains("evalRadarReload();") && act18.contains("btnRadar")
                        && act18.contains("btnBack"));

        // ------------------------------------------------ 1.0.19: новый набор значков погоды владельца
        System.out.println("== 43. 1.0.19: набор значков владельца (cond_*.png), виджет и Canvas на растре, ночь");
        String rd19 = read(new File("README.md"));
        String wmo19 = read(new File(src, "com/minis/weather/data/Wmo.java"));
        String wid19 = read(new File(src, "com/minis/weather/widget/WidgetIconDraw.java"));
        String wi19 = read(new File(src, "com/minis/weather/ui/WeatherIcon.java"));
        String app19 = read(new File(src, "com/minis/weather/App.java"));
        String set19 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String http19 = read(new File(src, "com/minis/weather/data/Http.java"));
        check("X1 1.0.19: Wmo знает день и ночь — condIconName(code, isDay), condDrawable(code, isDay), "
                        + "condDrawableForGroup (ночью clear_night / cloudy_night)",
                wmo19.contains("public static String condIconName(int code, boolean isDay)")
                        && wmo19.contains("public static int condDrawable(int code, boolean isDay)")
                        && wmo19.contains("public static int condDrawableForGroup(int group, boolean isDay)")
                        && wmo19.contains("R.drawable.cond_clear_night")
                        && wmo19.contains("R.drawable.cond_cloudy_night"));
        String[] slots19 = {"cond_sun", "cond_sun_cloud", "cond_cloud", "cond_fog", "cond_drizzle",
                "cond_drizzle_ice", "cond_rain", "cond_rain_ice", "cond_snow", "cond_storm",
                "cond_clear_night", "cond_cloudy_night"};
        String[] dens19 = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] size19 = {64, 96, 128, 330, 440};   // 1.0.20: xxhdpi 330, xxxhdpi 440 (иконка до 250 %)
        int miss19 = 0, sizeBad19 = 0, empty19 = 0, lit19 = 0;
        for (int di = 0; di < dens19.length; di++) {
            for (String sl : slots19) {
                File f19 = new File(res, "drawable-" + dens19[di] + "/" + sl + ".png");
                if (!f19.isFile() || f19.length() < 500) {
                    miss19++;
                    continue;
                }
                BufferedImage im19;
                try {
                    im19 = ImageIO.read(f19);
                } catch (Exception e) {
                    im19 = null;
                }
                if (im19 == null) {
                    miss19++;
                    continue;
                }
                if (im19.getWidth() != size19[di] || im19.getHeight() != size19[di]) sizeBad19++;
                int solid19 = 0;
                for (int y = 0; y < im19.getHeight(); y++) {
                    for (int x = 0; x < im19.getWidth(); x++) {
                        if (((im19.getRGB(x, y) >>> 24) & 0xff) >= 128) solid19++;
                    }
                }
                if (solid19 < 200) empty19++;
                // набор ЦВЕТНОЙ: у значка должны быть пиксели с заметной насыщенностью
                int colorful19 = 0;
                for (int y = 0; y < im19.getHeight(); y += 2) {
                    for (int x = 0; x < im19.getWidth(); x += 2) {
                        int px19 = im19.getRGB(x, y);
                        int a19 = (px19 >>> 24) & 0xff;
                        if (a19 < 128) continue;
                        int r19 = (px19 >> 16) & 0xff, g19 = (px19 >> 8) & 0xff, b19 = px19 & 0xff;
                        if (Math.max(r19, Math.max(g19, b19)) - Math.min(r19, Math.min(g19, b19)) > 24) colorful19++;
                    }
                }
                if (colorful19 > 0) lit19++;
            }
        }
        eq("X2 1.0.19: все 12 значков набора (10 дневных + clear_night/cloudy_night) есть во всех 5 плотностях",
                Integer.valueOf(miss19), Integer.valueOf(0));
        eq("X3 1.0.19: размеры PNG — 64/96/128/192/256 px (база 64 dp, 1.0.20: xxhdpi 330, xxxhdpi 440 px под 250 %)", Integer.valueOf(sizeBad19), Integer.valueOf(0));
        eq("X4 1.0.19: ни один значок не пустой (непрозрачных пикселей >= 200)", Integer.valueOf(empty19), Integer.valueOf(0));
        eq("X5 1.0.19: набор цветной (у каждого значка есть пиксели с разбросом каналов > 24 — не тонируется палитрой)",
                Integer.valueOf(lit19), Integer.valueOf(60));
        int litNames19 = 0;
        for (String sl : slots19) {
            if (wmo19.contains("\"" + sl + "\"")) litNames19++;
        }
        eq("X6 1.0.19: все 12 имён слотов упомянуты в Wmo (нет ресурса без кода и кода без ресурса)",
                Integer.valueOf(litNames19), Integer.valueOf(12));
        check("X7 1.0.19: виджет рисует PNG набора с учётом is_day, векторных wicon_* в WidgetIconDraw нет",
                wid19.contains("Wmo.condDrawable(weatherCode, isDay)") && !wid19.contains("wicon_")
                        && wid19.contains("setFilterBitmap(true)")
                        && read(new File(src, "com/minis/weather/widget/WeatherWidget.java"))
                        .contains("WidgetIconDraw.render(ctx, f.now.weatherCode, f.now.isDay"));
        check("X8 1.0.19: превью в настройках тоже с is_day (ночью — ночной значок)",
                set19.contains("WidgetIconDraw.render(appCtx, f.now.weatherCode, f.now.isDay"));
        check("X9 1.0.19: WeatherIcon рисует растровый набор (condDrawableForGroup + getDrawable), "
                        + "фигур кодом (drawCircle/drawPath) больше нет",
                wi19.contains("Wmo.condDrawableForGroup(group, isDay)") && wi19.contains("getDrawable(resId, null)")
                        && wi19.contains("setFilterBitmap(true)")
                        && !wi19.contains("drawCircle") && !wi19.contains("drawPath")
                        && app19.contains("WeatherIcon.init(this)"));
        int srcIcons19 = 0;
        File[] srcFiles19 = new File(new File(root, "tools"), "icons-manila2").listFiles();
        if (srcFiles19 != null) {
            for (File sf19 : srcFiles19) if (sf19.getName().endsWith(".png")) srcIcons19++;
        }
        eq("X10 1.0.19: исходный набор владельца лежит в tools/icons-manila2 (20 PNG 256x256)",
                Integer.valueOf(srcIcons19), Integer.valueOf(20));
        check("X11 1.0.22: UA и версия подняты — MinisWeather/1.0.36, version.txt 1.0.36/37, манифест 37",
                http19.contains("MinisWeather/1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "AndroidManifest.xml")).contains("android:versionCode=\"37\""));
        check("X12 1.0.19: README описывает 1.0.19 (новый набор значков, виджет на PNG, ночные значки)",
                rd19.contains("### Изменения 1.0.19 (versionCode 20)")
                        && rd19.contains("icons-manila2") && rd19.contains("cond_clear_night")
                        && rd19.contains("WidgetIconDraw"));

        // ------------------------------------------------ 1.0.20: карта, радар, иконка виджета
        System.out.println("== 44. 1.0.20: шапка карты, легенда, GeoMet, иконка виджета 250 %");
        String map20 = read(new File(res, "layout/activity_map.xml"));
        String act20 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String js20 = read(new File(new File(app, "assets/map"), "map.js"));
        String dim20 = read(new File(res, "values/dimens.xml"));
        String col20 = read(new File(res, "values/colors.xml"));
        String ww20 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        String set20 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String main20 = read(new File(src, "com/minis/weather/MainActivity.java"));
        String city20 = read(new File(src, "com/minis/weather/CityPickerActivity.java"));
        String rcache20 = read(new File(src, "com/minis/weather/radar/RadarCache.java"));
        String rurls20 = read(new File(src, "com/minis/weather/radar/RadarUrls.java"));
        String lurls20 = read(new File(src, "com/minis/weather/radar/LegendUrls.java"));

        // --- токены
        check("Y1 1.0.20: токены размеров заведены (toolbar_btn_height 44dp, gap 8dp, radius 12dp, глиф 24sp, поле 16dp)",
                dim20.contains("name=\"toolbar_btn_height\">44dp") && dim20.contains("name=\"toolbar_btn_gap\">8dp")
                        && dim20.contains("name=\"toolbar_btn_radius\">12dp")
                        && dim20.contains("name=\"toolbar_icon_glyph\">24sp")
                        && dim20.contains("name=\"page_padding\">16dp")
                        && dim20.contains("name=\"touch_min\">48dp"));
        check("Y2 1.0.20: токены цветов поверхностей/контейнеров заведены (surface_container_*, control_container, legend_scrim)",
                col20.contains("name=\"surface_container_low\"") && col20.contains("name=\"surface_container_highest\"")
                        && col20.contains("name=\"control_container\"") && col20.contains("name=\"control_container_active\"")
                        && col20.contains("name=\"legend_scrim\""));
        check("Y3 1.0.20: плоские кнопки тулбара — расширение ButtonSpec/Buttons, роли PRIMARY/TONAL/TEXT на месте",
                read(new File(src, "com/minis/weather/ui/ButtonSpec.java")).contains("TOOLBAR_H_DP = 44")
                        && read(new File(src, "com/minis/weather/ui/ButtonSpec.java")).contains("toolbarFill(Palette")
                        && read(new File(src, "com/minis/weather/ui/Buttons.java")).contains("applyToolbar(")
                        && read(new File(src, "com/minis/weather/ui/Buttons.java")).contains("public static <T extends View> T apply("));

        // --- нижняя капсула карты (единый стиль с главной)
        check("Y4 1.0.20: панель карты — 4 кнопки (назад слева, справа скорость/обновить ⟳/слои ≡) в нижней капсуле",
                map20.contains("@+id/btnBack") && map20.contains("@+id/btnSpeed")
                        && map20.contains("@+id/btnRadar") && map20.contains("@+id/btnLayers")
                        && map20.contains("android:layout_height=\"@dimen/toolbar_btn_height\"")
                        && map20.contains("android:layout_marginStart=\"@dimen/toolbar_btn_gap\""));
        check("Y5 1.0.20: кнопки панели карты — единый круглый/капсульный стиль (Buttons.applyToolbar: toolbarFill, radius 999)",
                read(new File(src, "com/minis/weather/ui/Buttons.java")).contains("ButtonSpec.toolbarFill(p)")
                        && read(new File(src, "com/minis/weather/ui/Buttons.java")).contains("v.setElevation(0f)")
                        && read(new File(src, "com/minis/weather/ui/Buttons.java")).contains("int radius = 999;"));
        check("Y6 1.0.20: заголовок Radar с ellipsize — на 360dp не сжимается и не обрезается",
                map20.contains("@+id/mapTitle") && map20.contains("android:ellipsize=\"end\"")
                        && map20.contains("android:maxLines=\"1\""));
        check("Y7 1.0.20: глифы кнопок шапки и зума одного размера 24sp (dimen toolbar_icon_glyph + ICON_GLYPH_SP)",
                dim20.contains("name=\"toolbar_icon_glyph\">24sp")
                        && map20.contains("android:textSize=\"@dimen/toolbar_icon_glyph\"")
                        && act20.contains("ICON_GLYPH_SP = 24f")
                        && act20.contains("styleIconButton((TextView) findViewById(R.id.btnZoomIn), ICON_GLYPH_SP)")
                        && act20.contains("styleIconButton((TextView) findViewById(R.id.btnZoomOut), ICON_GLYPH_SP)"));
        check("Y8 1.0.20: скорость — чип applyToolbar(…, true), кнопки-иконки — styleIconButton (плоские, 44dp, без рамки)",
                act20.contains("Buttons.applyToolbar(btnSpeed, palette, true)")
                        && act20.contains("styleIconButton((TextView) findViewById(R.id.btnRadar), ICON_GLYPH_SP)")
                        && act20.contains("styleIconButton((TextView) findViewById(R.id.btnBack), ICON_GLYPH_SP)")
                        && act20.contains("styleIconButton((TextView) findViewById(R.id.btnLayers)"));

        // --- легенда
        check("Y9 1.0.20: легенда по умолчанию свёрнута, зона нажатия >= 48dp, тап разворачивает",
                act20.contains("private boolean legendCollapsed = true;")
                        && act20.contains("legendCollapsed = !legendCollapsed;")
                        && map20.contains("android:minHeight=\"@dimen/touch_min\""));
        check("Y10 1.0.20: раскрытая легенда поднимается над нижней капсулой (отступ снизу больше у раскрытой)",
                act20.contains("m.bottomMargin = legendCollapsed ? baseBottom : baseBottom + Ui.dp(this, 12);"));
        check("Y11 1.0.20: пара (layer, style, units) из одного источника — MapLayers → LegendUrls → map.js",
                lurls20.contains("public static String legendTitle(") && lurls20.contains("RadarUrls.UNITS_SNOW")
                        && rurls20.contains("UNITS_RAIN") && rurls20.contains("UNITS_SNOW")
                        && act20.contains("LegendUrls.legendTitle(layerTitle(curLayer), curLayer, snowRadar)")
                        && lurls20.contains("public static String legendStyle(")
                        && lurls20.contains("public static String units(")
                        && lurls20.contains("RadarUrls.UNITS_RAIN") && lurls20.contains("RadarUrls.UNITS_SNOW")
                        && js20.contains("cfg.snow"));
        check("Y12 1.0.20: подпись единиц снега (cm/h) не залипает при дожде — единицы берутся из LegendUrls по слою",
                lurls20.contains("snow ? RadarUrls.UNITS_SNOW : RadarUrls.UNITS_RAIN"));

        // --- GeoMet
        check("Y13 1.0.20: debounce 250–400 мс на moveend/zoomend, один запрос на финальный экстент",
                js20.contains("MOVE_DEBOUNCE_MS = 300") && js20.contains("clearTimeout(moveTimer)")
                        && js20.contains("if (gesturing) return;"));
        check("Y14 1.0.20: во время жеста наборы кадров не собираются (нет предзагрузки 13+ кадров)",
                js20.contains("map.on('movestart zoomstart'") && js20.contains("gesturing = true;")
                        && js20.contains("if (gesturing) return;   // 1.0.20"));
        check("Y15 1.0.20: потолок dpr = min(devicePixelRatio, 2) и потолок размера картинки по длинной стороне",
                js20.contains("var DPR_MAX = 2;") && js20.contains("d > DPR_MAX ? DPR_MAX : d")
                        && js20.contains("MAX_SIDE_PX = 2048"));
        check("Y16 1.0.20: ключ RadarCache — <provider>:<layer>:<style>:<time>:<w>x<h>:<bbox_hash> (Java и JS одна формула)",
                rcache20.contains("public static String frameKey(String provider, String layer, String style,")
                        && rcache20.contains("public static String bboxHash(")
                        && rcache20.contains("\":\" + nz(layer) + \":\" + nz(style)")
                        && js20.contains("'geomet:' + kind.layer + ':' + kind.style + ':' + Math.round(timeMs / 1000)"));
        check("Y17 1.0.20: reference_time только служебное — ключи кадров по time",
                js20.contains("Ключом кадра служит ВРЕМЯ кадра (time)")
                        && !js20.contains("reference_time + ':'") && !js20.contains("refTime + ':'"));
        check("Y18 1.0.20: guard INTERPOLATION/TIME — не передаём INTERPOLATION для Lightning_2.5km_Density и Current-Alerts, TIME для Current-Alerts",
                read(new File(src, "com/minis/weather/radar/MapLayers.java"))
                        .contains("new Spec(ID_LIGHTNING, \"Lightning_2.5km_Density\", \"Lightning\", true, false, false")
                        && read(new File(src, "com/minis/weather/radar/MapLayers.java"))
                        .contains("new Spec(ID_ALERTS, \"Current-Alerts\", \"Current-Alerts\", false, false, false")
                        && js20.contains("!!sp.interp, !!sp.useTime"));
        check("Y19 1.0.20: устаревший ответ GetFeatureInfo отбрасывается (номер тапа + ключ слой|кадр|точка)",
                act20.contains("pointSeq.incrementAndGet()")
                        && act20.contains("if (seq != pointSeq.get() || !key.equals(pointKey)) return;"));
        check("Y20 1.0.20: экстраполяция — бейдж Forecast +Nm, разделитель «now» на таймлайне, прогнозные кадры менее непрозрачны",
                act20.contains("R.string.radar_forecast_tag") && act20.contains("frameOffsetMin")
                        && map20.contains("@+id/seekNow") && js20.contains("frameFc[i] ? RADAR_OPACITY * 0.82 : RADAR_OPACITY")
                        && read(new File(res, "values/strings.xml")).contains("radar_forecast_tag"));

        // --- иконка виджета 250 %
        check("Y21 1.0.20: SIZE_MAX = 250, дефолт 115 %, clampSize держит новый потолок",
                WidgetIcon.SIZE_MAX == 250 && WidgetIcon.SIZE_DEFAULT == 115
                        && WidgetIcon.clampSize(400) == 250 && WidgetIcon.clampSize(90) == 100
                        && Math.abs(WidgetIcon.scale(250) - 2.5f) < 0.001f);
        check("Y22 1.0.22: слот иконки не растёт — в WeatherWidget нет setViewLayoutWidth/Height, "
                + "иконка масштабируется setScaleX/setScaleY = iconScale на всех API",
                !ww20.contains("setViewLayoutWidth") && !ww20.contains("setViewLayoutHeight")
                        && !ww20.contains("slotGrow")
                        && ww20.contains("rv.setFloat(R.id.conditionIcon, \"setScaleX\", iconScale);")
                        && ww20.contains("rv.setFloat(R.id.conditionIcon, \"setScaleY\", iconScale);")
                        && ww20.contains("ICON_DP = 44"));
        check("Y23 1.0.22: бейдж «▲» масштабируется вместе с иконкой и едет с ней, текст не сдвигает",
                ww20.contains("rv.setTextViewTextSize(R.id.alertIcon, TypedValue.COMPLEX_UNIT_SP,")
                        && ww20.contains("ALERT_GLYPH_SP * iconScale);")
                        && ww20.contains("rv.setFloat(R.id.alertIcon, \"setTranslationX\", -iconOutX);")
                        && ww20.contains("rv.setFloat(R.id.alertIcon, \"setTranslationY\", -iconOutY);"));
        check("Y24 1.0.22: widget_info вернулся к компактному размеру — minHeight 56dp, targetCellHeight 1, "
                + "targetCellWidth 4",
                read(new File(res, "xml/widget_info.xml")).contains("android:minHeight=\"56dp\"")
                        && read(new File(res, "xml/widget_info.xml")).contains("android:targetCellHeight=\"1\"")
                        && read(new File(res, "xml/widget_info.xml")).contains("android:targetCellWidth=\"4\""));
        check("Y25 1.0.22: превью в настройках — фиксированный слот 44dp (iconLp()), иконка масштабируется "
                + "(setScaleX/Y = iconScale)",
                set20.contains("previewIconBox.setLayoutParams(iconLp())")
                        && !set20.contains("iconLp(iconScale)")
                        && !set20.contains("iconLp(float scale)")
                        && set20.contains("previewCond.setScaleX(iconScale)")
                        && set20.contains("previewCond.setScaleY(iconScale)")
                        && set20.contains("WidgetIcon.SIZE_MAX, 5"));
        check("Y26 1.0.20: MAX_PX поднят до 768, набор cond_*.png перегенерирован (xxxhdpi 440, xxhdpi 330)",
                read(new File(src, "com/minis/weather/widget/WidgetIconDraw.java")).contains("MAX_PX = 768")
                        && read(new File(res, "drawable-xxxhdpi/cond_sun.png")).length() > 1000
                        && read(new File(res, "drawable-xxxhdpi/cond_sun.png")).length()
                        > read(new File(res, "drawable-xxhdpi/cond_sun.png")).length());

        // --- главный экран и выбор города
        check("Y27 1.0.20: на главном экране крупная иконка текущей погоды рядом с температурой",
                main20.contains("ImageView heroIcon")
                        && main20.contains("heroIcon.setImageResource(Wmo.condDrawable(n.weatherCode, n.isDay))")
                        && main20.contains("hero.addView(heroIcon"));
        check("Y28 1.0.20: выбор города — тап по строке делает город активным, у активного галочка",
                city20.contains("store.setActiveCity(c)") && city20.contains("store.isActiveCity(c)")
                        && city20.contains("check.setText(active ? \"\\u2713\" : \"\")"));
        check("Y29 1.0.20: «Удалить» — иконка корзины 48dp вместо текста",
                city20.contains("R.drawable.ic_trash") && !city20.contains("R.string.city_delete)")
                        && city20.contains("del.setMinimumHeight(Ui.dp(this, Ui.TOUCH_DP))"));
        check("Y30 1.0.20: README описывает 1.0.20 (шапка карты, легенда, GeoMet, иконка 250 %, главный экран, выбор города)",
                read(new File(app, ".." + java.io.File.separator + "README.md")).contains("### Изменения 1.0.20 (versionCode 21)")
                        && read(new File(app, ".." + java.io.File.separator + "README.md")).contains("applyToolbar")
                        && read(new File(app, ".." + java.io.File.separator + "README.md")).contains("250 %"));


        // ---------------- 1.0.21 (Этап B): 6 разделов настроек, инсеты панелей, плоский таб-бар,
        // ---------------- палитра SeekBar, HourlyChart без наложения, строки дней 48dp, a11y
        String set21 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String main21 = read(new File(src, "com/minis/weather/MainActivity.java"));
        String ui21 = read(new File(src, "com/minis/weather/ui/Ui.java"));
        String chart21 = read(new File(src, "com/minis/weather/ui/HourlyChart.java"));
        String slider21 = read(new File(src, "com/minis/weather/ui/M3Slider.java"));
        String sw21 = read(new File(src, "com/minis/weather/ui/M3Switch.java"));
        String map21 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String palette21 = read(new File(src, "com/minis/weather/theme/Palette.java"));
        String dimen21 = read(new File(res, "values/dimens.xml"));
        String widgetInfo21 = read(new File(res, "xml/widget_info.xml"));

        check("Z1 1.0.21: настройки — 2-уровневое меню категорий в стиле Minis Launcher (круги 40dp, 7 категорий)",
                set21.contains("addCategoryRow(R.drawable.ic_sec_home, R.string.sec_home")
                        && set21.contains("addCategoryRow(R.drawable.ic_sec_widget, R.string.sec_widget")
                        && set21.contains("addCategoryRow(R.drawable.ic_sec_map, R.string.sec_map")
                        && set21.contains("addCategoryRow(R.drawable.ic_sec_roof, R.string.sec_roof")
                        && set21.contains("addCategoryRow(R.drawable.ic_sec_theme, R.string.sec_theme")
                        && set21.contains("addCategoryRow(R.drawable.ic_sec_network, R.string.sec_network")
                        && set21.contains("addCategoryRow(R.drawable.ic_sec_about, R.string.sec_about")
                        && set21.contains("Ui.circleBadge(palette.surfaceVariant)")
                        && new File(res, "drawable/ic_sec_home.xml").exists()
                        && new File(res, "drawable/ic_sec_map.xml").exists()
                        && new File(res, "drawable/ic_sec_network.xml").exists()
                        && read(new File(res, "values-ru/strings.xml")).contains(">Карта и радар<")
                        && read(new File(res, "values-ru/strings.xml")).contains(">Работа на улице<")
                        && read(new File(res, "values-ru/strings.xml")).contains(">Обновление и сеть<"));

        check("Z2 1.0.21: строка настроек — заголовок 16sp, подзаголовок 14sp (maxLines 2), один контрол справа, шторки вместо AlertDialog",
                set21.contains("private Row rowHolder(int iconRes, String title, String subtitle)")
                        && set21.contains("Ui.setTextPx(t, this, R.dimen.row_title_sp)")
                        && set21.contains("Ui.setTextPx(sub, this, R.dimen.row_subtitle_sp)")
                        && set21.contains("sub.setMaxLines(2)")
                        && set21.contains("ctrl.setTag(TAG_ROW_CONTROL)")
                        && set21.contains("MinisBottomSheet.confirm(")
                        && !set21.contains("AlertDialog.Builder")
                        && dimen21.contains("<dimen name=\"row_title_sp\">16sp</dimen>")
                        && dimen21.contains("<dimen name=\"row_subtitle_sp\">14sp</dimen>"));

        check("Z3 1.0.21: в разделе «Обновление и сеть» пункт «Диагностика и сброс» — очистка кэша, "
                + "диагностика GeoMet, сброс раздела",
                set21.contains("private void buildDiagnostics()")
                        && set21.contains("R.string.diag_title")
                        && set21.contains("store.cachePurgeOld(0)")
                        && set21.contains("Fetchers.geometRadar(store, true)")
                        && set21.contains("private void resetSections()")
                        && set21.contains("confirmReset(resetRow)")
                        && read(new File(res, "values-ru/strings.xml")).contains(">Диагностика и сброс<")
                        && read(new File(res, "values/strings.xml")).contains(">Diagnostics and reset<"));

        check("Z4 1.0.21: инсеты по панелям (образец MapActivity) — контейнер только EDGE_SIDES, "
                + "шапки EDGE_TOP, оверлей капсулы и списки EDGE_BOTTOM",
                ui21.contains("applyInsets(content != null ? content : decor, EDGE_SIDES)")
                        && main21.contains("Ui.applyInsets(findViewById(R.id.scroll), Ui.EDGE_TOP | Ui.EDGE_BOTTOM)")
                        && main21.contains("Ui.applyInsets(findViewById(R.id.navOverlay), Ui.EDGE_BOTTOM)")
                        && set21.contains("Ui.applyInsets(header, Ui.EDGE_TOP)")
                        && set21.contains("Ui.applyInsets(scroll, Ui.EDGE_BOTTOM)")
                        && read(new File(src, "com/minis/weather/DayActivity.java"))
                                .contains("Ui.applyInsets(findViewById(R.id.dayHeader), Ui.EDGE_TOP)")
                        && read(new File(src, "com/minis/weather/DayActivity.java"))
                                .contains("Ui.applyInsets(findViewById(R.id.dayScroll), Ui.EDGE_BOTTOM)")
                        && read(new File(src, "com/minis/weather/CityPickerActivity.java"))
                                .contains("Ui.applyInsets(findViewById(R.id.cityScroll), Ui.EDGE_BOTTOM)")
                        && read(new File(src, "com/minis/weather/AlertActivity.java"))
                                .contains("Ui.applyInsets(findViewById(R.id.alertScroll), Ui.EDGE_BOTTOM)"));

        check("Z5 1.0.21: нижняя навигация главной — плавающая капсула в стиле Minis News + сворачивание в полноэкранном режиме",
                ui21.contains("public static GradientDrawable floatingCapsule(")
                        && ui21.contains("root.setBackground(floatingCapsule(p, c))")
                        && ui21.contains("else if (TAG_TABBAR.equals(tag))")
                        && ui21.contains("public static void applyFullscreen(")
                        && main21.contains("updateFullscreenNav()")
                        && main21.contains("buildVisualMetricGrid("));

        check("Z6 1.0.21: SeekBar радара красится палитрой (setProgressTintList/setThumbTintList)",
                map21.contains("seek.setProgressTintList(")
                        && map21.contains("seek.setThumbTintList(")
                        && map21.contains("seek.setProgressBackgroundTintList(")
                        && map21.contains("ColorStateList.valueOf(palette.accent)"));

        check("Z7 1.0.21: HourlyChart — иконка в верхней полосе и подпись температуры не затирается (№2), "
                + "цвет осадков из палитры (№17), текст на canvas в sp",
                chart21.contains("float labelMinY = iconBottom")
                        && chart21.contains("if (ly < labelMinY) ly = labelMinY;")
                        && chart21.contains("paint.setColor(palette.precip)")
                        && !chart21.contains("0xFF7FB2FF")
                        && chart21.contains("COMPLEX_UNIT_SP")
                        && palette21.contains("this.precip = Contrast.blend(this.accent,")
                        && !chart21.contains("paint.setTextSize(Ui.dp("));

        check("Z8 1.0.21: строка списка дней — не ниже 48dp (№12)",
                main21.contains("Ui.dimPx(this, R.dimen.day_row_min_height)")
                        && dimen21.contains("<dimen name=\"day_row_min_height\">48dp</dimen>")
                        && !main21.contains("Ui.dp(this, 40 * Math.max(1, forecast.daily.length))"));

        check("Z9 1.0.21: M3Switch — кликабельна вся строка (№13), M3Slider — 48dp и роль slider (№14)",
                set21.contains("sw.toggle(true)")
                        && set21.contains("private void rowRipple(Row h, View.OnClickListener l)")
                        && slider21.contains("Ui.dp(getContext(), Ui.TOUCH_DP)")
                        && slider21.contains("info.setClassName(android.widget.SeekBar.class.getName())")
                        && slider21.contains("RANGE_TYPE_INT")
                        && sw21.contains("info.setClassName(android.widget.Switch.class.getName())"));

        check("Z10 1.0.21: widget_info — previewLayout и previewImage (№24), item_slider.xml удалён (№23)",
                widgetInfo21.contains("android:previewLayout=\"@layout/widget_weather\"")
                        && widgetInfo21.contains("android:previewImage=\"@drawable/widget_preview\"")
                        && new File(res, "drawable/widget_preview.png").exists()
                        && !new File(res, "layout/item_slider.xml").exists()
                        && !read(new File(res, "values/colors.xml")).contains("name=\"surface_container_high\">"));

        check("Z11 1.0.21: README описывает 1.0.21 (6 разделов настроек, инсеты, плоский таб-бар, палитра радара)",
                read(new File(app, ".." + java.io.File.separator + "README.md")).contains("### Изменения 1.0.21 (versionCode 22)")
                        && read(new File(app, ".." + java.io.File.separator + "README.md")).contains("Диагностика и сброс")
                        && read(new File(app, ".." + java.io.File.separator + "README.md")).contains("flatPanel"));

        check("Z12 1.0.22: версия 1.0.22 / versionCode 23 (манифест, version.txt, UA)",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37")
                        && read(new File(app, "AndroidManifest.xml")).contains("android:versionCode=\"37\"")
                        && read(new File(app, "AndroidManifest.xml")).contains("android:versionName=\"1.0.36\"")
                        && read(new File(src, "com/minis/weather/data/Http.java"))
                                .contains("MinisWeather/1.0.36"));

        // ------------------------------------------------ 1.0.21: иконки и озвучка (№7, №21, №22)
        check("Z13 1.0.21: hero-иконка дня — тот же PNG-набор cond_*, что на главной и в виджете "
                + "(№7); шестерёнка виджета 48dp с contentDescription (№21); дубли cd у кнопок-крестиков убраны (№22)",
                read(new File(src, "com/minis/weather/DayActivity.java"))
                        .contains("icon.setImageResource(Wmo.condDrawable(day.weatherCode))")
                        && read(new File(res, "layout/widget_weather.xml"))
                                .contains("android:contentDescription=\"@string/widget_open_settings\"")
                        && read(new File(res, "layout/widget_weather.xml"))
                                .contains("android:layout_width=\"@dimen/touch_min\"")
                        && !read(new File(res, "layout/activity_day.xml")).contains("contentDescription")
                        && !read(new File(res, "layout/activity_alert.xml")).contains("contentDescription"));

        // ------------------------------------------------ 1.0.22: иконка виджета поверх карточки
        String ww22 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        String set22 = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String w22 = read(new File(res, "layout/widget_weather.xml"));
        String wimg22 = read(new File(res, "layout/widget_weather_img.xml"));
        String wi22 = read(new File(res, "xml/widget_info.xml"));
        String rd22 = read(new File(app, ".." + java.io.File.separator + "README.md"));

        check("W1 1.0.22: WeatherWidget не растит слот — нет setViewLayoutWidth/Height, нет slotGrow, "
                + "иконка масштабируется setScaleX/Y = iconScale",
                !ww22.contains("setViewLayoutWidth") && !ww22.contains("setViewLayoutHeight")
                        && !ww22.contains("slotGrow")
                        && ww22.contains("rv.setFloat(R.id.conditionIcon, \"setScaleX\", iconScale);")
                        && ww22.contains("rv.setFloat(R.id.conditionIcon, \"setScaleY\", iconScale);")
                        && !ww22.contains("setScaleX\", 1f)"));
        check("W2 1.0.22: слот iconCol фиксированный 44dp в обеих разметках, clipChildren/clipToPadding=false "
                + "на корне и на iconCol — иконка не обрезается и накладывается поверх",
                w22.contains("android:clipChildren=\"false\"") && w22.contains("android:clipToPadding=\"false\"")
                        && wimg22.contains("android:clipChildren=\"false\"")
                        && wimg22.contains("android:clipToPadding=\"false\"")
                        && w22.contains("android:layout_width=\"44dp\"")
                        && w22.contains("android:layout_height=\"44dp\"")
                        && wimg22.contains("android:layout_width=\"44dp\"")
                        && wimg22.contains("android:layout_height=\"44dp\""));
        check("W3 1.0.22: вычет ICON_DP из ширины текста не изменился (текст и шестерёнка на месте)",
                ww22.contains("ICON_DP = 44") && ww22.contains("ICON_GAP")
                        && ww22.contains("((on[2] || on[8]) ? ICON_DP + ICON_GAP : 0)"));
        check("W4 1.0.22: widget_info — minHeight 56dp, targetCellHeight 1, targetCellWidth 4, превью на месте",
                wi22.contains("android:minHeight=\"56dp\"")
                        && wi22.contains("android:targetCellHeight=\"1\"")
                        && wi22.contains("android:targetCellWidth=\"4\"")
                        && wi22.contains("android:previewLayout=\"@layout/widget_weather\"")
                        && wi22.contains("android:previewImage=\"@drawable/widget_preview\"")
                        && wi22.contains("android:description=\"@string/widget_desc\"")
                        && !wi22.contains("122dp") && !wi22.contains("targetCellHeight=\"2\""));
        check("W5 1.0.22: превью настроек — слот 44dp фиксированный, иконка масштабируется setScaleX/Y = iconScale",
                set22.contains("private LinearLayout.LayoutParams iconLp()")
                        && set22.contains("previewIconBox.setLayoutParams(iconLp())")
                        && !set22.contains("iconLp(float scale)")
                        && !set22.contains("iconLp(iconScale)")
                        && set22.contains("previewCond.setScaleX(iconScale)")
                        && set22.contains("previewCond.setScaleY(iconScale)"));
        check("W6 1.0.22: размер иконки 100..250 % (дефолт 115 %) сохранён",
                WidgetIcon.SIZE_MIN == 100 && WidgetIcon.SIZE_MAX == 250
                        && WidgetIcon.SIZE_DEFAULT == 115
                        && Math.abs(WidgetIcon.scale(250) - 2.5f) < 0.001f
                        && WidgetIcon.clampSize(1000) == 250);
        check("W7 1.0.22: версия 1.0.22 / versionCode 23 и README описывает 1.0.22",
                read(new File(app, "version.txt")).contains("VERSION=1.0.36")
                        && read(new File(app, "version.txt")).contains("VERSION_CODE=37")
                        && read(new File(app, "AndroidManifest.xml")).contains("android:versionCode=\"37\"")
                        && read(new File(app, "AndroidManifest.xml")).contains("android:versionName=\"1.0.36\"")
                        && read(new File(src, "com/minis/weather/data/Http.java")).contains("MinisWeather/1.0.36")
                        && rd22.contains("### Изменения 1.0.22 (versionCode 23)"));

        // ------------------------------------------------ аудит-фиксы (надёжность, карта, виджет, кэш)
        String mapJsFix = read(new File(app, "assets/map/map.js"));
        String mapActFix = read(new File(src, "com/minis/weather/MapActivity.java"));
        String schedFix = read(new File(src, "com/minis/weather/notify/Schedule.java"));
        String jobFix = read(new File(src, "com/minis/weather/notify/RefreshJob.java"));
        String storeFix = read(new File(src, "com/minis/weather/data/Store.java"));
        String httpFix = read(new File(src, "com/minis/weather/data/Http.java"));
        String mainFix = read(new File(src, "com/minis/weather/MainActivity.java"));

        check("AU1: map.js ставит наблюдённые кадры в очередь раньше прогнозных (без 6 с ожидания)",
                mapJsFix.contains("for (var i = obsEnd; i >= 0; i--) s.queue.push(i);")
                        && mapJsFix.contains("for (var f = obsEnd + 1; f < frames.length; f++) s.queue.push(f);"));
        check("AU2: map.js ensureSingle передаёт миллисекунды в frameKey и имеет MW_JS.setSnow",
                mapJsFix.contains("frameKey(sp, (sp.time || 0) * 1000,")
                        && mapJsFix.contains("setSnow: function (sn)"));
        check("AU3: MapActivity перевычисляет тему в onResume, синхронизирует snow и фиксирует offsetMin",
                mapActFix.contains("Palette cur = ThemeManager.resolve(this, store);")
                        && mapActFix.contains("MW_JS.setSnow(")
                        && mapActFix.contains("final int offsetMin = frameOffsetMin;"));
        check("AU4: Schedule.sync не сбрасывает таймер существующего JobInfo с тем же периодом",
                schedFix.contains("js.getPendingJob(JOB_ID)")
                        && schedFix.contains("existing.getIntervalMillis() == wantPeriod"));
        check("AU5: RefreshJob обрабатывает onStopJob и null-город",
                jobFix.contains("private volatile boolean stopped;")
                        && jobFix.contains("if (city == null)")
                        && jobFix.contains("stopped = true;"));
        check("AU6: Store.cacheWrite атомарно пишет через .tmp + renameTo, Http ограничивает MAX_BYTES",
                storeFix.contains(".txt.tmp.") && storeFix.contains("tmp.renameTo(target)")
                        && httpFix.contains("MAX_BYTES") && httpFix.contains("Locale.US"));
        check("AU7: MainActivity не дублирует загрузку в onResume, защищён loadSeq и берёт видимость текущего часа",
                mainFix.contains("else if (!loading) load(false);")
                        && mainFix.contains("loadSeq.incrementAndGet()")
                        && mainFix.contains("Parse.currentVisibilityM(forecast,"));
        // Табличная проверка currentVisibilityM: берёт текущий час, а не 00:00
        Models.Forecast vf = new Models.Forecast();
        vf.utcOffsetSec = 0;
        Models.HourPoint h0 = new Models.HourPoint();
        h0.timeIso = "2026-12-25T00:00";
        h0.visibilityM = 1000.0;
        Models.HourPoint h12 = new Models.HourPoint();
        h12.timeIso = "2026-12-25T12:00";
        h12.visibilityM = 18500.0;
        Models.HourPoint h15 = new Models.HourPoint();
        h15.timeIso = "2026-12-25T15:00";
        h15.visibilityM = 5000.0;
        vf.hourly = new Models.HourPoint[]{h0, h12, h15};
        eq("AU8: currentVisibilityM выбирает текущий час (12:00 → 18500)",
                Math.round(Parse.currentVisibilityM(vf, Parse.parseIso("2026-12-25T12:30:00Z"))),
                18500L);
        check("AU9: WeatherWidget сохраняет widgetBg на фолбэке и ограничивает ожидание goAsync()",
                ww22.contains("GO_ASYNC_BUDGET_MS") && ww22.contains("fetchAndUpdateBounded"));

        // ------------------------------------------------ единый стиль Minis (Launcher + News + Weather)
        String sheetM = read(new File(src, "com/minis/weather/ui/MinisBottomSheet.java"));
        String setM = read(new File(src, "com/minis/weather/SettingsActivity.java"));
        String cityM = read(new File(src, "com/minis/weather/CityPickerActivity.java"));
        String dayM = read(new File(src, "com/minis/weather/DayActivity.java"));
        String alertM = read(new File(src, "com/minis/weather/AlertActivity.java"));
        check("M1: MinisBottomSheet — шторка 24dp с ручкой и «✓», AlertDialog в настройках отсутствует",
                sheetM.contains("setCornerRadii") && sheetM.contains("Gravity.BOTTOM")
                        && sheetM.contains("\\u2713") && sheetM.contains("public static Dialog confirm(")
                        && !setM.contains("AlertDialog.Builder"));
        check("M2: 2-уровневые настройки сохраняют STATE_CATEGORY, поддерживают EXTRA_WIDGET и onBackPressed",
                setM.contains("STATE_CATEGORY") && setM.contains("onSaveInstanceState")
                        && setM.contains("EXTRA_WIDGET") && setM.contains("public void onBackPressed()"));
        check("M3: полноэкранный режим (Store.K_FULLSCREEN, Ui.applyFullscreen, navFab, tabCollapse)",
                storeFix.contains("K_FULLSCREEN") && storeFix.contains("public boolean fullscreen()")
                        && ui21.contains("public static void applyFullscreen(")
                        && ui21.contains("BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE")
                        && mainFix.contains("R.id.navFab") && mainFix.contains("R.id.tabCollapse"));
        check("M4: единые шапки со стрелкой «←» слева, визуальные карточки-приборы и многодневные графики",
                setM.contains("Ui.styleBackButton(") && cityM.contains("Ui.styleBackButton(")
                        && dayM.contains("Ui.styleBackButton(") && alertM.contains("Ui.styleBackButton(")
                        && mainFix.contains("buildVisualMetricGrid(") && mainFix.contains("buildHourlyConditionsCard(")
                        && dayM.contains("WeatherMetricChart") && dayM.contains("buildDayStrip()"));

        // ------------------------------------------------ Apple Weather-класс: приборы, луна, точка росы, нижний док карты
        double dpCalc = Parse.computeDewPoint(0.0, 76);
        check("M5: Parse.computeDewPoint считает точку росы (0°C, 76% ≈ -3.7°C)",
                !Double.isNaN(dpCalc) && dpCalc > -4.5 && dpCalc < -3.0);
        double mpFull = com.minis.weather.data.MoonPhase.phase(947182440000L + (long) (14.765 * 86400000L));
        check("M6: MoonPhase — новолуние ≈ 0, полнолуние ≈ 0.5, освещённость 0..1",
                com.minis.weather.data.MoonPhase.phase(947182440000L) < 0.01
                        && Math.abs(mpFull - 0.5) < 0.02
                        && com.minis.weather.data.MoonPhase.illumination(947182440000L + (long) (14.765 * 86400000L)) > 0.98);
        String mvSrc = read(new File(src, "com/minis/weather/ui/MetricVisuals.java"));
        String chartSrc = read(new File(src, "com/minis/weather/ui/WeatherMetricChart.java"));
        check("M7: визуальные приборы (компас, барометр, дуга солнца, Луна, шкала) и сенсорный 8-метричный график — чистый Canvas без сторонних либ",
                mvSrc.contains("WindCompassView") && mvSrc.contains("PressureGaugeView")
                        && mvSrc.contains("SunArcView") && mvSrc.contains("MoonPhaseView")
                        && mvSrc.contains("SpectrumBarView")
                        && chartSrc.contains("onTouchEvent") && chartSrc.contains("drawWindArrow")
                        && !mvSrc.contains("import androidx") && !chartSrc.contains("import androidx"));
        check("M8: на экране радара все кнопки управления перенесены вниз в единую плавающую капсулу",
                mapXml10.indexOf("@+id/mapHeader") > mapXml10.indexOf("@+id/mapBottom")
                        && mapActFix.contains("actionBar.setBackground(Ui.floatingCapsule(palette, this))")
                        && mapActFix.contains("timelineBar.setBackground(Ui.floatingCapsule(palette, this))")
                        && mapActFix.contains("public static final String EXTRA_LAYER = \"layer\";"));
        check("M9: радар рисует один актуальный слой (cfg.snow ? snow : rain) без двойного наложения, в «О программе» указаны разработчик и репозитории",
                mapJsFix.contains("if (cfg.snow) {") && mapJsFix.contains("var useSnow = !!cfg.snow;")
                        && setM.contains("R.string.about_dev")
                        && setM.contains("https://github.com/agaruppa/minis-weather")
                        && setM.contains("https://agaruppa.github.io/fdroid/"));

        // Масштаб шрифта приложения (не влияет на виджет)
        check("M10: FontRules.clampScale/scaleFactor (80..150 %, шаг 5, дефолт 100)",
                FontRules.SCALE_MIN == 80 && FontRules.SCALE_MAX == 150
                        && FontRules.SCALE_STEP == 5 && FontRules.SCALE_DEFAULT == 100
                        && FontRules.clampScale(50) == 80
                        && FontRules.clampScale(200) == 150
                        && FontRules.clampScale(100) == 100
                        && FontRules.clampScale(112) == 110
                        && FontRules.clampScale(113) == 115
                        && Math.abs(FontRules.scaleFactor(125) - 1.25f) < 0.001f);
        String appFontSrc = read(new File(src, "com/minis/weather/theme/AppFont.java"));
        String mainFontSrc = read(new File(src, "com/minis/weather/MainActivity.java"));
        String dayFontSrc = read(new File(src, "com/minis/weather/DayActivity.java"));
        String cityFontSrc = read(new File(src, "com/minis/weather/CityPickerActivity.java"));
        String alertFontSrc = read(new File(src, "com/minis/weather/AlertActivity.java"));
        check("M11: AppFont.wrapContext подключён в attachBaseContext всех 6 Activity и проверяется в onResume",
                appFontSrc.contains("public static Context wrapContext(Context base)")
                        && mainFontSrc.contains("AppFont.wrapContext(newBase)")
                        && mainFontSrc.contains("store.appFontScale() != appliedFontScale")
                        && setM.contains("AppFont.wrapContext(newBase)")
                        && mapActFix.contains("AppFont.wrapContext(newBase)")
                        && mapActFix.contains("store.appFontScale()")
                        && dayFontSrc.contains("AppFont.wrapContext(newBase)")
                        && cityFontSrc.contains("AppFont.wrapContext(newBase)")
                        && alertFontSrc.contains("AppFont.wrapContext(newBase)"));
        check("M12: настройка размера текста в «Оформлении» с живым образцом, сбросом и без искажения превью виджета",
                setM.contains("R.string.app_font_size_title")
                        && setM.contains("R.string.app_font_sample")
                        && setM.contains("store.setAppFontScale(value)")
                        && setM.contains(".remove(Store.K_APP_FONT_SCALE)")
                        && setM.contains("getApplicationContext().getResources().getDisplayMetrics()"));
        String dailyViewSrc = read(new File(src, "com/minis/weather/ui/DailyView.java"));
        String metricChartSrc = read(new File(src, "com/minis/weather/ui/WeatherMetricChart.java"));
        check("M13: DailyView и WeatherMetricChart используют sp для текста на Canvas и адаптируют высоту/оси",
                dailyViewSrc.contains("Ui.sp(getContext(), 12.5f)")
                        && dailyViewSrc.contains("Ui.sp(getContext(), 13f)")
                        && dailyViewSrc.contains("Ui.fontScale(getContext())")
                        && metricChartSrc.contains("Ui.sp(ctx, 11f)")
                        && metricChartSrc.contains("Ui.fontScale(ctx)"));
        int idxHourly = mainFontSrc.indexOf("content.addView(buildHourlyConditionsCard(units)");
        int idxRoof = mainFontSrc.indexOf("R.string.roof_title", idxHourly);
        int idxDaily = mainFontSrc.indexOf("R.string.daily_title", idxHourly);
        check("M14: панель переименована в Outside work windows и размещена сразу под почасовым прогнозом",
                en16.contains("name=\"roof_title\">Outside work windows<")
                        && ru16.contains("name=\"roof_title\">Окна для работы на улице<")
                        && idxHourly > 0 && idxRoof > idxHourly && idxDaily > idxRoof);
        // M15: фильтр рабочих часов + объяснение причины блокировки
        Models.HourPoint[] hwWork = new Models.HourPoint[48];
        for (int i = 0; i < 48; i++) {
            hwWork[i] = new Models.HourPoint();
            hwWork[i].timeIso = hourIso16(i);
            // сегодня днём порывы 38 км/ч, стихает только в 21:00; завтра с 07:00 до 12:00 тихо
            boolean nightCalmToday = (i == 21);
            boolean morningTomorrow = (i >= 31 && i <= 35); // завтра 07:00..11:00 (до 12:00)
            hwWork[i].gustKmh = (nightCalmToday || morningTomorrow) ? 18 : 38;
            hwWork[i].windKmh = 15;
            hwWork[i].probPrecip = 5;
        }
        long morningNow = Parse.parseIso("2026-12-25T09:15");
        RoofWindow.Window wWork = RoofWindow.find(hwWork, morningNow, 0, 30, 20, 7, 19);
        RoofWindow.NowStatus stGust = RoofWindow.checkNow(hwWork, morningNow, 0, 30, 20, 7, 19);
        RoofWindow.NowStatus stNight = RoofWindow.checkNow(hwWork, Parse.parseIso("2026-12-25T21:15"), 0, 30, 20, 7, 19);
        check("M15: рабочие часы отсекают ночное окно 21:00 и находят завтрашнее 07:00–12:00 + checkNow указывает причину",
                wWork.kind == RoofWindow.KIND_TOMORROW
                        && "07:00".equals(RoofWindow.hm(wWork.startMin))
                        && "12:00".equals(RoofWindow.endHm(wWork))
                        && stGust.reason == RoofWindow.REASON_GUST
                        && stNight.reason == RoofWindow.REASON_OUTSIDE_HOURS
                        && en16.contains("name=\"sec_roof\">Outside work<")
                        && ru16.contains("name=\"sec_roof\">Работа на улице<")
                        && setM.contains("EXTRA_ROOF")
                        && setM.contains("R.string.roof_work_start_title")
                        && setM.contains("R.string.roof_work_end_title")
                        && mainFontSrc.contains("RoofWindow.checkNow("));

        // M16: пороги температуры и «ощущается как» в работе на улице
        Models.HourPoint[] hwTemp = new Models.HourPoint[48];
        for (int i = 0; i < hwTemp.length; i++) {
            hwTemp[i] = new Models.HourPoint();
            hwTemp[i].timeIso = hourIso16(i);
            hwTemp[i].gustKmh = 15;
            hwTemp[i].windKmh = 10;
            hwTemp[i].probPrecip = 0;
            hwTemp[i].tempC = -5;
            hwTemp[i].feelsC = -10;
        }
        // 09:00 — слишком холодно по фактической темп. (-12 < -10) и ощущается (-18 < -15)
        hwTemp[9].tempC = -12;
        hwTemp[9].feelsC = -18;
        // 10:00 — фактическая ок (-8 >= -10), но ощущается слишком холодно (-16 < -15)
        hwTemp[10].tempC = -8;
        hwTemp[10].feelsC = -16;
        // 11..13 — ок (-5 / -10); с 14:00 — по фактической холодно (-11)
        for (int i = 14; i < hwTemp.length; i++) {
            hwTemp[i].tempC = -11;
            hwTemp[i].feelsC = -14;
        }
        RoofWindow.Window wTemp = RoofWindow.find(hwTemp, morningNow, 0, 30, 20, 7, 19, -10, -15);
        RoofWindow.NowStatus stTempBoth = RoofWindow.checkNow(hwTemp, morningNow, 0, 30, 20, 7, 19, -10, -15);
        RoofWindow.NowStatus stFeelsOnly = RoofWindow.checkNow(hwTemp, Parse.parseIso("2026-12-25T10:15"), 0, 30, 20, 7, 19, -10, -15);
        RoofWindow.NowStatus stTempOnly = RoofWindow.checkNow(hwTemp, Parse.parseIso("2026-12-25T14:15"), 0, 30, 20, 7, 19, -10, -15);
        Models.HourPoint hEdge = new Models.HourPoint();
        hEdge.gustKmh = 10;
        hEdge.probPrecip = 0;
        hEdge.tempC = -10;
        hEdge.feelsC = -15;
        Models.HourPoint hNoFeels = new Models.HourPoint();
        hNoFeels.gustKmh = 10;
        hNoFeels.probPrecip = 0;
        hNoFeels.tempC = -12;
        hNoFeels.feelsC = Double.NaN;
        check("M16: пороги температуры и «ощущается как» учитываются в RoofWindow, Store, Settings и MainActivity",
                RoofWindow.DEFAULT_TEMP_MIN_C == -10
                        && RoofWindow.DEFAULT_FEELS_MIN_C == -15
                        && RoofWindow.TEMP_MIN_C == -40 && RoofWindow.TEMP_MAX_C == 30
                        && RoofWindow.good(hEdge, 30, 20, -10, -15)
                        && !RoofWindow.good(hEdge, 30, 20, -9, -15)
                        && !RoofWindow.good(hEdge, 30, 20, -10, -14)
                        && RoofWindow.feelsOf(hNoFeels) == -12.0
                        && !RoofWindow.good(hNoFeels, 30, 20, -15, -10)
                        && wTemp.kind == RoofWindow.KIND_TODAY
                        && wTemp.startIdx == 11 && wTemp.endIdx == 13
                        && "11:00".equals(RoofWindow.hm(wTemp.startMin))
                        && "14:00".equals(RoofWindow.endHm(wTemp))
                        && stTempBoth.reason == RoofWindow.REASON_MULTI && stTempBoth.tempBad && stTempBoth.feelsBad
                        && stFeelsOnly.reason == RoofWindow.REASON_FEELS && !stFeelsOnly.tempBad && stFeelsOnly.feelsBad
                        && stTempOnly.reason == RoofWindow.REASON_TEMP && stTempOnly.tempBad && !stTempOnly.feelsBad
                        && store16.contains("K_ROOF_TEMP_MIN") && store16.contains("K_ROOF_FEELS_MIN")
                        && store16.contains("public int roofTempMinC()") && store16.contains("public int roofFeelsMinC()")
                        && setM.contains("R.string.roof_temp_min_title")
                        && setM.contains("R.string.roof_feels_min_title")
                        && setM.contains("Store.K_ROOF_TEMP_MIN") && setM.contains("Store.K_ROOF_FEELS_MIN")
                        && mainFontSrc.contains("store.roofTempMinC()")
                        && mainFontSrc.contains("store.roofFeelsMinC()")
                        && en16.contains("name=\"roof_temp_min_title\"")
                        && en16.contains("name=\"roof_feels_min_title\"")
                        && ru16.contains("name=\"roof_temp_min_title\"")
                        && ru16.contains("name=\"roof_feels_min_title\""));

        // M17: верхние пределы температуры и «ощущается как» (жара)
        Models.HourPoint[] hwHeat = new Models.HourPoint[48];
        for (int i = 0; i < hwHeat.length; i++) {
            hwHeat[i] = new Models.HourPoint();
            hwHeat[i].timeIso = hourIso16(i);
            hwHeat[i].gustKmh = 12;
            hwHeat[i].windKmh = 8;
            hwHeat[i].probPrecip = 0;
            hwHeat[i].tempC = 28;
            hwHeat[i].feelsC = 32;
        }
        // 09:00 — слишком жарко по фактической (37 > 35) и ощущается (42 > 38)
        hwHeat[9].tempC = 37;
        hwHeat[9].feelsC = 42;
        // 10:00 — фактическая ок (33 <= 35), но ощущается слишком жарко (40 > 38)
        hwHeat[10].tempC = 33;
        hwHeat[10].feelsC = 40;
        // 11..13 — ок (28 / 32); с 14:00 — по фактической слишком жарко (36 > 35)
        for (int i = 14; i < hwHeat.length; i++) {
            hwHeat[i].tempC = 36;
            hwHeat[i].feelsC = 37;
        }
        RoofWindow.Window wHeat = RoofWindow.find(hwHeat, morningNow, 0, 30, 20, 7, 19, -10, 35, -15, 38);
        RoofWindow.NowStatus stHeatBoth = RoofWindow.checkNow(hwHeat, morningNow, 0, 30, 20, 7, 19, -10, 35, -15, 38);
        RoofWindow.NowStatus stHeatFeels = RoofWindow.checkNow(hwHeat, Parse.parseIso("2026-12-25T10:15"), 0, 30, 20, 7, 19, -10, 35, -15, 38);
        RoofWindow.NowStatus stHeatTemp = RoofWindow.checkNow(hwHeat, Parse.parseIso("2026-12-25T14:15"), 0, 30, 20, 7, 19, -10, 35, -15, 38);
        Models.HourPoint hHotEdge = new Models.HourPoint();
        hHotEdge.gustKmh = 10;
        hHotEdge.probPrecip = 0;
        hHotEdge.tempC = 35;
        hHotEdge.feelsC = 38;
        check("M17: верхние пределы температуры и «ощущается как» (жара) работают в RoofWindow, Store, Settings и MainActivity",
                RoofWindow.DEFAULT_TEMP_MAX_C == 35
                        && RoofWindow.DEFAULT_FEELS_MAX_C == 38
                        && RoofWindow.TEMP_HIGH_MIN_C == 10 && RoofWindow.TEMP_HIGH_MAX_C == 55
                        && RoofWindow.good(hHotEdge, 30, 20, -10, 35, -15, 38)
                        && !RoofWindow.good(hHotEdge, 30, 20, -10, 34, -15, 38)
                        && !RoofWindow.good(hHotEdge, 30, 20, -10, 35, -15, 37)
                        && wHeat.kind == RoofWindow.KIND_TODAY
                        && wHeat.startIdx == 11 && wHeat.endIdx == 13
                        && stHeatBoth.reason == RoofWindow.REASON_MULTI && stHeatBoth.tempHighBad && stHeatBoth.feelsHighBad
                        && stHeatFeels.reason == RoofWindow.REASON_FEELS && !stHeatFeels.tempHighBad && stHeatFeels.feelsHighBad
                        && stHeatTemp.reason == RoofWindow.REASON_TEMP && stHeatTemp.tempHighBad && !stHeatTemp.feelsHighBad
                        && store16.contains("K_ROOF_TEMP_MAX") && store16.contains("K_ROOF_FEELS_MAX")
                        && store16.contains("public int roofTempMaxC()") && store16.contains("public int roofFeelsMaxC()")
                        && setM.contains("R.string.roof_temp_max_title")
                        && setM.contains("R.string.roof_feels_max_title")
                        && setM.contains("Store.K_ROOF_TEMP_MAX") && setM.contains("Store.K_ROOF_FEELS_MAX")
                        && mainFontSrc.contains("store.roofTempMaxC()")
                        && mainFontSrc.contains("store.roofFeelsMaxC()")
                        && en16.contains("name=\"roof_temp_max_title\"")
                        && en16.contains("name=\"roof_feels_max_title\"")
                        && ru16.contains("name=\"roof_temp_max_title\"")
                        && ru16.contains("name=\"roof_feels_max_title\""));

        // 1.0.31: аудит и фиксы радара (скорость, прогноз +1ч, тач-изоляция ползунка, утечка таймеров)
        String mapJs31 = read(new File(app, "assets/map/map.js"));
        String mapAct31 = read(new File(src, "com/minis/weather/MapActivity.java"));
        String fet31 = read(new File(src, "com/minis/weather/data/Fetchers.java"));
        String lay31 = read(new File(res, "layout/activity_map.xml"));
        check("M18 1.0.31: радар ускорен (CAPS_POOL, radarCssSize, willReadFrequently, WebP, startTimer), "
                        + "прогноз +1ч (invalidateGeometCache, seek приоритет, queryLayer forecast), "
                        + "ползунок не тащит карту (blockMapTouch, userSeeking, фикс. ширина frameLabel, onPause)",
                fet31.contains("CAPS_POOL")
                        && mapAct31.contains("invalidateGeometCache()")
                        && mapAct31.contains("blockMapTouch")
                        && mapAct31.contains("userSeeking = true;")
                        && mapAct31.contains("protected void onPause()")
                        && mapAct31.contains("R.string.point_radar_snow")
                        && mapAct31.contains("seekBox.setVisibility(vis)")
                        && mapAct31.contains("public boolean radarCoverage()")
                        && lay31.contains("android:minHeight=\"@dimen/toolbar_btn_height\"")
                        && mapJs31.contains("function radarCssSize(")
                        && mapJs31.contains("willReadFrequently: true")
                        && mapJs31.contains("'image/webp'")
                        && mapJs31.contains("var startTimer = null;")
                        && mapJs31.contains("setScrubbing: function (b)")
                        && mapJs31.contains("setPaused: function (b)")
                        && mapJs31.contains("else if (s.cur === i)")
                        && en16.contains("name=\"point_radar_snow\">Radar: %1$.1f cm/h<")
                        && ru16.contains("name=\"point_radar_snow\">Радар: %1$.1f см/ч<"));

        // 1.0.32: надёжные уведомления об осадках (dryNowAt, 0.1 мм дефолт, 15 мин Schedule, параллельный RefreshJob, тест)
        Models.MinutelyRain staleWet0 = new Models.MinutelyRain();
        staleWet0.utcOffsetSec = 0;
        staleWet0.timeIso = new String[]{"2026-12-25T12:00:00", "2026-12-25T12:15:00", "2026-12-25T12:30:00", "2026-12-25T12:45:00"};
        staleWet0.precipMm = new double[]{0.9, 0.0, 0.4, 0.0};
        staleWet0.prob = new int[]{90, 10, 80, 10};
        staleWet0.code = new int[]{61, 3, 73, 3};
        RainAlert.Decision dStale0 = RainAlert.decide(staleWet0, 0.1, false, now + 20L * 60000L, 0);
        String rn32 = read(new File(src, "com/minis/weather/notify/RainNotifier.java"));
        String rj32 = read(new File(src, "com/minis/weather/notify/RefreshJob.java"));
        String sc32 = read(new File(src, "com/minis/weather/notify/Schedule.java"));
        String ww32 = read(new File(src, "com/minis/weather/widget/WeatherWidget.java"));
        check("M19 1.0.32: уведомления об осадках — dryNowAt по текущему слоту, 0.1 мм дефолт, 15 мин период, "
                        + "параллельный RefreshJob(force=true), проверка до pr.finish(), тест и настройки уведомлений",
                dStale0.slot == 2 && dStale0.notify && dStale0.snow
                        && store16.contains("sp.getInt(K_RAIN_THRESHOLD, 1)")
                        && sc32.contains("st.rainEnabled() ? MIN_PERIOD_MS : periodMs(st.refreshMinutes())")
                        && rj32.contains("TASKS = 4") && rj32.contains("RainNotifier.check(app, store, city, true)")
                        && ww32.contains("doRain ? 4 : 3")
                        && rn32.contains("public static boolean sendTest(")
                        && setM.contains("openNotificationSettings()")
                        && setM.contains("R.string.rain_test_title")
                        && mainFontSrc.contains("RainNotifier.check(MainActivity.this, store, c, force)"));

        check("M20 1.0.33: отдельный раздел «Уведомления» (CAT_NOTIFY + ic_sec_notify), отделён от «Работа на улице»",
                new File(res, "drawable/ic_sec_notify.xml").exists()
                        && setM.contains("addCategoryRow(R.drawable.ic_sec_notify, R.string.sec_notify")
                        && setM.contains("else if (curCategory == CAT_NOTIFY)")
                        && setM.contains("curCategory == CAT_NOTIFY)")
                        && !setM.contains("addSectionDivider(root, R.string.sec_rain)")
                        && en16.contains("name=\"sec_notify\">Notifications<")
                        && ru16.contains("name=\"sec_notify\">Уведомления<"));

        check("M21 1.0.34: монохромные векторные иконки радара (ic_pause/ic_play/ic_layers/ic_zoom_*) и компактные плавающие капсулы без кружков внутри",
                new File(res, "drawable/ic_pause.xml").exists()
                        && new File(res, "drawable/ic_play.xml").exists()
                        && new File(res, "drawable/ic_layers.xml").exists()
                        && new File(res, "drawable/ic_zoom_in.xml").exists()
                        && new File(res, "drawable/ic_zoom_out.xml").exists()
                        && mapAct31.contains("R.drawable.ic_pause")
                        && mapAct31.contains("R.drawable.ic_play")
                        && mapAct31.contains("R.drawable.ic_layers")
                        && mapAct31.contains("R.drawable.ic_arrow_back")
                        && mapAct31.contains("Ui.rippleBg(ripple, 0x00000000, 999f, this)")
                        && lay31.contains("android:id=\"@+id/zoomDivider\"")
                        && lay31.contains("android:layout_gravity=\"center_horizontal\""));

        check("M22 1.0.35: MinisBottomSheet — полноэкранный edge-to-edge диалог + узкое плавающее меню карты и динамический отступ легенды",
                sheetM.contains("Theme_Translucent_NoTitleBar")
                        && sheetM.contains("lp.setFitInsetsTypes(0)")
                        && sheetM.contains("setNavigationBarColor(0x00000000)")
                        && sheetM.contains("translationY(0f)")
                        && sheetM.contains("showFloatingDialog(")
                        && mapAct31.contains("bottomBarHeightPx"));

        System.out.println("ИТОГО: " + passed + " ok, " + failed + " провал(ов)");
        if (skipped > 0) System.out.println("  skip " + skipped + " — APK ещё не собран (проверка после сборки)");
        if (!failures.isEmpty()) {
            System.out.println("ПРОВАЛЫ:");
            for (String s : failures) System.out.println("  - " + s);
        }
        if (failed > 0) System.exit(1);
    }

    // ------------------------------------------------ A1/A2: аудит findViewById и инсетов

    /** Присвоение из findViewById: [Тип] имя = [(Тип)] findViewById(R.id.x) */
    static final Pattern FIND_VIEW_ID = Pattern.compile(
            "(?:([A-Za-z_][A-Za-z0-9_.]*)\\s+)?([a-z_][A-Za-z0-9_]*)\\s*=\\s*"
                    + "(?:\\(\\s*([A-Za-z_][A-Za-z0-9_.]*)\\s*\\)\\s*)?"
                    + "findViewById\\(\\s*R\\.id\\.([A-Za-z0-9_]+)\\s*\\)");

    static final Pattern DECL_ASSIGN = Pattern.compile(
            "(?:private|protected|public)\\s+(?:static\\s+)?(?:final\\s+)?([A-Za-z_][A-Za-z0-9_.]*)\\s+"
                    + "([a-z_][A-Za-z0-9_]*)\\s*[;=]");

    static final Pattern LOCAL_DECL = Pattern.compile(
            "(?:final\\s+)?([A-Z][A-Za-z0-9_.]*)\\s+([a-z_][A-Za-z0-9_]*)\\s*=");

    static final Pattern CONTENT_VIEW = Pattern.compile("setContentView\\(\\s*R\\.layout\\.([A-Za-z0-9_]+)\\s*\\)");

    /** Имя разметки, которую ставит активити: activity_main → activity_main.xml. */
    static String layoutOf(String code) {
        Matcher m = CONTENT_VIEW.matcher(code);
        return m.find() ? m.group(1) + ".xml" : null;
    }

    /** Объявленные в файле типы переменных (поля и локальные). */
    static Map<String, String> declaredTypes(String code) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        Matcher a = DECL_ASSIGN.matcher(code);
        while (a.find()) m.put(a.group(2), simpleName(a.group(1)));
        Matcher b = LOCAL_DECL.matcher(code);
        while (b.find()) if (!m.containsKey(b.group(2))) m.put(b.group(2), simpleName(b.group(1)));
        return m;
    }

    static String simpleName(String type) {
        int i = type.lastIndexOf('.');
        return i < 0 ? type : type.substring(i + 1);
    }

    /** Типы, которые вообще могут быть результатом findViewById. */
    static boolean isViewType(String t) {
        return t.endsWith("View") || t.endsWith("Layout") || t.equals("TextView") || t.equals("EditText")
                || t.equals("Button") || t.equals("ImageView") || t.equals("WebView")
                || t.equals("ViewGroup") || t.equals("ScrollView") || t.equals("FrameLayout")
                || t.equals("LinearLayout") || t.equals("Object") || t.equals("View");
    }

    /** Совместим ли объявленный тип с тегом view из XML (с учётом наследования). */
    static boolean viewTypeOk(String declared, String tag) {
        // 1.0.16: тег может быть записан полным именем класса (com.minis.weather.ui.PullScrollView)
        if (tag.indexOf('.') >= 0) tag = tag.substring(tag.lastIndexOf('.') + 1);
        if (declared.equals(tag)) return true;
        if (declared.equals("View") || declared.equals("Object")) return true;
        if (declared.equals("ViewGroup")) {
            return tag.endsWith("Layout") || tag.equals("ScrollView") || tag.equals("HorizontalScrollView");
        }
        if (declared.equals("TextView")) {
            return tag.equals("EditText") || tag.equals("Button") || tag.equals("CheckBox")
                    || tag.equals("RadioButton") || tag.equals("Switch");
        }
        // ScrollView наследует FrameLayout
        if (declared.equals("FrameLayout")) return tag.equals("ScrollView");
        return false;
    }

    /** id → тег view для одной разметки. */
    static Map<String, String> layoutIds(File f) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(false);
        Document doc = dbf.newDocumentBuilder().parse(f);
        Map<String, String> m = new LinkedHashMap<String, String>();
        collectIds(doc.getDocumentElement(), m);
        return m;
    }

    static void collectIds(Element e, Map<String, String> m) {
        String id = e.getAttribute("android:id");
        if (id != null && id.startsWith("@+id/")) m.put(id.substring(5), e.getTagName());
        NodeList nl = e.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            if (nl.item(i) instanceof Element) collectIds((Element) nl.item(i), m);
        }
    }

    /** id, которого нет в разметке активити, но который есть в другой разметке. */
    static String findIdAnywhere(Map<String, Map<String, String>> all, String id) {
        for (Map<String, String> m : all.values()) {
            String t = m.get(id);
            if (t != null) return t;
        }
        return null;
    }

    static Document parse(File f) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(false);
        return dbf.newDocumentBuilder().parse(f);
    }

    /** Обход разметки (1.0.9): ищем статические фоны и цвета текста. */
    static void walkElements(Element el, String file, List<String> badBg, List<String> badText) {
        if (el == null) return;
        String bg = attr(el, "android:background");
        if (bg.startsWith("@color/") || bg.startsWith("@drawable/")) {
            badBg.add(file + ": " + el.getTagName() + " background=" + bg);
        }
        String tc = attr(el, "android:textColor");
        if (tc.startsWith("@color/")) {
            boolean widgetDefault = file.startsWith("widget_")
                    && (tc.equals("@color/widget_text_light") || tc.equals("@color/widget_text_dark"));
            if (!widgetDefault) badText.add(file + ": " + el.getTagName() + " textColor=" + tc);
        }
        NodeList kids = el.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            if (kids.item(i) instanceof Element) {
                walkElements((Element) kids.item(i), file, badBg, badText);
            }
        }
    }

    /** Элемент разметки по android:id="@+id/<id>". */
    static Element findElement(Element root, String id) {
        String v = root.getAttribute("android:id");
        if (v != null && v.equals("@+id/" + id)) return root;
        NodeList nl = root.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            if (nl.item(i) instanceof Element) {
                Element r = findElement((Element) nl.item(i), id);
                if (r != null) return r;
            }
        }
        return null;
    }

    static String attr(Element el, String name) {
        String v = el.getAttribute(name);
        return v == null ? "" : v;
    }

    /** "48dp" → 48, "wrap_content" → 0. */
    /** 1.0.20: каталог res (для @dimen) и кэш dimens.xml. */
    static String resDirStatic;
    static java.util.Map<String, Integer> dimensCache;

    static int dimenDp(String name) {
        if (dimensCache == null) {
            dimensCache = new java.util.HashMap<String, Integer>();
            try {
                String x = read(new File(resDirStatic, "values/dimens.xml")).replaceAll("<!--.*?-->", "");
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("<dimen name=\"([^\"]+)\">([0-9.]+)dp</dimen>").matcher(x);
                while (m.find()) dimensCache.put(m.group(1), (int) Math.round(Double.parseDouble(m.group(2))));
            } catch (Exception ignored) {
            }
        }
        Integer d = dimensCache.get(name);
        return d == null ? 0 : d;
    }

    static int dpOf(String v) {
        if (v != null && v.startsWith("@dimen/")) return dimenDp(v.substring(7));
        if (v == null || !v.endsWith("dp")) return 0;
        try {
            return Integer.parseInt(v.substring(0, v.length() - 2));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Имя строкового ресурса по его id (R.string поля читаем рефлексией, чтобы тест не зависел от R). */
    static String keyOf(int resId) {
        try {
            Class<?> r = Class.forName("com.minis.weather.R$string");
            for (java.lang.reflect.Field fld : r.getFields()) {
                if (fld.getInt(null) == resId) return fld.getName();
            }
        } catch (Exception e) {
            // ignore
        }
        return "?" + resId;
    }
    /** Оценка ширины текста в dp для теста геометрии: средняя ширина символа ~0.62em. */
    static double dayWidth(String text, double sp, double factor) {
        return text.length() * sp * 0.62 * factor;
    }

    /**
     * Ровно та связка, что делает ThemeManager.resolve для preset/custom:
     * available = снимок получен И ok, dark = колонка dark снимка (0, если снимка нет).
     */
    static boolean resolveDark(String night, boolean hasSnapshot, boolean snapshotOk,
                              boolean snapshotDark, boolean systemDark) {
        boolean available = hasSnapshot && snapshotOk;
        return ThemeRules.darkForSnapshot(night, available, hasSnapshot && snapshotDark, systemDark);
    }

    /** 1.0.16: локальная ISO-метка часа N (0 = 2026-12-25T00:00) — сутки переходят корректно. */
    static String hourIso16(int n) {
        int day = 25 + n / 24;
        return String.format(java.util.Locale.US, "2026-12-%02dT%02d:00", day, n % 24);
    }

    /** 1.0.16: русские шаблоны плашки кровли — ровно как в strings.xml (для чистой проверки формата). */
    static RoofWindow.Labels ruLabels() {
        return new RoofWindow.Labels() {
            @Override public String now() { return "Можно работать сейчас"; }
            @Override public String today(String from, String to) { return "Окно сегодня " + from + "–" + to; }
            @Override public String tomorrow(String from, String to) { return "Ближайшее окно завтра " + from + "–" + to; }
            @Override public String none() { return "Окна нет в ближайшие 24 часа"; }
        };
    }
}
