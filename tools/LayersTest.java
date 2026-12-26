import com.minis.weather.radar.LegendUrls;
import com.minis.weather.radar.MapLayers;
import com.minis.weather.radar.PointValues;
import com.minis.weather.radar.RadarFrames;
import com.minis.weather.radar.RadarUrls;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Тесты слоёв карты 1.0.16 (com.minis.weather.radar.MapLayers + правила GeoMet) —
 * отдельный гейт tools/test.sh (как RadarTest). Модуль на чистом Java.
 *
 * Фикстуры — реальные ответы GetCapabilities GeoMet (по одному слою, 13–21 КБ):
 * geomet_caps_wind/gust/precip/lightning/alerts.xml.
 *
 * Запуск: java -cp <classes>:<testclasses> LayersTest <fixturesDir>
 */
public class LayersTest {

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

    static long iso(String s) {
        return RadarFrames.parseIso(s);
    }

    static final long HOUR = 3600L * 1000L;
    static final long MIN10 = 600L * 1000L;

    public static void main(String[] args) throws Exception {
        File fixtures = new File(args.length > 0 ? args[0] : "tools/fixtures");
        String windXml = read(new File(fixtures, "geomet_caps_wind.xml"));
        String gustXml = read(new File(fixtures, "geomet_caps_gust.xml"));
        String precXml = read(new File(fixtures, "geomet_caps_precip.xml"));
        String ltgXml = read(new File(fixtures, "geomet_caps_lightning.xml"));
        String alrXml = read(new File(fixtures, "geomet_caps_alerts.xml"));

        section("Реестр слоёв (MapLayers)");
        MapLayers.Spec[] all = MapLayers.all();
        check("R1 слоёв 6 (радар + 5 новых)", all.length == 6);
        check("R2 первый в списке — «Радар» (по умолчанию, как в 1.0.15)",
                all[0].id.equals(MapLayers.ID_RADAR) && all[0].radar);
        check("R3 normalize(null) → radar (старые prefs без выбора слоя)",
                MapLayers.normalize(null).equals("radar"));
        check("R4 normalize(\"xxx\") → radar (мусор в prefs не ломает карту)",
                MapLayers.normalize("xxx").equals("radar"));
        check("R5 isValid: wind/gust/precip/lightning/alerts — да, radar2 — нет",
                MapLayers.isValid("wind") && MapLayers.isValid("gust") && MapLayers.isValid("precip")
                        && MapLayers.isValid("lightning") && MapLayers.isValid("alerts")
                        && !MapLayers.isValid("radar2"));
        check("R6 «Ветер» — HRDPS.CONTINENTAL_WSPD (Wind speed at 10m), стиль WINDSPEEDKMH-LINEAR",
                MapLayers.byId("wind").layer.equals("HRDPS.CONTINENTAL_WSPD")
                        && MapLayers.byId("wind").style.equals("WINDSPEEDKMH-LINEAR"));
        check("R7 «Порывы» — HRDPS.CONTINENTAL_WGE, стиль GUST_MS2KMH-LINEAR",
                MapLayers.byId("gust").layer.equals("HRDPS.CONTINENTAL_WGE")
                        && MapLayers.byId("gust").style.equals("GUST_MS2KMH-LINEAR"));
        check("R8 «Осадки» — HRDPS.CONTINENTAL.DIAG_PR_PT1H (1 час), стиль PRECIPMM-LINEAR",
                MapLayers.byId("precip").layer.equals("HRDPS.CONTINENTAL.DIAG_PR_PT1H")
                        && MapLayers.byId("precip").style.equals("PRECIPMM-LINEAR"));
        check("R9 «Молнии» — Lightning_2.5km_Density, стиль Lightning",
                MapLayers.byId("lightning").layer.equals("Lightning_2.5km_Density")
                        && MapLayers.byId("lightning").style.equals("Lightning"));
        check("R10 «Предупреждения» — Current-Alerts, стиль Current-Alerts",
                MapLayers.byId("alerts").layer.equals("Current-Alerts")
                        && MapLayers.byId("alerts").style.equals("Current-Alerts"));
        check("R11 id не совпадают с именами слоёв GeoMet (id — короткие ключи prefs)",
                !MapLayers.byId("wind").id.equals(MapLayers.byId("wind").layer));

        section("Правила GeoMet по параметрам запроса");
        int interpNew = 0;
        for (int i = 0; i < all.length; i++) {
            if (!all[i].radar && all[i].interpolation) interpNew++;
        }
        check("R12 INTERPOLATION=TRUE разрешён ТОЛЬКО радару (у 5 новых слоёв — нет)", interpNew == 0);
        check("R13 allowsInterpolation: радарный слой GeoMet — да, HRDPS/молнии/предупреждения — нет",
                MapLayers.allowsInterpolation(RadarUrls.LAYER_RAIN)
                        && !MapLayers.allowsInterpolation("HRDPS.CONTINENTAL_WSPD")
                        && !MapLayers.allowsInterpolation("Lightning_2.5km_Density")
                        && !MapLayers.allowsInterpolation("Current-Alerts"));
        check("R14 allowsInterpolation покрытия — нет (RADAR_COVERAGE_RRAI/ RSNO)",
                !MapLayers.allowsInterpolation(RadarUrls.coverageLayer(false))
                        && !MapLayers.allowsInterpolation(RadarUrls.coverageLayer(true)));
        check("R15 TIME не передаётся предупреждениям (Current-Alerts — живой слой)",
                !MapLayers.usesTime("Current-Alerts") && !MapLayers.byId("alerts").useTime);
        check("R16 TIME передаётся HRDPS и молниям",
                MapLayers.usesTime("HRDPS.CONTINENTAL_WSPD")
                        && MapLayers.usesTime("HRDPS.CONTINENTAL.DIAG_PR_PT1H")
                        && MapLayers.usesTime("Lightning_2.5km_Density"));
        check("R17 шаг по умолчанию: HRDPS — 1 час, молнии — 10 мин, предупреждения — без времени",
                MapLayers.defaultStepMs("HRDPS.CONTINENTAL_WSPD") == HOUR
                        && MapLayers.defaultStepMs("Lightning_2.5km_Density") == MIN10
                        && MapLayers.defaultStepMs("Current-Alerts") == 0);
        String nWind = MapLayers.capsName("HRDPS.CONTINENTAL_WSPD");
        String nLtg = MapLayers.capsName("Lightning_2.5km_Density");
        check("R18 имя кэша GetCapabilities: geomet_caps_l_hrdps_continental_wspd / "
                        + "geomet_caps_l_lightning_2_5km_density",
                nWind.equals("geomet_caps_l_hrdps_continental_wspd")
                        && nLtg.equals("geomet_caps_l_lightning_2_5km_density"));
        boolean uniq = true;
        for (int i = 0; i < all.length; i++) {
            for (int j = i + 1; j < all.length; j++) {
                if (MapLayers.capsName(all[i].layer).equals(MapLayers.capsName(all[j].layer))) uniq = false;
            }
        }
        check("R19 кэш GetCapabilities у каждого слоя свой (имена не сталкиваются)", uniq);

        section("Dimension новых слоёв (живые GetCapabilities в фикстурах)");
        RadarFrames.Dimension dw = RadarFrames.parseDimension(windXml, "HRDPS.CONTINENTAL_WSPD");
        check("D1 ветер: Dimension распарсился, 49 кадров (12:00Z 25-го … 12:00Z 27-го, PT1H)",
                dw != null && dw.times.length == 49 && dw.stepMs == HOUR);
        check("D2 ветер: default = 2026-12-25T17:00:00Z",
                dw != null && dw.defaultTime == iso("2026-12-25T17:00:00Z"));
        RadarFrames.Dimension dg = RadarFrames.parseDimension(gustXml, "HRDPS.CONTINENTAL_WGE");
        check("D3 порывы: 49 кадров, шаг 1 час, default 17:00Z",
                dg != null && dg.times.length == 49 && dg.stepMs == HOUR
                        && dg.defaultTime == iso("2026-12-25T17:00:00Z"));
        RadarFrames.Dimension dp = RadarFrames.parseDimension(precXml, "HRDPS.CONTINENTAL.DIAG_PR_PT1H");
        check("D4 осадки: 48 кадров (13:00Z 25-го … 12:00Z 27-го), шаг 1 час, default 17:00Z",
                dp != null && dp.times.length == 48 && dp.stepMs == HOUR
                        && dp.defaultTime == iso("2026-12-25T17:00:00Z"));
        RadarFrames.Dimension dl = RadarFrames.parseDimension(ltgXml, "Lightning_2.5km_Density");
        check("D5 молнии: окно 3 часа, шаг 10 мин → 19 кадров (13:40Z … 16:40Z)",
                dl != null && dl.times.length == 19 && dl.stepMs == MIN10
                        && dl.times[0] == iso("2026-12-25T13:40:00Z")
                        && dl.times[18] == iso("2026-12-25T16:40:00Z"));
        check("D6 молнии: default = 16:40Z (последний кадр окна)",
                dl != null && dl.defaultTime == iso("2026-12-25T16:40:00Z"));
        RadarFrames.Dimension da = RadarFrames.parseDimension(alrXml, "Current-Alerts");
        check("D7 предупреждения: Dimension времени нет вовсе → null (TIME не передаётся)",
                da == null);
        check("D8 reference_time не путается с time (Dimension времени — почасовой, а не 6-часовой)",
                dw != null && dw.stepMs == HOUR && !read(new File(fixtures, "geomet_caps_wind.xml"))
                        .contains("<Dimension name=\"time\" units=\"ISO8601\" default=\"2026-12-24T06:00:00Z\""));

        section("Текущий кадр слоя (один кадр, без анимации)");
        long now = iso("2026-12-25T17:23:00Z");
        check("C1 ветер в 17:23Z → кадр 17:00Z (последний ≤ now, default Dimension)",
                RadarFrames.currentFrame(windXml, "HRDPS.CONTINENTAL_WSPD", now, HOUR)
                        == iso("2026-12-25T17:00:00Z"));
        check("C2 ветер в 16:30Z (до default 17:00Z) → кадр 16:00Z, а не будущий 17:00Z",
                RadarFrames.currentFrame(windXml, "HRDPS.CONTINENTAL_WSPD",
                        iso("2026-12-25T16:30:00Z"), HOUR) == iso("2026-12-25T16:00:00Z"));
        check("C3 осадки в 17:23Z → 17:00Z",
                RadarFrames.currentFrame(precXml, "HRDPS.CONTINENTAL.DIAG_PR_PT1H", now, HOUR)
                        == iso("2026-12-25T17:00:00Z"));
        check("C4 молнии в 16:44Z → 16:40Z (шаг 10 мин)",
                RadarFrames.currentFrame(ltgXml, "Lightning_2.5km_Density",
                        iso("2026-12-25T16:44:00Z"), MIN10) == iso("2026-12-25T16:40:00Z"));
        check("C5 молнии в 13:45Z (середина окна) → 13:40Z",
                RadarFrames.currentFrame(ltgXml, "Lightning_2.5km_Density",
                        iso("2026-12-25T13:45:00Z"), MIN10) == iso("2026-12-25T13:40:00Z"));
        check("C6 молнии в 23:50Z (окно фикстуры протухло) → округление вниз до 10 мин: 23:50Z",
                RadarFrames.currentFrame(ltgXml, "Lightning_2.5km_Density",
                        iso("2026-12-25T23:50:00Z"), MIN10) == iso("2026-12-25T23:50:00Z"));
        check("C7 ветер через 5 суток (кэш протух) → округление вниз до часа: 12:00Z 30-го",
                RadarFrames.currentFrame(windXml, "HRDPS.CONTINENTAL_WSPD",
                        iso("2026-12-30T12:17:00Z"), HOUR) == iso("2026-12-30T12:00:00Z"));
        check("C8 нет кэша (null) → округление вниз до шага слоя",
                RadarFrames.currentFrame(null, "HRDPS.CONTINENTAL_WSPD",
                        iso("2026-12-25T17:23:00Z"), HOUR) == iso("2026-12-25T17:00:00Z"));
        check("C9 предупреждения: слой без времени → времени кадра нет (0)",
                MapLayers.byId("alerts").useTime == false && !MapLayers.usesTime("Current-Alerts"));

        section("URL GetMap новых слоёв (правила INTERPOLATION / TIME)");
        double minx = -8860000, miny = 5340000, maxx = -8700000, maxy = 5520000;
        long tWind = iso("2026-12-25T17:00:00Z");
        String uWind = RadarUrls.layerMapUrl("HRDPS.CONTINENTAL_WSPD", "WINDSPEEDKMH-LINEAR",
                minx, miny, maxx, maxy, 360, 640, 3.0, tWind, false, true);
        check("U1 ветер: WMS 1.3.0, EPSG:3857, LAYERS=HRDPS.CONTINENTAL_WSPD, STYLES=WINDSPEEDKMH-LINEAR",
                uWind.contains("SERVICE=WMS") && uWind.contains("VERSION=1.3.0")
                        && uWind.contains("REQUEST=GetMap") && uWind.contains("CRS=EPSG:3857")
                        && uWind.contains("LAYERS=HRDPS.CONTINENTAL_WSPD")
                        && uWind.contains("STYLES=WINDSPEEDKMH-LINEAR"));
        check("U2 ветер: TIME=2026-12-25T17:00:00Z и БЕЗ INTERPOLATION",
                uWind.contains("TIME=2026-12-25T17:00:00Z") && !uWind.contains("INTERPOLATION"));
        check("U3 размер PNG по dpr: 360×640 css при dpr 3 → WIDTH=1080&HEIGHT=1920",
                uWind.contains("WIDTH=1080") && uWind.contains("HEIGHT=1920"));
        check("U4 FORMAT=image/png&TRANSPARENT=true (слой ложится поверх карты)",
                uWind.contains("FORMAT=image/png") && uWind.contains("TRANSPARENT=true"));
        String uLtg = RadarUrls.layerMapUrl("Lightning_2.5km_Density", "Lightning",
                minx, miny, maxx, maxy, 360, 640, 3.0, iso("2026-12-25T16:40:00Z"), false, true);
        check("U5 молнии: TIME=16:40Z, без INTERPOLATION",
                uLtg.contains("TIME=2026-12-25T16:40:00Z") && !uLtg.contains("INTERPOLATION"));
        String uAlr = RadarUrls.layerMapUrl("Current-Alerts", "Current-Alerts",
                minx, miny, maxx, maxy, 360, 640, 3.0, 0L, false, false);
        check("U6 предупреждения: БЕЗ TIME и БЕЗ INTERPOLATION",
                !uAlr.contains("TIME=") && !uAlr.contains("INTERPOLATION")
                        && uAlr.contains("LAYERS=Current-Alerts"));
        String uRad = RadarUrls.getMapUrl(RadarUrls.LAYER_RAIN, RadarUrls.STYLE_RAIN,
                minx, miny, maxx, maxy, 360, 640, 3.0, tWind);
        check("U7 радар не изменился: INTERPOLATION=TRUE и TIME на месте",
                uRad.contains("INTERPOLATION=TRUE") && uRad.contains("TIME=2026-12-25T17:00:00Z"));
        String uCovR = RadarUrls.coverageMapUrl(false, true, minx, miny, maxx, maxy, 360, 640, 3.0, tWind);
        String uCovS = RadarUrls.coverageMapUrl(true, true, minx, miny, maxx, maxy, 360, 640, 3.0, tWind);
        check("U8 покрытие дождь → RADAR_COVERAGE_RRAI.INV, снег → RADAR_COVERAGE_RSNO.INV",
                uCovR.contains("RADAR_COVERAGE_RRAI.INV") && uCovS.contains("RADAR_COVERAGE_RSNO.INV"));
        check("U9 покрытие — без INTERPOLATION, с TIME (как в 1.0.15)",
                !uCovR.contains("INTERPOLATION") && uCovR.contains("TIME=")
                        && !uCovS.contains("INTERPOLATION") && uCovS.contains("TIME="));
        check("U10 layerMapUrl(…, withTime=false) не дописывает даже пустой TIME",
                !uAlr.contains("&TIME") && !uAlr.contains("TIME="));

        section("Карта: последний наблюдённый кадр и снежный контур (map.js + код)");
        File mapJs = new File("app/assets/map/map.js");
        if (!mapJs.exists()) mapJs = new File("../app/assets/map/map.js");
        String js = read(mapJs);
        check("J1 в JS есть выбор кадра по умолчанию (defaultWant → последний наблюдённый)",
                js.contains("function defaultWant()") && js.contains("LAST_OBS"));
        check("J2 на открытии карты кадр = defaultWant(), а не последний прогнозный",
                js.contains("want: defaultWant()") && !js.contains("want: frames.length - 1"));
        check("J3 старт анимации — с наблюдённого кадра (не с прогноза)",
                js.contains("set.cur < 0 ? defaultWant() : set.cur"));
        check("J4 LAST_OBS — индекс последнего наблюдённого кадра (frameFc == false)",
                js.contains("if (!fcFlags[q]) LAST_OBS = q;"));
        check("J5 кадр прогноза не показывается, пока есть готовый наблюдённый",
                js.contains("LAST_OBS < 0 || k <= LAST_OBS"));
        check("J6 контур покрытия: признак снега из cfg.snow → geometCovUrl(snow, …)",
                js.contains("var snow = !!cfg.snow;") && js.contains("geometCovUrl(snow, !!cfg.dark"));
        check("J7 время снежного контура — GEOMET.covTimeSnow (дождевой — covTime)",
                js.contains("GEOMET.covTimeSnow || GEOMET.covTime"));
        check("J8 ключ кэша контура различает снег/дождь",
                js.contains("(cfg.snow ? 'snow' : 'rain')"));
        check("J9 переключение слоя: MW_JS.setLayer + отдельный оверлей single (zIndex 6)",
                js.contains("setLayer: function (id)") && js.contains("zIndex: 6"));
        check("J10 URL слоя собирается через MW.layerUrl с флагами interp/useTime слоя",
                js.contains("window.MW.layerUrl(sp.layer, sp.style")
                        && js.contains("!!sp.interp, !!sp.useTime"));
        check("J11 перезапрос слоя на moveend/zoomend с дебаунсом (ensureSingle)",
                js.contains("if (isRadar()) { if (GEOMET && frames.length) requestExtent(); }")
                        && js.contains("else ensureSingle();"));
        check("J12 у не-радарного слоя нет анимации: радарные кадры и покрытие снимаются",
                js.contains("dropCoverage();\n    loadSpecs();") && js.contains("function loadSingle()"));
        check("J13 инициализация учитывает сохранённый слой (cfg.layer)",
                js.contains("if (isRadar()) loadRadar(); else loadSingle();"));

        File mapAct = new File("app/src/com/minis/weather/MapActivity.java");
        if (!mapAct.exists()) mapAct = new File("../app/src/com/minis/weather/MapActivity.java");
        String act = read(mapAct);
        check("K1 MapActivity: признак снежного радара из прогноза (код погоды/температура ≤ 0)",
                act.contains("private boolean snowRadarNow()") && act.contains("Wmo.isSnow(f.now.weatherCode)"));
        check("K2 MapActivity: cfg.snow и cfg.layer уходят в JS",
                act.contains("\\\"snow\\\":") && act.contains("\\\"layer\\\":"));
        check("K3 MapActivity: covTimeSnow в geomet() (время снежного контура)",
                act.contains("covTimeSnow"));
        check("K4 MapActivity: кнопка слоёв и диалог выбора (btnLayers / showLayersDialog)",
                act.contains("R.id.btnLayers") && act.contains("showLayersDialog()"));
        check("K5 MapActivity: выбор слоя пишется в prefs (store.setMapLayer) и в JS",
                act.contains("store.setMapLayer(nid)") && act.contains("MW_JS.setLayer("));
        check("K6 MapActivity: у не-радарных слоёв скрыты play/seek/скорость (applyLayerUi)",
                act.contains("private void applyLayerUi()") && act.contains("seek.setVisibility(vis)"));
        check("K7 MapActivity: подпись внизу — имя слоя + время кадра",
                act.contains("layerTitle(curLayer) + \" \u00b7 \" + time"));
        check("K8 MapActivity: мост MW.layerSpecs и MW.layerUrl для слоёв",
                act.contains("public String layerSpecs()") && act.contains("public String layerUrl("));

        File fet = new File("app/src/com/minis/weather/data/Fetchers.java");
        if (!fet.exists()) fet = new File("../app/src/com/minis/weather/data/Fetchers.java");
        String f = read(fet);
        check("K9 Fetchers: время кадра слоя (geometLayerTime / Cached) и URL (geometLayerUrl)",
                f.contains("public static long geometLayerTime(") && f.contains("public static long geometLayerTimeCached(")
                        && f.contains("public static String geometLayerUrl("));
        check("K10 Fetchers: время снежного контура считается рядом с дождевым (coverageTimeSnow)",
                f.contains("coverageTimeSnow") && f.contains("geometCoverageTime(st, true, now)"));

        File st = new File("app/src/com/minis/weather/data/Store.java");
        if (!st.exists()) st = new File("../app/src/com/minis/weather/data/Store.java");
        String store = read(st);
        check("K11 Store: слой карты в prefs (map_layer), по умолчанию «Радар»",
                store.contains("K_MAP_LAYER = \"map_layer\"") && store.contains("public String mapLayer()")
                        && store.contains("MapLayers.normalize(sp.getString(K_MAP_LAYER, null))"));
        File lay = new File("app/res/layout/activity_map.xml");
        if (!lay.exists()) lay = new File("../app/res/layout/activity_map.xml");
        String layout = read(lay);
        check("K12 layout: кнопка btnLayers в нижней капсуле mapHeader (внутри mapBottom)",
                layout.contains("android:id=\"@+id/btnLayers\"")
                        && layout.indexOf("android:id=\"@+id/btnLayers\"") > layout.indexOf("android:id=\"@+id/mapHeader\"")
                        && layout.indexOf("android:id=\"@+id/mapHeader\"") > layout.indexOf("android:id=\"@+id/mapBottom\"")
                        && !layout.contains("android:layout_marginTop=\"64dp\""));
        File sEn = new File("app/res/values/layers_strings.xml");
        if (!sEn.exists()) sEn = new File("../app/res/values/layers_strings.xml");
        File sRu = new File("app/res/values-ru/layers_strings.xml");
        if (!sRu.exists()) sRu = new File("../app/res/values-ru/layers_strings.xml");
        String en = read(sEn), ru = read(sRu);
        int cEn = countKeys(en), cRu = countKeys(ru);
        check("K13 строки слоёв — в отдельных файлах layers_strings.xml (en " + cEn + " / ru " + cRu + ")",
                cEn == 7 && cRu == 7);
        check("K14 имена строк с префиксом layer_ (не конфликтуют со strings.xml)",
                en.contains("name=\"layer_radar\"") && en.contains("name=\"layer_wind\"")
                        && ru.contains("name=\"layer_lightning\"") && ru.contains(">Молнии<")
                        && !en.contains("name=\"map_") && !en.contains("name=\"radar_"));

        // --- M. экран радара: кнопки «Назад» и «Обновить» (замечания владельца) -------
        // Причина «текста без кнопки»: у шапки стоял тег mw_panel (заливка surfaceVariant),
        // а TONAL-кнопка на ней залита тем же surfaceVariant — контейнер не виден.
        // На остальных экранах шапка без панели. Проверяем, что у шапки тега нет,
        // а у нижней панели (там кнопка play) — остался.
        int headAt = layout == null ? -1 : layout.indexOf("android:id=\"@+id/mapHeader\"");
        String headTag = headAt < 0 ? "" : layout.substring(headAt, Math.min(layout.length(),
                layout.indexOf('>', headAt) + 1));
        check("M1 activity_map.xml: у панели действий карты нет тега mw_panel (кнопки в плавающей капсуле)",
                headAt >= 0 && !headTag.contains("mw_panel"));
        // 1.0.20: кнопки шапки — плоские 44×44dp из токенов dimens.xml (ТЗ 1)
        String btnRadarBlock = layout == null ? "" : layout.substring(
                Math.max(0, layout.indexOf("android:id=\"@+id/btnRadar\"")),
                Math.min(layout.length(), Math.max(0, layout.indexOf("android:id=\"@+id/btnRadar\"") + 900)));
        check("M2 1.0.20: btnRadar — квадрат 44×44dp (токены toolbar_btn_width/height), глиф по центру",
                layout != null && layout.contains("android:id=\"@+id/btnRadar\"")
                        && btnRadarBlock.contains("android:layout_width=\"@dimen/toolbar_btn_width\"")
                        && btnRadarBlock.contains("android:layout_height=\"@dimen/toolbar_btn_height\"")
                        && btnRadarBlock.contains("android:gravity=\"center\"")
                        && btnRadarBlock.contains("android:includeFontPadding=\"false\"")
                        && btnRadarBlock.contains("android:tag=\"mw_btn_tonal\""));
        check("M3 1.0.20: глиф кнопки-иконки 24sp, плоская кнопка через Buttons.applyToolbar",
                act != null && act.contains("ICON_GLYPH_SP = 24f")
                        && act.contains("styleIconButton((TextView) findViewById(R.id.btnRadar), ICON_GLYPH_SP)")
                        && act.contains("Buttons.applyToolbar(v, palette, false)")
                        && !act.contains("v.setElevation(Ui.dp(this, 2));\n    }"));
        check("M4 MapActivity: кнопка «Назад» не переопределяется в обход системы кнопок",
                act != null && !act.contains("btnBack.setBackground")
                        && !act.contains("btnBack.setPadding"));

        // ------------------------------------- 1.0.18: легенда слоя и значение в точке
        section("1.0.18: легенда слоя (GetLegendGraphic) и значение в точке (GetFeatureInfo)");

        String legWind = LegendUrls.url("HRDPS.CONTINENTAL_WSPD", "WINDSPEEDKMH-LINEAR");
        check("L1 GetLegendGraphic: SERVICE=WMS, VERSION=1.3.0, SLD_VERSION=1.1.0, LAYER, STYLE, FORMAT=png",
                legWind.startsWith("https://geo.weather.gc.ca/geomet?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetLegendGraphic")
                        && legWind.contains("&SLD_VERSION=1.1.0")
                        && legWind.contains("&LAYER=HRDPS.CONTINENTAL_WSPD")
                        && legWind.contains("&STYLE=WINDSPEEDKMH-LINEAR")
                        && legWind.contains("&FORMAT=image/png"));
        check("L2 STYLE= явно у всех пяти слоёв (без него GeoMet отдаёт ServiceException)",
                LegendUrls.legendUrl(MapLayers.ID_WIND, false).contains("&STYLE=WINDSPEEDKMH-LINEAR")
                        && LegendUrls.legendUrl(MapLayers.ID_GUST, false).contains("&STYLE=GUST_MS2KMH-LINEAR")
                        && LegendUrls.legendUrl(MapLayers.ID_PRECIP, false).contains("&STYLE=PRECIPMM-LINEAR")
                        && LegendUrls.legendUrl(MapLayers.ID_LIGHTNING, false).contains("&STYLE=Lightning")
                        && LegendUrls.legendUrl(MapLayers.ID_ALERTS, false).contains("&STYLE=Current-Alerts"));
        check("L3 легенда радара: дождь RADAR_1KM_RRAI/Radar-Rain, снег RADAR_1KM_RSNO/Radar-Snow "
                        + "(стиль = стилю картинки слоя)",
                LegendUrls.legendUrl(MapLayers.ID_RADAR, false).contains("&LAYER=RADAR_1KM_RRAI&STYLE=Radar-Rain")
                        && LegendUrls.legendUrl(MapLayers.ID_RADAR, true)
                        .contains("&LAYER=RADAR_1KM_RSNO&STYLE=Radar-Snow"));
        check("L4 ключ кэша легенды различает слой и стиль, только [a-z0-9_]",
                !LegendUrls.cacheName("A", "S1").equals(LegendUrls.cacheName("A", "S2"))
                        && !LegendUrls.cacheName("A", "S").equals(LegendUrls.cacheName("B", "S"))
                        && LegendUrls.cacheName("RADAR_1KM_RRAI", "Radar-Rain").equals("legend_radar_1km_rrai_radar_rain"));
        check("L5 экранирование параметров URL: пробел → %20, «+» → %2B, «&» → %26, «=» → %3D",
                LegendUrls.enc("a b+c&d=e").equals("a%20b%2Bc%26d%3De")
                        && LegendUrls.enc("HRDPS.CONTINENTAL_WSPD").equals("HRDPS.CONTINENTAL_WSPD"));

        String gfi = PointValues.featureInfoUrl("HRDPS.CONTINENTAL_WSPD", "WINDSPEEDKMH-LINEAR",
                -8420000, 5160000, -8350000, 5220000, 400, 800, 2.0, 0.5, 0.5, 1766000000000L, true);
        check("L6 GetFeatureInfo: REQUEST=GetFeatureInfo, INFO_FORMAT=application/json, FEATURE_COUNT=1, "
                        + "CRS=EPSG:3857, WIDTH/HEIGHT = css × dpr (400×800 → 800×1600)",
                gfi.contains("REQUEST=GetFeatureInfo") && gfi.contains("&INFO_FORMAT=application/json")
                        && gfi.contains("&FEATURE_COUNT=1") && gfi.contains("&CRS=EPSG:3857")
                        && gfi.contains("&WIDTH=800&HEIGHT=1600")
                        && gfi.contains("&BBOX=-8420000.000000,5160000.000000,-8350000.000000,5220000.000000"));
        check("L7 X/Y в пикселях запроса: центр экрана (0.5/0.5) → I=400, J=800",
                gfi.contains("&I=400&J=800"));
        check("L8 STYLE= тот же, что у слоя (иначе класс в чужих единицах); TIME только у слоёв со временем",
                gfi.contains("&STYLE=WINDSPEEDKMH-LINEAR") && gfi.contains("&LAYERS=HRDPS.CONTINENTAL_WSPD")
                        && gfi.contains("&QUERY_LAYERS=HRDPS.CONTINENTAL_WSPD") && gfi.contains("&TIME=")
                        && !PointValues.featureInfoUrl("Current-Alerts", "Current-Alerts",
                        -1, -1, 1, 1, 100, 100, 2.0, 0.5, 0.5, 1766000000000L,
                        PointValues.queryWithTime(MapLayers.ID_ALERTS)).contains("&TIME=")
                        && PointValues.queryWithTime(MapLayers.ID_RADAR)
                        && PointValues.queryWithTime(MapLayers.ID_WIND)
                        && !PointValues.queryWithTime(MapLayers.ID_ALERTS));
        check("L9 край карты не даёт I=WIDTH/J=HEIGHT (сервер ответил бы ошибкой), мусор — в 0",
                PointValues.pixelX(1.0, 800) == 799 && PointValues.pixelY(1.0, 1600) == 1599
                        && PointValues.pixelX(-3.0, 800) == 0 && PointValues.pixelY(0.0, 1600) == 0
                        && PointValues.pixelX(Double.NaN, 800) == 0);

        PointValues.Result rWind = PointValues.parse(MapLayers.ID_WIND,
                "{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"properties\":"
                        + "{\"value\":3.78,\"class\":\"10 - 20 km/h\"}}]}");
        check("L10 ветер: м/с → км/ч (3.78 → 13.6 км/ч), вид KIND_WIND",
                rWind.kind == PointValues.KIND_WIND && Math.abs(rWind.value - 13.608) < 0.001);
        PointValues.Result rGust = PointValues.parse(MapLayers.ID_GUST,
                "{\"features\":[{\"properties\":{\"value\":17.34,\"class\":\"33 - 40 kts\"}}]}");
        check("L11 порывы: м/с → км/ч (17.34 → 62.4), вид KIND_GUST",
                rGust.kind == PointValues.KIND_GUST && Math.abs(rGust.value - 62.424) < 0.001);
        PointValues.Result rPrec = PointValues.parse(MapLayers.ID_PRECIP,
                "{\"features\":[{\"properties\":{\"value\":0.0009,\"class\":\"0.0\"}}]}");
        PointValues.Result rRad = PointValues.parse(MapLayers.ID_RADAR,
                "{\"features\":[{\"properties\":{\"value\":0.0998,\"class\":\"0.1 - 1\"}}]}");
        check("L12 осадки — мм как есть, радар — мм/ч как есть",
                rPrec.kind == PointValues.KIND_PRECIP && Math.abs(rPrec.value - 0.0009) < 1e-9
                        && rRad.kind == PointValues.KIND_RADAR && Math.abs(rRad.value - 0.0998) < 1e-9);
        PointValues.Result rAlr = PointValues.parse(MapLayers.ID_ALERTS,
                "{\"features\":[{\"properties\":{\"alert_code\":\"CFS\",\"alert_name_en\":\"coastal flooding statement\","
                        + "\"alert_text_en\":\"This statement is in effect for parts of the coast\\n- Moderate storm surge\"}}]}");
        check("L13 предупреждения: alert_text_en, переводы строк схлопнуты в пробел",
                rAlr.kind == PointValues.KIND_ALERT && rAlr.text != null
                        && rAlr.text.startsWith("This statement is in effect")
                        && rAlr.text.contains("Moderate storm surge") && rAlr.text.indexOf('\n') < 0);
        StringBuilder xs = new StringBuilder();
        for (int i = 0; i < 400; i++) xs.append('x');
        String longAlert = "{\"features\":[{\"properties\":{\"alert_text_en\":\""
                + xs + "\"}}]}";
        PointValues.Result rLong = PointValues.parse(MapLayers.ID_ALERTS, longAlert);
        check("L14 длинный alert_text обрезан до " + PointValues.ALERT_MAX + " знаков с многоточием",
                rLong.kind == PointValues.KIND_ALERT && rLong.text.length() <= PointValues.ALERT_MAX
                        && rLong.text.endsWith("\u2026"));
        check("L15 пустой features → «нет гроз» / «предупреждений нет» / нет данных; null и мусор — без падений",
                PointValues.parse(MapLayers.ID_LIGHTNING, "{\n\n}").kind == PointValues.KIND_LIGHTNING_NONE
                        && PointValues.parse(MapLayers.ID_ALERTS, "{\"features\":[\n]}").kind == PointValues.KIND_ALERT_NONE
                        && PointValues.parse(MapLayers.ID_WIND, "{\"features\":[]}").kind == PointValues.KIND_NONE
                        && PointValues.parse(MapLayers.ID_WIND, null).kind == PointValues.KIND_NONE
                        && PointValues.parse(MapLayers.ID_WIND, "<html>502</html>").kind == PointValues.KIND_NONE);
        check("L16 JSON-экранирование разбирается: \\\" и \\uXXXX в тексте предупреждения",
                "a\"b\u00b2".equals(PointValues.string(
                        "{\"t\":\"a\\\"b\\u00b2\"}", "t")));

        // --- исходники: кнопки в шапке, мгновенное снятие слоя, сеть только в фоне
        String lay18 = read(new File("app/res/layout/activity_map.xml"));
        if (lay18.length() == 0) lay18 = read(new File("../app/res/layout/activity_map.xml"));
        int hdr = lay18.indexOf("android:id=\"@+id/mapHeader\"");
        int box = lay18.indexOf("android:id=\"@+id/mapBox\"");
        int iSpeed = lay18.indexOf("android:id=\"@+id/btnSpeed\"");
        int iLayers = lay18.indexOf("android:id=\"@+id/btnLayers\"");
        int bot = lay18.indexOf("android:id=\"@+id/mapBottom\"");
        check("L17 1.0.18: btnSpeed и btnLayers — в нижней капсуле mapHeader внутри mapBottom",
                hdr >= 0 && bot >= 0 && hdr > bot && iSpeed > hdr && iLayers > hdr);
        check("L18 1.0.18: в карте (mapBox) — только WebView, зум, легенда и плашка значения; "
                        + "легенда в левом нижнем углу, плашка внизу",
                lay18.contains("android:id=\"@+id/legendBox\"") && lay18.contains("android:id=\"@+id/legendImg\"")
                        && lay18.contains("android:id=\"@+id/legendTitle\"")
                        && lay18.contains("android:id=\"@+id/pointValue\"")
                        && lay18.contains("android:layout_gravity=\"bottom|start\"")
                        && lay18.contains("android:layout_gravity=\"bottom|end\""));

        String js18 = read(new File("app/assets/map/map.js"));
        if (js18.length() == 0) js18 = read(new File("../app/assets/map/map.js"));
        check("L19 1.0.18: старый оверлей слоя снимается СРАЗУ, до загрузки нового (не ждём load)",
                js18.contains("if (single) { try { map.removeLayer(single); } catch (e) {} single = null; }")
                        && js18.contains("if (cov) { try { map.removeLayer(cov); } catch (e) {} cov = null; }")
                        && !js18.contains("nl.on('load', function () {\n      if (single === nl && old && old !== nl)"));
        check("L20 1.0.18: тап по карте — одна заявка в мост MW.pointQuery (доли экстента + время кадра)",
                js18.contains("map.on('click', pointQuery);")
                        && js18.contains("window.MW.pointQuery(layerId(), bb.minx, bb.miny, bb.maxx, bb.maxy,")
                        && js18.contains("function frameTimeSec()"));

        String act18 = read(mapAct);
        check("L21 1.0.18: мост pointQuery — сеть и разбор в App.pool (UI-поток только показывает плашку)",
                act18.contains("public void pointQuery(final String id,")
                        && act18.contains("App.pool().execute(new Runnable()")
                        && act18.contains("App.runUi(MapActivity.this, new Runnable() {")
                        && act18.contains("if (seq != pointSeq.get() || !key.equals(pointKey)) return;")
                        && act18.contains("showPointValue(out);"));
        String pool = act18.substring(Math.max(0, act18.indexOf("public void pointQuery(")));
        pool = pool.substring(0, Math.max(0, Math.min(pool.length(),
                pool.indexOf("private String pointText(") < 0 ? pool.length() : pool.indexOf("private String pointText("))));
        check("L22 1.0.18: в самом pointQuery нет Http.get/декодирования — только постановка в фон",
                pool.length() > 0 && !pool.contains("Http.get") && !pool.contains("PointValues.parse"));
        String leg = act18.substring(Math.max(0, act18.indexOf("private void updateLegend()")));
        leg = leg.substring(0, leg.indexOf("private void showLegend(") < 0 ? leg.length()
                : leg.indexOf("private void showLegend("));
        check("L23 1.0.18: легенда грузится в фоне (App.pool), кэш — память + диск (getCacheDir)",
                leg.contains("App.pool().execute(") && leg.contains("legendMem.get(")
                        && act18.contains("new java.io.File(getCacheDir(), name + \".png\")")
                        && act18.contains("BitmapFactory.decodeByteArray("));
        check("L24 1.0.18: тап по панели легенды сворачивает/разворачивает её (toggleLegend)",
                act18.contains("legendBox.setOnClickListener(") && act18.contains("private void toggleLegend()")
                        && act18.contains("legendImg.setVisibility(legendCollapsed ? View.GONE : View.VISIBLE)"));
        check("L25 1.0.18: при смене слоя легенда меняется (updateLegend в applyLayerUi и при смене снег/дождь)",
                countOf(act18, "updateLegend();") >= 2
                        && act18.contains("legendTitle.setText(LegendUrls.legendTitle(layerTitle(curLayer), curLayer, snowRadar));")
                        && act18.contains("LegendUrls.legendLayer(curLayer, snowRadar)"));
        check("L26 1.0.18: меню слоёв — MinisBottomSheet и подсказка «один слой за раз»",
                act18.contains("MinisBottomSheet.choice(") && act18.contains("selectLayer(all[index].id)")
                        && act18.contains("R.string.layer_one_at_a_time")
                        && act18.contains("String.format(Locale.US, getString(R.string.point_"));
        String en18 = read(new File("app/res/values/strings.xml"));
        if (en18.length() == 0) en18 = read(new File("../app/res/values/strings.xml"));
        String ru18 = read(new File("app/res/values-ru/strings.xml"));
        if (ru18.length() == 0) ru18 = read(new File("../app/res/values-ru/strings.xml"));
        check("L27 1.0.18: строки плашки и легенды есть в en и ru",
                en18.contains("name=\"point_wind\">Wind: %1$d km/h<")
                        && ru18.contains("name=\"point_wind\">Ветер: %1$d км/ч<")
                        && en18.contains("name=\"point_no_data\">no data<")
                        && ru18.contains("name=\"point_no_data\">нет данных<")
                        && en18.contains("name=\"layer_one_at_a_time\">One layer at a time<")
                        && ru18.contains("name=\"layer_one_at_a_time\">Один слой за раз<")
                        && en18.contains("name=\"legend_cd\">") && ru18.contains("name=\"legend_cd\">"));

        System.out.println();
        System.out.println("ИТОГО: " + passed + " ok, " + failed + " провал(ов)");
        if (!failures.isEmpty()) {
            System.out.println("ПРОВАЛЫ:");
            for (String s : failures) System.out.println("  - " + s);
        }
        if (failed > 0) System.exit(1);
    }

    static int countOf(String s, String sub) {
        int n = 0, at = 0;
        while (true) {
            int i = s.indexOf(sub, at);
            if (i < 0) break;
            n++;
            at = i + sub.length();
        }
        return n;
    }

    static int countKeys(String xml) {
        int n = 0, at = 0;
        while (true) {
            int i = xml.indexOf("<string name=\"layer_", at);
            if (i < 0) break;
            n++;
            at = i + 10;
        }
        return n;
    }
}
