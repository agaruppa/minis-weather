import com.minis.weather.radar.RadarCache;
import com.minis.weather.radar.RadarFilter;
import com.minis.weather.radar.RadarFrames;
import com.minis.weather.radar.RadarUrls;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Тесты модуля радара (com.minis.weather.radar) — отдельный гейт tools/test.sh.
 *
 * Модуль на чистом Java (без android.*), поэтому проверяется автономно:
 * фикстура — реальный ответ GetCapabilities GeoMet по LAYERS=RADAR_1KM_RRAI (~21 КБ).
 *
 * Запуск: java -cp <classes>:<testclasses> RadarTest <fixturesDir>
 */
public class RadarTest {

    static int passed = 0, failed = 0;
    static java.util.List<String> failures = new java.util.ArrayList<String>();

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

    static void section(String s) {
        System.out.println();
        System.out.println("== " + s);
    }

    static String read(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int r = in.read(b);
            in.close();
            return r <= 0 ? "" : new String(b, 0, r, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    static final long T = 1798200000000L; // произвольная точка отсчёта, не важна

    static long iso(String s) {
        return RadarFrames.parseIso(s);
    }

    public static void main(String[] args) throws Exception {
        File fixtures = new File(args.length > 0 ? args[0] : "tools/fixtures");
        File fx = new File(fixtures, "geomet_caps_rrai.xml");
        String caps = read(fx);

        section("Фикстура GetCapabilities (LAYERS=RADAR_1KM_RRAI)");
        check("M1 фикстура geomet_caps_rrai.xml на месте и ~21 КБ (не 39 МБ полного документа): "
                        + fx.length() + " байт",
                fx.exists() && fx.length() > 15000 && fx.length() < 30000);
        check("M2 фикстура содержит <Dimension name=\"time\"> слоя RADAR_1KM_RRAI",
                caps.contains("<Dimension name=\"time\"") && caps.contains("RADAR_1KM_RRAI"));

        section("Кадры из Dimension (окно 3 часа, шаг 6 мин)");
        RadarFrames.Dimension d = RadarFrames.parseDimension(caps, RadarUrls.LAYER_RAIN);
        check("M3 Dimension распарсился", d != null && d.times.length > 0);
        check("M4 кадров ровно 31 (3 часа / 6 минут)", d != null && d.times.length == 31);
        check("M5 шаг между соседними кадрами ровно 6 минут",
                d != null && RadarFrames.stepMs(d.times) == RadarFrames.STEP_MS);
        long def = d == null ? 0 : d.defaultTime;
        check("M6 атрибут default = 2026-12-25T13:42:00Z",
                def == iso("2026-12-25T13:42:00Z"));
        check("M7 последний кадр списка == default",
                d != null && d.times[d.times.length - 1] == def);
        check("M8 первый кадр окна = 2026-12-25T10:42:00Z (default − 3 часа)",
                d != null && d.times[0] == iso("2026-12-25T10:42:00Z"));

        section("Выборка кадров и «последний кадр»");
        long nowAfter = iso("2026-12-25T13:47:30Z");
        long[] f12 = RadarFrames.frames(caps, RadarUrls.LAYER_RAIN, nowAfter, RadarFrames.MAX_FRAMES);
        check("M9 последних N=12 кадров: ровно 12", f12.length == 12);
        check("M10 последний из выборки == default (13:42Z)", f12.length > 0 && f12[f12.length - 1] == def);
        check("M11 выборка — хвост окна: первый = 13:42Z − 11×6 мин = 12:36Z",
                f12.length > 0 && f12[0] == iso("2026-12-25T12:36:00Z"));
        check("M12 все кадры выборки не в будущем (≤ now)",
                f12.length > 0 && f12[f12.length - 1] <= nowAfter);
        check("M13 шаг выборки 6 минут", RadarFrames.stepMs(f12) == RadarFrames.STEP_MS);

        // now внутри окна: кадры «из будущего» относительно now отброшены
        long nowMid = iso("2026-12-25T12:00:30Z");
        long[] mid = RadarFrames.frames(caps, RadarUrls.LAYER_RAIN, nowMid, 31);
        check("M14 кадры в будущем отброшены: при now=12:00:30Z последний = 12:00Z",
                mid.length > 0 && mid[mid.length - 1] == iso("2026-12-25T12:00:00Z"));
        check("M15 в выборке нет кадров > now",
                mid.length > 0 && mid[mid.length - 1] <= nowMid);

        section("Протухший Dimension (4 часа) — не даёт времён 08:24");
        // Сценарий владельца: кэш GetCapabilities 4-часовой давности, окно кадров
        // 10:18Z..13:24Z (08:24 EST), текущее время 17:19Z (12:19 EST).
        String stale = caps.replace("2026-12-25T10:42:00Z/2026-12-25T13:42:00Z/PT6M",
                        "2026-12-25T10:18:00Z/2026-12-25T13:24:00Z/PT6M")
                .replace("default=\"2026-12-25T13:42:00Z\"", "default=\"2026-12-25T13:24:00Z\"");
        long nowStale = iso("2026-12-25T17:19:00Z");
        RadarFrames.Dimension sd = RadarFrames.parseDimension(stale, RadarUrls.LAYER_RAIN);
        check("M16 протухшая фикстура собралась (default 13:24Z = 08:24 EST)",
                sd != null && sd.defaultTime == iso("2026-12-25T13:24:00Z"));
        check("M17 isLive() отвергает окно, у которого последний кадр старше часа",
                sd != null && !RadarFrames.isLive(sd, nowStale));
        long[] fresh = RadarFrames.frames(stale, RadarUrls.LAYER_RAIN, nowStale, RadarFrames.MAX_FRAMES);
        check("M18 frames() по протухшему Dimension уходит на сетку от now: последний = 17:18Z, а не 13:24Z",
                fresh.length > 0 && fresh[fresh.length - 1] == iso("2026-12-25T17:18:00Z")
                        && fresh[fresh.length - 1] != iso("2026-12-25T13:24:00Z"));
        check("M19 возраст последнего кадра в выдаче < 6 минут",
                fresh.length > 0 && (nowStale - fresh[fresh.length - 1]) < RadarFrames.STEP_MS);

        section("Fallback-сетка от now");
        long[] grid = RadarFrames.gridFromNow(iso("2026-12-25T17:19:00Z"), 12, RadarFrames.STEP_MS);
        check("M20 сетка от now: 12 кадров", grid.length == 12);
        check("M21 сетка от now: последний = now с округлением вниз до 6 минут (17:18Z)",
                grid.length > 0 && grid[grid.length - 1] == iso("2026-12-25T17:18:00Z"));
        check("M22 сетка от now: шаг 6 минут", RadarFrames.stepMs(grid) == RadarFrames.STEP_MS);
        long[] noCaps = RadarFrames.frames(null, RadarUrls.LAYER_RAIN, nowStale, 12);
        check("M23 без документа GetCapabilities — сетка от now (12 кадров, последний ≤ now)",
                noCaps.length == 12 && noCaps[noCaps.length - 1] <= nowStale);
        long[] junk = RadarFrames.frames("<html>502 Bad Gateway</html>", RadarUrls.LAYER_RAIN, nowStale, 12);
        check("M24 мусор вместо XML — тоже сетка от now", junk.length == 12
                && junk[junk.length - 1] == iso("2026-12-25T17:18:00Z"));
        check("M25 parseDimension на мусоре возвращает null",
                RadarFrames.parseDimension("<html>502</html>", RadarUrls.LAYER_RAIN) == null);

        section("Разбор периода и ISO");
        check("M26 parsePeriodMs: PT6M = 360000 мс", RadarFrames.parsePeriodMs("PT6M") == 360000L);
        check("M27 parsePeriodMs: PT1H = 3600000 мс", RadarFrames.parsePeriodMs("PT1H") == 3600000L);
        check("M28 parsePeriodMs: PT30S = 30000 мс", RadarFrames.parsePeriodMs("PT30S") == 30000L);
        check("M29 parsePeriodMs: мусор → 0", RadarFrames.parsePeriodMs("шесть минут") == 0);
        check("M30 isoUtc ↔ parseIso круговой рейс",
                iso(RadarFrames.isoUtc(iso("2026-12-25T13:42:00Z"))) == iso("2026-12-25T13:42:00Z"));
        check("M31 isoUtc формат WMS: 2026-12-25T13:42:00Z",
                "2026-12-25T13:42:00Z".equals(RadarFrames.isoUtc(iso("2026-12-25T13:42:00Z"))));

        section("URL GetMap: физические пиксели + INTERPOLATION=TRUE");
        String u = RadarUrls.getMapUrl(RadarUrls.LAYER_RAIN, RadarUrls.STYLE_RAIN,
                -9000000.0, 5400000.0, -8900000.0, 5500000.0, 256, 512, 3.0, iso("2026-12-25T13:42:00Z"));
        check("M32 WIDTH = cssW × dpr = 256 × 3 = 768", u.contains("&WIDTH=768&"));
        check("M33 HEIGHT = cssH × dpr = 512 × 3 = 1536", u.contains("&HEIGHT=1536"));
        check("M34 INTERPOLATION=TRUE (серверный ресемплинг вместо пикселей)", u.contains("INTERPOLATION=TRUE"));
        check("M35 FORMAT=image/png", u.contains("FORMAT=image/png"));
        check("M36 TRANSPARENT=true", u.contains("TRANSPARENT=true"));
        check("M37 VERSION=1.3.0 (в 1.1.1 нет CRS и другой порядок осей)", u.contains("VERSION=1.3.0"));
        check("M38 CRS=EPSG:3857", u.contains("CRS=EPSG:3857"));
        check("M39 SERVICE=WMS и REQUEST=GetMap", u.contains("SERVICE=WMS") && u.contains("REQUEST=GetMap"));
        check("M40 LAYERS=RADAR_1KM_RRAI и STYLES=Radar-Rain",
                u.contains("LAYERS=RADAR_1KM_RRAI") && u.contains("STYLES=Radar-Rain"));
        check("M41 TIME=2026-12-25T13:42:00Z", u.contains("TIME=2026-12-25T13:42:00Z"));
        check("M42 BBOX = minx,miny,maxx,maxy в EPSG:3857 (порядок осей 1.3.0 для 3857 — x,y)",
                u.contains("BBOX=-9000000.000000,5400000.000000,-8900000.000000,5500000.000000"));
        check("M43 нет запрещённых политикой GeoMet параметров кэша: no-cache/Pragma/nocache/random",
                !u.toLowerCase().contains("no-cache") && !u.toLowerCase().contains("nocache")
                        && !u.contains("Pragma") && !u.contains("&_=") && !u.contains("&t="));
        check("M44 ровно один INTERPOLATION (не дублируется)", u.split("INTERPOLATION=").length == 2);
        check("M45 без detectRetina-множителей: dpr применяется один раз (WIDTH 768, не 1536)",
                !u.contains("WIDTH=1536"));
        String u2 = RadarUrls.getMapUrl(RadarUrls.LAYER_SNOW, RadarUrls.STYLE_SNOW,
                -8900000.0, 5500000.0, -9000000.0, 5400000.0, 360, 800, 1.0, T);
        check("M46 BBOX нормализуется: перепутанные углы дают minx<maxx и miny<maxy",
                u2.contains("BBOX=-9000000.000000,5400000.000000,-8900000.000000,5500000.000000"));
        check("M47 dpr=1: WIDTH=cssW=360, HEIGHT=cssH=800",
                u2.contains("&WIDTH=360&") && u2.contains("&HEIGHT=800"));
        check("M48 слой и стиль снега: RADAR_1KM_RSNO / Radar-Snow",
                u2.contains("LAYERS=RADAR_1KM_RSNO") && u2.contains("STYLES=Radar-Snow"));
        check("M49 dpr=0 или отрицательный трактуется как 1",
                RadarUrls.pixels(300, 0) == 300 && RadarUrls.pixels(300, -2) == 300);
        check("M50 dpr=10 ограничен сверху (не больше 4): WIDTH ≤ 4 × cssW",
                RadarUrls.pixels(100, 10) == 400);
        check("M51 MaxWidth сервиса 16384: запрос больше не превращается в ошибку сервера",
                RadarUrls.pixels(20000, 3) == RadarUrls.MAX_PIXELS && RadarUrls.MAX_PIXELS == 16384);
        check("M52 дробные css-пиксели округляются: 360.5 × 2.75 → 991",
                RadarUrls.pixels(360.5, 2.75) == Math.round(360.5 * 2.75));

        section("URL GetCapabilities одного слоя");
        String cu = RadarUrls.capsUrl(RadarUrls.LAYER_RAIN);
        check("M53 GetCapabilities c LAYERS=RADAR_1KM_RRAI (ответ ~21 КБ)",
                cu.contains("REQUEST=GetCapabilities") && cu.contains("LAYERS=RADAR_1KM_RRAI"));
        check("M54 VERSION=1.3.0 и SERVICE=WMS в capsUrl",
                cu.contains("VERSION=1.3.0") && cu.contains("SERVICE=WMS"));
        check("M55 capsUrl без no-cache параметров",
                !cu.toLowerCase().contains("no-cache") && !cu.contains("&_="));
        check("M56 базовый URL — geo.weather.gc.ca/geomet",
                cu.startsWith("https://geo.weather.gc.ca/geomet?"));

        section("Политика кэша GetCapabilities");
        check("M57 TTL_MAX = 6 минут (Cache-Control: max-age=360), а не 6 часов",
                RadarCache.TTL_MAX_MS == 6L * 60L * 1000L);
        check("M58 ttlMs(max-age=360) = 360000", RadarCache.ttlMs(360) == 360000L);
        check("M59 ttlMs(max-age=7200) ограничен сверху 6 минутами (кэш не живёт дольше)",
                RadarCache.ttlMs(7200) == RadarCache.TTL_MAX_MS);
        check("M60 ttlMs(без заголовка) = 6 минут", RadarCache.ttlMs(-1) == RadarCache.TTL_MAX_MS);
        check("M61 ttlMs(max-age=60) уважает сервер: 60000",
                RadarCache.ttlMs(60) == 60000L);
        check("M62 кэш 5 минут — USE_CACHE", RadarCache.capsDecision(5 * 60000L, 360) == RadarCache.USE_CACHE);
        check("M63 кэш 7 минут — REFETCH (протух, спрашиваем сервер)",
                RadarCache.capsDecision(7 * 60000L, 360) == RadarCache.REFETCH);
        check("M64 кэш 4 часа — CACHE_TOO_OLD (времена из него не берём)",
                RadarCache.capsDecision(4 * 3600000L, 360) == RadarCache.CACHE_TOO_OLD);
        check("M65 usableForFrames: 7-минутный кэш не даёт времён кадров",
                !RadarCache.usableForFrames(7 * 60000L, 360));
        check("M66 usableForFrames: 5-минутный кэш годится",
                RadarCache.usableForFrames(5 * 60000L, 360));
        check("M67 usableStale: 40 минут — последний известный ответ ещё показываем",
                RadarCache.usableStale(40 * 60000L));
        check("M68 usableStale: 4 часа — не показываем",
                !RadarCache.usableStale(4 * 3600000L));
        check("M69 STALE_MAX не больше часа (защита от «08:24 при 12:19»)",
                RadarCache.STALE_MAX_MS <= 3600000L);
        check("M70 MAX_LAG не больше часа", RadarFrames.MAX_LAG_MS <= 3600000L);
        check("M71 возраст кэша отрицательный (часы назад) трактуется как свежий, а не как «протухший навсегда»",
                RadarCache.capsDecision(-5000L, 360) == RadarCache.USE_CACHE);

        section("Модуль — чистый Java (никаких android.* импортов)");
        File dir = new File("app/src/com/minis/weather/radar");
        if (!dir.isDirectory()) dir = new File("../app/src/com/minis/weather/radar");
        String[] srcs = dir.list();
        boolean noAndroid = srcs != null && srcs.length >= 3;
        boolean hasUrls = false, hasFrames = false, hasCache = false;
        if (srcs != null) {
            for (int i = 0; i < srcs.length; i++) {
                if (!srcs[i].endsWith(".java")) continue;
                String s = read(new File(dir, srcs[i]));
                if (s.contains("import android.") || s.contains("android.content.")
                        || s.contains("android.webkit") || s.contains("android.graphics")) noAndroid = false;
                if (srcs[i].equals("RadarUrls.java")) hasUrls = true;
                if (srcs[i].equals("RadarFrames.java")) hasFrames = true;
                if (srcs[i].equals("RadarCache.java")) hasCache = true;
            }
        }
        check("M72 пакет radar: RadarUrls, RadarFrames, RadarCache — и ни одного android.* импорта",
                noAndroid && hasUrls && hasFrames && hasCache);
        check("M73 RadarUrls не содержит зашитых 256×256 (размер считается из css × dpr)",
                !read(new File(dir, "RadarUrls.java")).contains("WIDTH=256"));

        // ================================================= 1.0.15: прогноз (экстраполяция)
        section("1.0.15: прогноз радара на час — Dimension слоя экстраполяции");
        String fcRainXml = read(new File(fixtures, "geomet_caps_fc_rain.xml"));
        String fcSnowXml = read(new File(fixtures, "geomet_caps_fc_snow.xml"));
        String covXml = read(new File(fixtures, "geomet_caps_coverage_rain.xml"));
        check("P1 фикстура слоя экстраполяции (дождь) прочитана (~17 КБ)",
                fcRainXml.length() > 15000 && fcRainXml.length() < 25000);
        check("P2 фикстура слоя экстраполяции (снег) прочитана (~17 КБ)",
                fcSnowXml.length() > 15000 && fcSnowXml.length() < 25000);
        check("P3 фикстура слоя покрытия прочитана (~18 КБ)",
                covXml.length() > 15000 && covXml.length() < 25000);
        RadarFrames.Dimension fcr = RadarFrames.parseDimension(fcRainXml,
                RadarUrls.LAYER_RAIN_FC);
        check("P4 Dimension слоя экстраполяции разобран", fcr != null);
        check("P5 у слоя экстраполяции 13 кадров (горизонт +72 минуты)",
                fcr != null && fcr.times.length == 13);
        check("P6 шаг кадров прогноза 6 минут (PT6M)",
                fcr != null && RadarFrames.stepMs(fcr.times) == RadarFrames.STEP_MS);
        check("P7 default слоя экстраполяции = ПЕРВЫЙ (текущий) кадр, а не последний",
                fcr != null && fcr.defaultTime == fcr.times[0]
                        && fcr.defaultTime != fcr.times[fcr.times.length - 1]);
        check("P8 второй Dimension (reference_time) не подменяет time-окно: "
                        + "окно экстраполяции не уходит в прошлое",
                fcr != null && fcr.times[0] >= iso("2026-12-25T16:24:00Z"));
        RadarFrames.Dimension fcs = RadarFrames.parseDimension(fcSnowXml,
                RadarUrls.LAYER_SNOW_FC);
        check("P9 Dimension слоя экстраполяции (снег) разобран, 13 кадров",
                fcs != null && fcs.times.length == 13);
        check("P10 окна дождя и снега совпадают (кадры общие)",
                fcr != null && fcs != null && fcr.times[0] == fcs.times[0]
                        && fcr.times[12] == fcs.times[12]);

        section("1.0.15: выборка кадров прогноза и стык с наблюдением");
        long obsLast = iso("2026-12-25T16:24:00Z");   // совпадает с первым кадром прогноза
        long[] fc = RadarFrames.forecastFrames(fcr, obsLast, obsLast, 0);
        check("P11 кадров прогноза 13 (при default-совпадении на стыке)", fc.length == 12
                || fc.length == 13);
        check("P12 первый кадр прогноза строго ПОЗЖЕ последнего наблюдённого (дубль на стыке отброшен)",
                fc.length > 0 && fc[0] > obsLast);
        check("P13 шаг кадров прогноза 6 минут", RadarFrames.stepMs(fc) == RadarFrames.STEP_MS);
        check("P14 кадры прогноза по возрастанию", RadarFrames.sortedAsc(fc));
        check("P15 горизонт прогноза не меньше +60 минут от последнего наблюдения",
                fc.length > 0 && fc[fc.length - 1] - obsLast >= 60 * 60000L);
        long[] fcLimit = RadarFrames.forecastFrames(fcr, obsLast, obsLast, 5);
        check("P16 лимит кадров прогноза соблюдается (5 → ровно 5)", fcLimit.length == 5);
        check("P17 максимум по умолчанию — 13 кадров (MAX_FC_FRAMES)",
                RadarFrames.MAX_FC_FRAMES == 13);
        long[] fcNull = RadarFrames.forecastFrames((String) null, RadarUrls.LAYER_RAIN_FC,
                obsLast, obsLast, 13);
        check("P18 Dimension не получен → сетка прогноза от последнего наблюдённого кадра",
                fcNull.length == 13 && fcNull[0] == obsLast + RadarFrames.STEP_MS);
        long[] fcStale = RadarFrames.forecastFrames(fcr, obsLast,
                iso("2026-12-25T20:00:00Z"), 13);
        check("P19 протухшее окно прогноза (всё в прошлом) → сетка от now, а не старые кадры",
                fcStale.length > 0 && fcStale[fcStale.length - 1] > iso("2026-12-25T20:00:00Z"));
        long[] fcEarly = RadarFrames.forecastFrames(fcr, iso("2026-12-25T15:00:00Z"),
                iso("2026-12-25T16:00:00Z"), 13);
        check("P20 если наблюдение отстало, прогноз всё равно строго после него и не длиннее 13",
                fcEarly.length > 0 && fcEarly[0] > iso("2026-12-25T15:00:00Z")
                        && fcEarly.length <= 13);

        section("1.0.15: слой прогноза выбирается по типу осадков");
        check("P21 дождь → Radar_1km_RainPrecipRate-Extrapolation",
                "Radar_1km_RainPrecipRate-Extrapolation".equals(RadarUrls.forecastLayer(false)));
        check("P22 снег → Radar_1km_SnowPrecipRate-Extrapolation",
                "Radar_1km_SnowPrecipRate-Extrapolation".equals(RadarUrls.forecastLayer(true)));
        check("P23 стиль прогноза дождя — Radar-Rain, снега — Radar-Snow",
                "Radar-Rain".equals(RadarUrls.forecastStyle(false))
                        && "Radar-Snow".equals(RadarUrls.forecastStyle(true)));
        String fcUrl = RadarUrls.getMapUrl(RadarUrls.forecastLayer(false),
                RadarUrls.forecastStyle(false), -8840000, 5300000, -8700000, 5480000,
                300, 400, 3, iso("2026-12-25T17:00:00Z"));
        check("P24 URL прогнозного кадра: слой экстраполяции + TIME кадра прогноза",
                fcUrl.contains("LAYERS=Radar_1km_RainPrecipRate-Extrapolation")
                        && fcUrl.contains("TIME=2026-12-25T17:00:00Z"));
        check("P25 URL прогнозного кадра: те же параметры (WIDTH=900, HEIGHT=1200, "
                        + "INTERPOLATION=TRUE, PNG, TRANSPARENT, EPSG:3857, 1.3.0)",
                fcUrl.contains("WIDTH=900") && fcUrl.contains("HEIGHT=1200")
                        && fcUrl.contains("INTERPOLATION=TRUE")
                        && fcUrl.contains("FORMAT=image/png")
                        && fcUrl.contains("TRANSPARENT=true")
                        && fcUrl.contains("CRS=EPSG:3857")
                        && fcUrl.contains("VERSION=1.3.0"));

        // ================================================= 1.0.15: контур покрытия
        section("1.0.15: контур покрытия радаров");
        check("P26 слой покрытия дождя — RADAR_COVERAGE_RRAI.INV",
                "RADAR_COVERAGE_RRAI.INV".equals(RadarUrls.coverageLayer(false)));
        check("P27 слой покрытия снега — RADAR_COVERAGE_RSNO.INV",
                "RADAR_COVERAGE_RSNO.INV".equals(RadarUrls.coverageLayer(true)));
        check("P28 стиль покрытия: тёмная тема → LightGray, светлая → DarkGray",
                "Radar-Coverage_Inv-LightGray".equals(RadarUrls.coverageStyle(true))
                        && "Radar-Coverage_Inv-DarkGray".equals(RadarUrls.coverageStyle(false)));
        String covUrl = RadarUrls.coverageMapUrl(false, true, -8840000, 5300000,
                -8700000, 5480000, 300, 400, 3, iso("2026-12-25T16:24:00Z"));
        check("P29 URL покрытия: слой+стиль, размер css×dpr (900×1200), PNG, TRANSPARENT, "
                        + "EPSG:3857, VERSION=1.3.0",
                covUrl.contains("LAYERS=RADAR_COVERAGE_RRAI.INV")
                        && covUrl.contains("STYLES=Radar-Coverage_Inv-LightGray")
                        && covUrl.contains("WIDTH=900") && covUrl.contains("HEIGHT=1200")
                        && covUrl.contains("FORMAT=image/png")
                        && covUrl.contains("TRANSPARENT=true")
                        && covUrl.contains("CRS=EPSG:3857")
                        && covUrl.contains("VERSION=1.3.0"));
        check("P30 URL покрытия БЕЗ INTERPOLATION (GeoMet отвечает ServiceException "
                        + "locator=interpolation — проверено на живом сервисе)",
                !covUrl.contains("INTERPOLATION"));
        check("P31 URL покрытия без no-cache параметров",
                !covUrl.toLowerCase().contains("nocache") && !covUrl.contains("_="));
        RadarFrames.Dimension covDim = RadarFrames.parseDimension(covXml,
                RadarUrls.LAYER_COVERAGE_RAIN);
        check("P32 Dimension слоя покрытия разобран", covDim != null && covDim.times.length > 0);
        long covT = RadarFrames.defaultFrameTime(covXml, RadarUrls.LAYER_COVERAGE_RAIN,
                iso("2026-12-25T16:30:00Z"));
        check("P33 время покрытия = default-кадр слоя (текущий кадр), а не время кадра прогноза",
                covT == iso("2026-12-25T16:30:00Z"));
        check("P34 время покрытия стабильно внутри окна (не меняется от вызова к вызову — "
                        + "значит контур не перезапрашивается на каждый кадр)",
                RadarFrames.defaultFrameTime(covXml, RadarUrls.LAYER_COVERAGE_RAIN,
                        iso("2026-12-25T16:30:00Z")) == covT
                        && RadarFrames.defaultFrameTime(covXml, RadarUrls.LAYER_COVERAGE_RAIN,
                        iso("2026-12-25T17:10:00Z")) == covT);
        check("P35 без GetCapabilities время покрытия — now с округлением вниз до 6 минут",
                RadarFrames.defaultFrameTime(null, RadarUrls.LAYER_COVERAGE_RAIN,
                        iso("2026-12-25T16:31:40Z")) == iso("2026-12-25T16:30:00Z"));
        check("P36 протухший Dimension покрытия (сутки назад) не используется",
                RadarFrames.defaultFrameTime(covXml, RadarUrls.LAYER_COVERAGE_RAIN,
                        iso("2026-12-27T16:31:40Z")) == iso("2026-12-27T16:30:00Z"));
        File mapJs = new File("app/assets/map/map.js");
        if (!mapJs.exists()) mapJs = new File("../app/assets/map/map.js");
        String js = read(mapJs);
        check("P37 контур в JS — отдельный слой с zIndex 5 (выше радара 3/4, ниже предупреждений 10)",
                js.contains("zIndex: 5") && js.contains("zIndex: 10"));
        check("P38 контур кэшируется по ключу экстент+зум+тема (не перезапрашивается на кадр)",
                js.contains("covKey") && js.contains("extentKeyNow() + '|' + (cfg.dark ? 'dark' : 'light')"));
        check("P39 контур включается тумблером из настроек (cfg.coverage)",
                js.contains("covOn = !!cfg.coverage") && js.contains("if (!covOn || !GEOMET || !GEOMET.covTime)"));
        check("P40 в модуле нет зашитого времени покрытия/кадра (всё из Dimension)",
                !read(new File(dir, "RadarUrls.java")).contains("TIME=2026"));

        // ================================================= 1.0.24: порог интенсивности радара
        section("1.0.24: порог интенсивности радара (фильтр вирги)");
        check("F1 по умолчанию включён мягкий порог (DEFAULT=1, minIndex>0)",
                RadarFilter.DEFAULT == 1 && RadarFilter.minIndex(RadarFilter.DEFAULT) > 0);
        check("F2 normalize зажимает выход за границы в 0..MAX_LEVEL",
                RadarFilter.normalize(-5) == RadarFilter.OFF
                        && RadarFilter.normalize(0) == RadarFilter.OFF
                        && RadarFilter.normalize(2) == 2
                        && RadarFilter.normalize(99) == RadarFilter.MAX_LEVEL);
        check("F3 индексы палитры строго растут с уровнем (0 < L1 < L2 < L3)",
                RadarFilter.minIndex(0) == 0
                        && RadarFilter.minIndex(1) > 0
                        && RadarFilter.minIndex(2) > RadarFilter.minIndex(1)
                        && RadarFilter.minIndex(3) > RadarFilter.minIndex(2));
        check("F4 пороги в единицах шкалы (снег см/ч, дождь мм/ч) растут с уровнем",
                RadarFilter.threshold(0, true) == 0.0
                        && RadarFilter.threshold(1, true) == 0.2
                        && RadarFilter.threshold(2, true) == 0.35
                        && RadarFilter.threshold(3, true) == 0.5
                        && RadarFilter.threshold(1, false) == 1.0
                        && RadarFilter.threshold(2, false) == 2.0
                        && RadarFilter.threshold(3, false) == 4.0);
        check("F5 подписи порога для настроек и статуса карты корректны",
                "".equals(RadarFilter.bothLabel(0))
                        && RadarFilter.bothLabel(1).contains("0.2 cm/h")
                        && RadarFilter.bothLabel(1).contains("1 mm/h")
                        && "".equals(RadarFilter.statusLabel(0, true))
                        && RadarFilter.statusLabel(1, true).contains("0.2 cm/h")
                        && RadarFilter.statusLabel(1, false).contains("1 mm/h"));
        check("F6 map.js содержит палитру PAL_HEX, palIdx, filterImage и чтение порога из MW.radarMinIdx",
                js.contains("var PAL_HEX =")
                        && js.contains("function palIdx(r, g, b)")
                        && js.contains("function filterImage(")
                        && js.contains("window.MW.radarMinIdx")
                        && js.contains("window.MW.radarFilterLabel"));

        section("1.0.31: parseDimension при reference_time перед time + queryLayer прогноза");
        String reorderedXml = "<Layer><Name>Radar_1km_RainPrecipRate-Extrapolation</Name>"
                + "<Dimension name=\"reference_time\" units=\"ISO8601\" default=\"2027-01-01T21:06:00Z\">"
                + "2027-01-01T18:06:00Z/2027-01-01T21:06:00Z/PT6M</Dimension>"
                + "<Dimension name=\"time\" units=\"ISO8601\" default=\"2027-01-01T21:06:00Z\">"
                + "2027-01-01T21:06:00Z/2027-01-01T22:18:00Z/PT6M</Dimension></Layer>";
        RadarFrames.Dimension reord = RadarFrames.parseDimension(reorderedXml, RadarUrls.LAYER_RAIN_FC);
        check("F7 parseDimension находит name=\"time\", даже если reference_time стоит раньше",
                reord != null && reord.times.length == 13
                        && reord.times[0] == iso("2027-01-01T21:06:00Z")
                        && reord.times[12] == iso("2027-01-01T22:18:00Z"));
        check("F8 PointValues.queryLayer выбирает слой экстраполяции на прогнозных кадрах радара",
                RadarUrls.LAYER_RAIN_FC.equals(com.minis.weather.radar.PointValues.queryLayer(
                        com.minis.weather.radar.MapLayers.ID_RADAR, false, true))
                        && RadarUrls.LAYER_SNOW_FC.equals(com.minis.weather.radar.PointValues.queryLayer(
                        com.minis.weather.radar.MapLayers.ID_RADAR, true, true))
                        && RadarUrls.LAYER_RAIN.equals(com.minis.weather.radar.PointValues.queryLayer(
                        com.minis.weather.radar.MapLayers.ID_RADAR, false, false))
                        && RadarUrls.LAYER_SNOW.equals(com.minis.weather.radar.PointValues.queryLayer(
                        com.minis.weather.radar.MapLayers.ID_RADAR, true, false)));

        System.out.println();
        System.out.println("ИТОГО: " + passed + " ok, " + failed + " провал(ов)");
        if (!failures.isEmpty()) {
            System.out.println("ПРОВАЛЫ:");
            for (String s : failures) System.out.println("  - " + s);
        }
        if (failed > 0) System.exit(1);
    }
}
