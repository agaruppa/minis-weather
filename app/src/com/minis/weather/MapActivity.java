package com.minis.weather;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.minis.weather.App;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Http;
import com.minis.weather.data.Models;
import com.minis.weather.data.Wmo;
import com.minis.weather.radar.LegendUrls;
import com.minis.weather.radar.MapLayers;
import com.minis.weather.radar.PointValues;
import com.minis.weather.radar.RadarFilter;
import com.minis.weather.radar.RadarUrls;
import com.minis.weather.data.Store;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.ui.ButtonSpec;
import com.minis.weather.ui.Buttons;
import com.minis.weather.ui.Ui;

import java.util.Locale;

/** Карта: WebView + локальный Leaflet + JS-мост (DESIGN.md 6.4). */
public class MapActivity extends Activity {

    public static final String EXTRA_LAYER = "layer";

    private Store store;
    private Palette palette;
    private WebView web;
    private Bridge bridge;
    private TextView status;
    private TextView frameLabel;
    /** 1.0.10: компактная кнопка скорости анимации радара в углу карты. */
    private TextView btnSpeed;
    /** 1.0.16: кнопка выбора слоя карты (радар | ветер | порывы | осадки | молнии | предупреждения). */
    private TextView btnLayers;
    /** 1.0.16: текущий слой карты (id из MapLayers), по умолчанию «Радар». */
    private String curLayer = MapLayers.ID_RADAR;
    /** 1.0.16: снежный радар сейчас (для контура покрытия RADAR_COVERAGE_RSNO.INV). */
    private volatile boolean snowRadar;
    private volatile boolean snowResolved;
    private volatile boolean jsInitialized;
    private final Object snowLock = new Object();
    /** Текущий видимый кадр радара — прогнозный (для GetFeatureInfo по слою экстраполяции). */
    private volatile boolean curFrameForecast;
    /** 1.0.18: плашка «значение в точке» (GetFeatureInfo по тапу) внизу карты. */
    private TextView pointValue;
    /** 1.0.18: панель легенды активного слоя в левом нижнем углу карты. */
    private LinearLayout legendBox;
    private TextView legendTitle;
    /** Контейнер ползунка таймлайна (скрывается целиком на не-радарных слоях). */
    private View seekBox;
    /** Реальная высота нижней панели mapBottom (с учётом инсета навбара) — для точного отступа легенды и попапов. */
    private int bottomBarHeightPx = 0;
    /** 1.0.20: разделитель «now» на таймлайне (граница наблюдение → прогноз). */
    private View seekNow;
    /** 1.0.20: смещение видимого кадра прогноза в минутах от последнего наблюдённого. */
    private volatile int frameOffsetMin = 0;
    /** 1.0.20: индекс последнего наблюдённого кадра и всего кадров (для разделителя «now»). */
    private int nowIndex = -1, frameTotal = 0;
    private ImageView legendImg;
    /** 1.0.18: легенда свёрнута (тап по панели). */
    /** 1.0.20: по решению владельца легенда по умолчанию свёрнута в компактную плашку. */
    private boolean legendCollapsed = true;
    /** 1.0.20: номер последнего тапа — устаревший ответ GetFeatureInfo отбрасывается. */
    private final java.util.concurrent.atomic.AtomicInteger pointSeq =
            new java.util.concurrent.atomic.AtomicInteger(0);
    /** Ключ активного запроса значения точки (слой|кадр|точка): старый ответ не перезапишет плашку. */
    private volatile String pointKey = "";
    /** 1.0.18: ключ показанной легенды (слой+стиль) — чтобы не перерисовывать ту же. */
    private String legendKey = "";
    /** 1.0.18: кэш легенд в памяти (ключ — LegendUrls.cacheName). */
    private final java.util.HashMap<String, Bitmap> legendMem = new java.util.HashMap<String, Bitmap>();
    /** 1.0.18: легенда на диске живёт неделю (шкала меняется вместе со стилем слоя). */
    private static final long LEGEND_TTL_MS = 7L * 24L * 3600L * 1000L;
    /** 1.0.17: фоновый поток для файлового кэша (не в UI-потоке). */
    private final java.util.concurrent.ExecutorService bgExec =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    /** 1.0.16: кегль глифа кнопки-иконки (⟳) — 24sp, как иконки Material. */
    private static final float ICON_GLYPH_SP = 24f;
    private Models.Alerts alerts;
    private Models.City city;
    private boolean playing = true;
    /** 1.0.13: нативный SeekBar перемотки кадров и защита от петли «seek → MW.frame → seek». */
    private SeekBar seek;
    private TextView btnPlay;
    private boolean fromJs;
    private boolean userSeeking;
    /** 1.0.13: подпись «тема/радиус» на момент отрисовки — для recreate() в onResume. */
    private String appliedKey;

    /** Инициализация WebView карты; любые сбои WebView ловятся в onCreate. */
    private void initWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        // N2: никакого доступа к file:// из JS и никаких universal-доступов
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(Http.UA);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        // масштаб страницы 1:1 (1 CSS px = 1 dp), системный размер шрифта не влияет на карту:
        // иначе WebView отъезжает и тайлы растягиваются
        s.setTextZoom(100);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        web.setInitialScale(0);
        web.setBackgroundColor(palette.bg);
        bridge = new Bridge();
        web.addJavascriptInterface(bridge, "MW");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return handleUrl(req.getUrl() == null ? null : req.getUrl().toString());
            }
        });
        web.loadUrl("file:///android_asset/map/index.html");
    }

    /** Заглушка вместо карты, если WebView недоступен. */
    private void showWebStub() {
        try {
            web.setVisibility(View.GONE);
            TextView stub = new TextView(this);
            stub.setText(R.string.map_webview_failed);
            stub.setTextColor(palette.muted);
            stub.setTextSize(14f);
            stub.setPadding(Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16), Ui.dp(this, 16));
            android.view.ViewGroup parent = (android.view.ViewGroup) web.getParent();
            if (parent != null) parent.addView(stub, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        } catch (Throwable ignored) {
        }
    }

    private boolean webFailed;
    /** 1.0.15: троттлинг перезапроса GetCapabilities при ошибке кадра (раз в минуту). */
    private volatile long lastRadarRefresh = 0L;

    /** 1.0.13: подпись текущей темы и радиуса кнопок — для recreate() при их смене. */
    private String skinKey() {
        return skinKey(palette);
    }

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(com.minis.weather.theme.AppFont.wrapContext(newBase));
    }

    private String skinKey(Palette p) {
        int fScale = store != null ? store.appFontScale() : com.minis.weather.theme.FontRules.SCALE_DEFAULT;
        return p.bg + "/" + p.surface + "/" + p.accent + "/" + p.text
                + "/" + com.minis.weather.ui.Radii.buttonDp() + "/" + fScale;
    }

    /** 1.0.24: уровень порога радара, с которым карта открыта (смена в настройках → перерисовка). */
    private int appliedMinLevel = -1;
    /** Применённая настройка контура покрытия (смена в настройках → перерисовка). */
    private Boolean appliedCoverage = null;

    @Override
    protected void onPause() {
        super.onPause();
        eval("window.MW_JS && MW_JS.setPaused && MW_JS.setPaused(true)");
        if (web != null) {
            try {
                web.onPause();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            try {
                web.onResume();
            } catch (Throwable ignored) {
            }
        }
        eval("window.MW_JS && MW_JS.setPaused && MW_JS.setPaused(false)");
        if (store != null) {
            int lvl = store.radarMinLevel();
            boolean cov = store.radarCoverage();
            boolean needReload = (appliedMinLevel >= 0 && lvl != appliedMinLevel)
                    || (appliedCoverage != null && cov != appliedCoverage.booleanValue());
            if (needReload) {
                eval("window.MW_JS && MW_JS.reloadRadar && MW_JS.reloadRadar()");
            }
            appliedMinLevel = lvl;
            appliedCoverage = Boolean.valueOf(cov);
        }
        // 1.0.13: тема или радиус кнопок сменились в настройках — пересобираем экран
        if (store != null && appliedKey != null) {
            Palette cur = ThemeManager.resolve(this, store);
            String nextKey = skinKey(cur);
            if (!appliedKey.equals(nextKey)) {
                appliedKey = nextKey;
                recreate();
            }
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        palette = ThemeManager.resolve(this, store);
        // 1.0.10: полярность окна — из палитры ДО отрисовки (в теме нет статических цветов)
        Ui.applyWindowTheme(this, palette);
        setContentView(R.layout.activity_map);
        Ui.applyWindow(this, palette);
        // 1.0.17: контейнер получает только боковые инсеты (landscape), шапка — верхний
        // (statusBars|displayCutout), нижняя панель — нижний padding: фон панели уходит
        // под жестовую полосу, а кнопки остаются выше неё. Раньше единственный слушатель
        // висел на android.R.id.content и получал нули — кнопки наезжали на полосу.
        Ui.applyInsets(findViewById(android.R.id.content), Ui.EDGE_SIDES);
        Ui.applyInsets(findViewById(R.id.mapTopOverlay), Ui.EDGE_TOP);
        Ui.applyInsets(findViewById(R.id.mapBottom), Ui.EDGE_BOTTOM);
        View mapBottom = findViewById(R.id.mapBottom);
        if (mapBottom != null) {
            mapBottom.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b2,
                                           int ol, int ot, int or2, int ob) {
                    int h = b2 - t;
                    if (h > 0 && h != bottomBarHeightPx) {
                        bottomBarHeightPx = h;
                        applyLegendMargins();
                    }
                }
            });
        }
        Ui.tint(findViewById(android.R.id.content), palette);
        View.OnTouchListener blockMapTouch = new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent event) {
                return true;
            }
        };
        View topBadge = findViewById(R.id.mapTopBadge);
        if (topBadge != null) {
            topBadge.setBackground(Ui.floatingCapsule(palette, this));
            topBadge.setOnTouchListener(blockMapTouch);
        }
        View timelineBar = findViewById(R.id.timelineBar);
        if (timelineBar != null) {
            timelineBar.setBackground(Ui.floatingCapsule(palette, this));
            timelineBar.setOnTouchListener(blockMapTouch);
        }
        View actionBar = findViewById(R.id.mapHeader);
        if (actionBar != null) {
            actionBar.setBackground(Ui.floatingCapsule(palette, this));
            actionBar.setOnTouchListener(blockMapTouch);
        }
        View zoomCol = findViewById(R.id.zoomCol);
        if (zoomCol != null) {
            zoomCol.setBackground(Ui.floatingCapsule(palette, this));
            zoomCol.setOnTouchListener(blockMapTouch);
        }
        View zoomDiv = findViewById(R.id.zoomDivider);
        if (zoomDiv != null) {
            zoomDiv.setBackgroundColor((palette.text & 0x00FFFFFF) | 0x1A000000);
        }
        status = findViewById(R.id.mapStatus);
        frameLabel = findViewById(R.id.frameLabel);
        seekBox = findViewById(R.id.seekBox);
        if (seekBox != null) seekBox.setOnTouchListener(blockMapTouch);
        seek = findViewById(R.id.seek);
        if (seek != null) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(palette.accent));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(palette.accent));
            seek.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(palette.surfaceVariant));
            seek.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b2,
                                           int ol, int ot, int or2, int ob) {
                    if ((r - l) != (or2 - ol)) placeNowDivider();
                }
            });
        }
        btnPlay = findViewById(R.id.btnPlay);
        if (btnPlay != null) {
            styleIconButton(btnPlay, ICON_GLYPH_SP);
            applyPlayIcon();
        }
        status.setTextColor(palette.muted);
        frameLabel.setTextColor(palette.muted);
        setupLegend();

        city = store.activeCity();
        if (city == null) {
            city = new Models.City();
            city.current = true;
            city.name = getString(R.string.city_current);
            city.lat = 43.6532;
            city.lon = -79.3832;
        }
        if (city.current) {
            double[] ll = store.lastLocation();
            if (ll != null) {
                city.lat = ll[0];
                city.lon = ll[1];
            }
        }

        // 1.0.16: слой карты из intent (например, с графика ветра) или из prefs
        String extraLayer = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_LAYER);
        curLayer = (extraLayer != null && extraLayer.length() > 0)
                ? MapLayers.normalize(extraLayer) : store.mapLayer();
        // 1.0.17: snowRadarNow() читает файловый кэш прогноза + разбирает JSON — в фон.
        // Bridge.init() тоже вызывает resolveSnowRadar() в фоновом потоке JavaBridge,
        // поэтому WebView сразу получает верный snow (без лишней загрузки дождевого радара зимой).
        snowRadar = false;
        bgExec.execute(new Runnable() {
            @Override
            public void run() {
                final boolean before = snowRadar;
                final boolean sn = resolveSnowRadar();
                if (sn == before && !sn) return;
                App.runUi(MapActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        // 1.0.18: снежный радар → другая легенда (Radar-Snow) и контур покрытия в JS
                        updateLegend();
                        if (jsInitialized) {
                            eval("window.MW_JS && MW_JS.setSnow && MW_JS.setSnow(" + sn + ")");
                        }
                    }
                });
            }
        });

        // WebView может быть недоступен (системный WebView не обновлён или отключён) — не падаем
        web = findViewById(R.id.web);
        try {
            initWeb();
        } catch (Throwable t) {
            webFailed = true;
            showWebStub();
        }


        // 1.0.10: скорость анимации радара — компактная кнопка в углу карты (текущая
        // скорость на подписи) + диалог выбора 0.5x | 1x | 1.5x | 2x. Постоянной строки
        // скорости над картой больше нет: она налезала на атрибуцию Leaflet/ECCC.
        // 1.0.16: кнопка обновления радара — плоская круглая кнопка 44×44dp через Buttons.applyToolbar,
        // а поверх ставим векторную иконку ic_refresh строго по центру подложки (глиф ⟳ в шрифтах асимметричен).
        styleIconButton((TextView) findViewById(R.id.btnRadar), ICON_GLYPH_SP);
        applyVectorIcon((TextView) findViewById(R.id.btnRadar), R.drawable.ic_refresh);
        // 1.0.20: слои — та же чистая кнопка 44dp с монохромной векторной иконкой
        styleIconButton((TextView) findViewById(R.id.btnLayers), ICON_GLYPH_SP);
        applyVectorIcon((TextView) findViewById(R.id.btnLayers), R.drawable.ic_layers);
        // 1.0.20: «Назад» — единая стрелка ic_arrow_back, как во всех экранах приложения
        styleIconButton((TextView) findViewById(R.id.btnBack), ICON_GLYPH_SP);
        applyVectorIcon((TextView) findViewById(R.id.btnBack), R.drawable.ic_arrow_back);
        // 1.0.20: зум ± — чистые векторные иконки без вложенных серых кругов
        styleIconButton((TextView) findViewById(R.id.btnZoomIn), ICON_GLYPH_SP);
        applyVectorIcon((TextView) findViewById(R.id.btnZoomIn), R.drawable.ic_zoom_in);
        styleIconButton((TextView) findViewById(R.id.btnZoomOut), ICON_GLYPH_SP);
        applyVectorIcon((TextView) findViewById(R.id.btnZoomOut), R.drawable.ic_zoom_out);

        btnSpeed = findViewById(R.id.btnSpeed);
        styleSpeedButton();
        if (btnSpeed != null) {
            btnSpeed.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSpeedDialog();
                }
            });
        }

        // 1.0.16: выбор слоя карты — кнопка в углу карты (под кнопкой скорости),
        // открывает список слоёв; выбор запоминается в prefs (map_layer).
        btnLayers = findViewById(R.id.btnLayers);
        styleLayersButton();
        if (btnLayers != null) {
            btnLayers.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showLayersDialog();
                }
            });
        }
        applyLayerUi();
        warmLayer(curLayer);

        findViewById(R.id.btnRadar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String layerNow = curLayer;
                App.pool().execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (MapLayers.ID_RADAR.equals(layerNow)) {
                                Fetchers.geometRadar(store, true);
                                if (bridge != null) bridge.invalidateGeometCache();
                            } else {
                                MapLayers.Spec sp = MapLayers.byId(layerNow);
                                if (sp != null && sp.useTime) {
                                    Fetchers.geometLayerTime(store, sp.layer, System.currentTimeMillis(), true);
                                }
                            }
                        } catch (RuntimeException ignored) {
                        }
                        final Models.Alerts a = Fetchers.alerts(store, city, true);
                        alerts = a;
                        App.runUi(MapActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                if (a != null) eval("MW_JS.setAlerts(" + alertsJson(a) + ")");
                                eval("MW_JS.reloadRadar()");
                            }
                        });
                    }
                });
            }
        });
        findViewById(R.id.btnPlay).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                playing = !playing;
                // 1.0.14 / 1.0.34: монохромная векторная иконка (без системного эмодзи ⏸) + a11y
                int playRes = playing ? R.string.map_pause : R.string.map_play;
                v.setContentDescription(getString(playRes));
                applyPlayIcon();
                eval("MW_JS.setPlaying(" + playing + ")");
            }
        });
        // 1.0.13: зум — нативные кнопки 48dp поверх WebView (в Leaflet zoomControl выключен)
        findViewById(R.id.btnZoomIn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eval("MW_JS.zoomIn()");
            }
        });
        findViewById(R.id.btnZoomOut).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eval("MW_JS.zoomOut()");
            }
        });
        // 1.0.13: перемотка кадров нативным SeekBar; fromJs защищает от петли
        // «пользователь → MW_JS.seek → showFrame → MW.frame → setProgress»
        if (seek != null) {
            seek.setMax(0);
            seek.setProgress(0);
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (!fromUser || fromJs) return;
                    eval("MW_JS.seek(" + progress + ")");
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                    userSeeking = true;
                    if (sb.getParent() != null) sb.getParent().requestDisallowInterceptTouchEvent(true);
                    eval("window.MW_JS && MW_JS.setScrubbing && MW_JS.setScrubbing(true)");
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                    userSeeking = false;
                    eval("window.MW_JS && MW_JS.setScrubbing && MW_JS.setScrubbing(false)");
                }
            });
        }
        appliedKey = skinKey();
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        // Радар: кадры GeoMet греем в фоне, чтобы мост MW.geomet() ответил из кэша
        // и карта не ждала ни RainViewer, ни GetCapabilities.
        // 1.0.15: TTL кэша 6 минут, поэтому после фонового обновления просим JS
        // перечитать времена кадров — иначе подпись остаётся от старого окна.
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                boolean fresh = false;
                try {
                    Fetchers.GeometRadar gr = Fetchers.geometRadar(store, false);
                    fresh = gr != null && gr.fromCaps && !gr.stale;
                } catch (RuntimeException ignored) {
                }
                if (fresh) {
                    if (bridge != null) bridge.invalidateGeometCache();
                    evalRadarReload();
                }
            }
        });

        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                final Models.Alerts a = Fetchers.alerts(store, city, false);
                alerts = a;
                App.runUi(MapActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        if (a != null && a.items != null && a.items.length > 0) {
                            eval("MW_JS.setAlerts(" + alertsJson(a) + ")");
                        }
                    }
                });
            }
        });
    }

    /**
     * N2: внутри WebView живёт только локальная карта. Внешние ссылки (атрибуция OSM,
     * Leaflet, ECCC) уходят в системный браузер, всё остальное блокируется.
     */
    private boolean handleUrl(String url) {
        if (url == null) return true;
        if (url.startsWith("file:///android_asset/") || url.startsWith("about:")) return false;
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (RuntimeException ignored) {
            }
        }
        return true;
    }

    // ------------------------------------------------------------ слои карты (1.0.16)

    /**
     * 1.0.16: снежный радар или дождевой. Радарные продукты GeoMet раздельные:
     * RADAR_1KM_RRAI (дождь, мм/ч) и RADAR_1KM_RSNO (снег, см/ч), и контур покрытия
     * у них свой — RADAR_COVERAGE_RRAI.INV / RADAR_COVERAGE_RSNO.INV. Признак берём
     * из последнего прогноза: снег по коду погоды или температура не выше нуля.
     * Только кэш, без сети (onCreate не должен ждать).
     */
    private boolean resolveSnowRadar() {
        synchronized (snowLock) {
            if (!snowResolved) {
                final boolean sn = snowRadarNow();
                snowRadar = sn;
                snowResolved = true;
            }
            return snowRadar;
        }
    }

    private boolean snowRadarNow() {
        try {
            Models.Forecast f = Fetchers.forecastCached(store, city);
            if (f != null && f.now != null) {
                return Wmo.isSnow(f.now.weatherCode) || f.now.tempC <= 0.0;
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    /**
     * Кнопка-иконка внутри плавающей капсулы радара: 44×44dp через Buttons.applyToolbar,
     * но с прозрачной подложкой и мягкой круглой рябью (как в tabbar на главном экране —
     * без «кружка внутри капсулы»).
     */
    private void styleIconButton(TextView v, float glyphDp) {
        if (v == null) return;
        Buttons.applyToolbar(v, palette, false);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, glyphDp);
        v.setIncludeFontPadding(false);
        applyCapsuleRipple(v);
    }

    /** Прозрачная подложка с мягкой круглой рябью для кнопок внутри плавающих капсул карты. */
    private void applyCapsuleRipple(TextView v) {
        if (v == null) return;
        v.setTextColor(palette.text);
        int ripple = (palette.text & 0x00FFFFFF) | 0x26000000;
        v.setBackground(Ui.rippleBg(ripple, 0x00000000, 999f, this));
    }

    /** Ставит монохромную векторную иконку строго по центру кнопки капсулы. */
    private void applyVectorIcon(TextView v, int drawableRes) {
        if (v == null) return;
        v.setText("");
        v.setGravity(Gravity.CENTER);
        int iconPx = Ui.dp(this, 22);
        int btnPx = Ui.dp(this, ButtonSpec.TOOLBAR_ICON_DP);
        int inset = Math.max(0, (btnPx - iconPx) / 2);
        android.graphics.drawable.Drawable ic = getResources().getDrawable(drawableRes, getTheme()).mutate();
        ic.setColorFilter(palette.text, android.graphics.PorterDuff.Mode.SRC_IN);
        ic.setBounds(0, 0, iconPx, iconPx);
        v.setPadding(inset, 0, inset, 0);
        v.setCompoundDrawables(ic, null, null, null);
    }

    /** Монохромная векторная иконка Play/Pause (вместо цветного системного эмодзи ⏸/▶). */
    private void applyPlayIcon() {
        if (btnPlay == null) return;
        applyVectorIcon(btnPlay, playing ? R.drawable.ic_pause : R.drawable.ic_play);
        btnPlay.setContentDescription(getString(playing ? R.string.map_pause : R.string.map_play));
    }

    /** 1.0.16: подпись слоя на кнопке — имя текущего слоя. */
    private String layerTitle(String id) {
        return getString(layerTitleRes(id));
    }

    /** 1.0.16: строки слоёв — в отдельном файле layers_strings.xml (свои, не strings.xml). */
    private int layerTitleRes(String id) {
        if (MapLayers.ID_WIND.equals(id)) return R.string.layer_wind;
        if (MapLayers.ID_GUST.equals(id)) return R.string.layer_gust;
        if (MapLayers.ID_PRECIP.equals(id)) return R.string.layer_precip;
        if (MapLayers.ID_LIGHTNING.equals(id)) return R.string.layer_lightning;
        if (MapLayers.ID_ALERTS.equals(id)) return R.string.layer_alerts;
        return R.string.layer_radar;
    }

    /**
     * 1.0.18: кнопка «Слои» переехала в шапку и стала иконкой 48×48dp (глиф ≡):
     * раньше она лежала поверх карты и закрывала радар. Имя активного слоя теперь
     * на панели легенды (левый нижний угол) и в contentDescription кнопки.
     */
    private void styleLayersButton() {
        if (btnLayers == null) return;
        styleIconButton(btnLayers, ICON_GLYPH_SP);
        applyVectorIcon(btnLayers, R.drawable.ic_layers);
        btnLayers.setContentDescription(getString(R.string.layer_pick_title) + ": " + layerTitle(curLayer));
    }

    /** 1.0.18: подпись активного слоя — на кнопке (a11y) и на панели легенды. */
    private void labelLayersButton() {
        if (btnLayers == null) return;
        btnLayers.setContentDescription(getString(R.string.layer_pick_title) + ": " + layerTitle(curLayer));
    }

    /**
     * 1.0.16: нижняя панель под слой. У радара — play/pause, SeekBar кадров и
     * скорость; у остальных слоёв анимации нет (один кадр), поэтому остаётся одна
     * подпись «имя слоя · время кадра» на всю ширину панели.
     */
    private void applyLayerUi() {
        boolean radar = MapLayers.ID_RADAR.equals(curLayer);
        int vis = radar ? View.VISIBLE : View.GONE;
        if (seek != null) seek.setVisibility(vis);
        if (seekBox != null) seekBox.setVisibility(vis);
        if (btnPlay != null) btnPlay.setVisibility(vis);
        if (btnSpeed != null) btnSpeed.setVisibility(vis);
        if (!radar && seekNow != null) {
            seekNow.setVisibility(View.GONE);
        } else if (radar) {
            placeNowDivider();
        }
        if (frameLabel != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) frameLabel.getLayoutParams();
            if (radar) {
                // Фиксированная ширина + до 2 строк («16:18\nпрогноз +6m»), чтобы ползунок
                // не сжимался и не прыгал под пальцем при переходе в прогноз.
                lp.width = Ui.dp(this, 88);
                lp.weight = 0f;
                frameLabel.setMaxLines(2);
                frameLabel.setLineSpacing(0f, 0.92f);
                frameLabel.setGravity(Gravity.CENTER);
                frameLabel.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 6), 0);
            } else {
                lp.width = 0;
                lp.weight = 1f;
                frameLabel.setMaxLines(1);
                frameLabel.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                int pad = Ui.dp(this, 12);
                frameLabel.setPadding(pad, 0, pad, 0);
            }
            frameLabel.setLayoutParams(lp);
        }
        if (btnLayers != null) labelLayersButton();
        // 1.0.18: легенда активного слоя + сброс плашки значения точки
        updateLegend();
        hidePointValue();
    }

    // ------------------------------------------------------ 1.0.18: легенда слоя карты
    // Панель в левом нижнем углу карты: имя активного слоя + PNG-шкала GeoMet
    // (GetLegendGraphic, STYLE= явно). Тап по панели — свернуть/развернуть.
    // Картинка качается и декодируется в фоне (App.pool), кэш — память + диск.

    private void setupLegend() {
        legendBox = findViewById(R.id.legendBox);
        legendTitle = findViewById(R.id.legendTitle);
        seekNow = findViewById(R.id.seekNow);
        legendImg = findViewById(R.id.legendImg);
        pointValue = findViewById(R.id.pointValue);
        // 1.0.18: панель легенды (левый нижний угол) и плашка значения точки — скруглённые 20dp
        if (legendBox != null) {
            int bg = (palette.surface & 0x00FFFFFF) | 0xF2000000;
            int border = (palette.text & 0x00FFFFFF) | 0x14000000;
            int ripple = (palette.text & 0x00FFFFFF) | 0x26000000;
            android.graphics.drawable.GradientDrawable content = Ui.round(bg, 20f, border, this);
            android.graphics.drawable.GradientDrawable mask = Ui.round(0xFFFFFFFF, 20f, this);
            legendBox.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(ripple), content, mask));
            legendBox.setClickable(true);
            legendBox.setFocusable(true);
            legendBox.setContentDescription(getString(R.string.legend_cd));
            legendBox.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleLegend();
                }
            });
        }
        if (legendTitle != null) {
            legendTitle.setTextColor(palette.text);
            // 1.0.21 (ревизия P3): кегль — токеном caption_sp, не литералом
            Ui.setTextPx(legendTitle, this, R.dimen.caption_sp);
        }
        if (legendImg != null) {
            legendImg.setVisibility(View.GONE);
        }
        applyLegendMargins();
        if (pointValue != null) {
            int bg = (palette.surface & 0x00FFFFFF) | 0xF2000000;
            int border = (palette.text & 0x00FFFFFF) | 0x14000000;
            pointValue.setBackground(Ui.round(bg, 20f, border, this));
            pointValue.setTextColor(palette.text);
            Ui.setTextPx(pointValue, this, R.dimen.label_sp);
            pointValue.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, android.view.MotionEvent event) {
                    return true;
                }
            });
            pointValue.setVisibility(View.GONE);
        }
    }

    /**
     * 1.0.20: разделитель «now» на таймлайне — вертикальная черта акцентом на границе
     * последнего наблюдённого кадра и первого прогнозного. Нет прогноза (все кадры
     * наблюдённые) — черты нет.
     */
    private void placeNowDivider() {
        if (seekNow == null || seek == null) return;
        if (!MapLayers.ID_RADAR.equals(curLayer)
                || nowIndex < 0 || frameTotal <= 1 || nowIndex >= frameTotal - 1) {
            seekNow.setVisibility(View.GONE);
            return;
        }
        final View bar = seekNow;
        bar.setBackgroundColor(palette.accent);
        bar.setVisibility(View.VISIBLE);
        bar.post(new Runnable() {
            @Override
            public void run() {
                if (!MapLayers.ID_RADAR.equals(curLayer)) {
                    bar.setVisibility(View.GONE);
                    return;
                }
                int w = seek.getWidth();
                if (w <= 0 || frameTotal <= 1) return;
                int padL = seek.getPaddingLeft();
                int padR = seek.getPaddingRight();
                int usable = Math.max(1, w - padL - padR);
                float frac = (nowIndex + 0.5f) / (float) (frameTotal - 1);
                if (frac < 0f) frac = 0f;
                if (frac > 1f) frac = 1f;
                int x = seek.getLeft() + padL
                        + Math.round(usable * frac) - bar.getWidth() / 2;
                bar.setTranslationX(Math.max(0, Math.min(w - bar.getWidth(), x)));
            }
        });
    }

    /**
     * 1.0.20: свёрнутая плашка стоит у нижнего края (8dp), раскрытая поднимается
     * на высоту строки атрибуции Leaflet (26dp), чтобы на 360dp не перекрывать её.
     */
    private void applyLegendMargins() {
        int baseBottom = bottomBarHeightPx > 0 ? bottomBarHeightPx + Ui.dp(this, 8) : Ui.dp(this, 172);
        if (legendBox != null) {
            ViewGroup.LayoutParams lp = legendBox.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                int gap = Ui.dp(this, 14);
                m.leftMargin = gap;
                m.bottomMargin = legendCollapsed ? baseBottom : baseBottom + Ui.dp(this, 12);
                legendBox.setLayoutParams(m);
            }
        }
        if (pointValue != null) {
            ViewGroup.LayoutParams plp = pointValue.getLayoutParams();
            if (plp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams pm = (ViewGroup.MarginLayoutParams) plp;
                pm.bottomMargin = baseBottom;
                pointValue.setLayoutParams(pm);
            }
        }
    }

    /** Тап по панели легенды: свернуть (остаётся имя слоя) / развернуть. */
    private void toggleLegend() {
        legendCollapsed = !legendCollapsed;
        applyLegendMargins();
        if (legendImg != null) {
            legendImg.setVisibility(legendCollapsed || legendImg.getDrawable() == null
                    ? View.GONE : View.VISIBLE);
        }
        if (legendBox != null) {
            legendBox.setContentDescription(getString(legendCollapsed
                    ? R.string.legend_expand_cd : R.string.legend_collapse_cd));
        }
    }

    /** Легенда под текущий слой: имя на панели + картинка нужного стиля. */
    private void updateLegend() {
        if (legendTitle == null) return;
        // 1.0.20: имя слоя и единицы — из одного источника (MapLayers → LegendUrls),
        // поэтому подпись «cm/h» от снежной шкалы не залипает при дожде
        legendTitle.setText(LegendUrls.legendTitle(layerTitle(curLayer), curLayer, snowRadar));
        final String layer = LegendUrls.legendLayer(curLayer, snowRadar);
        final String style = LegendUrls.legendStyle(curLayer, snowRadar);
        final String name = LegendUrls.cacheName(layer, style);
        if (name.equals(legendKey)) return;
        legendKey = name;
        // при смене слоя старую шкалу не показываем — иначе ветер «висит» под предупреждениями
        if (legendImg != null) legendImg.setImageDrawable(null);
        Bitmap mem = legendMem.get(name);
        if (mem != null) {
            showLegend(name, mem);
            return;
        }
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bm = legendFromDisk(name);
                if (bm == null) {
                    byte[] png = null;
                    try {
                        png = Http.getBytes(LegendUrls.url(layer, style));
                    } catch (RuntimeException ignored) {
                    }
                    if (png != null && png.length > 8) {
                        legendToDisk(name, png);
                        try {
                            bm = BitmapFactory.decodeByteArray(png, 0, png.length);
                        } catch (RuntimeException ignored) {
                            bm = null;
                        }
                    }
                }
                final Bitmap out = bm;
                if (out == null) return;
                App.runUi(MapActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        if (!name.equals(legendKey)) return;
                        legendMem.put(name, out);
                        showLegend(name, out);
                    }
                });
            }
        });
    }

    /** Показать легенду: вписать PNG в 160×168dp, сохранив пропорции шкалы. */
    private void showLegend(String name, Bitmap bm) {
        if (legendImg == null || bm == null || !name.equals(legendKey)) return;
        int maxW = getResources().getDimensionPixelSize(R.dimen.legend_width);
        int maxH = getResources().getDimensionPixelSize(R.dimen.legend_height);
        int bw = Math.max(1, bm.getWidth());
        int bh = Math.max(1, bm.getHeight());
        float sc = Math.min((float) maxW / bw, (float) maxH / bh);
        int w = Math.max(Ui.dp(this, 24), Math.round(bw * sc));
        int h = Math.max(Ui.dp(this, 24), Math.round(bh * sc));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.topMargin = Ui.dp(this, 2);
        legendImg.setLayoutParams(lp);
        legendImg.setImageBitmap(bm);
        legendImg.setVisibility(legendCollapsed ? View.GONE : View.VISIBLE);
    }

    /** Файл кэша легенды (cacheDir), не старше недели; иначе null. */
    private Bitmap legendFromDisk(String name) {
        try {
            java.io.File f = new java.io.File(getCacheDir(), name + ".png");
            if (!f.isFile()) return null;
            if (System.currentTimeMillis() - f.lastModified() > LEGEND_TTL_MS) return null;
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Записать PNG легенды в кэш (ошибки записи молча). */
    private void legendToDisk(String name, byte[] png) {
        java.io.FileOutputStream out = null;
        try {
            java.io.File f = new java.io.File(getCacheDir(), name + ".png");
            out = new java.io.FileOutputStream(f);
            out.write(png);
            out.flush();
        } catch (Exception ignored) {
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Список слоёв карты в компактном узком плавающем меню над панелью управления. */
    private void showLayersDialog() {
        final MapLayers.Spec[] all = MapLayers.all();
        String[] labels = new String[all.length];
        int sel = 0;
        for (int i = 0; i < all.length; i++) {
            labels[i] = layerTitle(all[i].id);
            if (all[i].id.equals(curLayer)) sel = i;
        }
        int bottomOff = bottomBarHeightPx > 0 ? bottomBarHeightPx + Ui.dp(this, 8) : Ui.dp(this, 172);
        com.minis.weather.ui.MinisBottomSheet.choice(this, palette,
                getString(R.string.layer_pick_title),
                getString(R.string.layer_one_at_a_time),
                labels, sel, bottomOff,
                new com.minis.weather.ui.MinisBottomSheet.OnChoice() {
                    @Override
                    public void onSelect(int index) {
                        selectLayer(all[index].id);
                    }
                });
    }

    /** 1.0.16: выбор слоя — в prefs (map_layer), в JS и в нижнюю панель. */
    private void selectLayer(String id) {
        String nid = MapLayers.normalize(id);
        if (nid.equals(curLayer)) return;
        curLayer = nid;
        store.setMapLayer(nid);
        applyLayerUi();
        eval("window.MW_JS && MW_JS.setLayer && MW_JS.setLayer(" + jsonStr(nid) + ")");
        warmLayer(nid);
    }

    /**
     * 1.0.16: фоновый GetCapabilities выбранного слоя (TTL из Cache-Control). Если
     * время кадра уточнилось — просим JS перерисовать слой (первый кадр мог уйти
     * по округлённому времени, пока кэша ещё не было).
     */
    private void warmLayer(final String id) {
        final MapLayers.Spec sp = MapLayers.byId(id);
        if (sp == null || sp.radar || !sp.useTime) return;
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                long now = System.currentTimeMillis();
                long before = 0;
                long after = 0;
                try {
                    before = Fetchers.geometLayerTimeCached(store, sp.layer, now);
                    after = Fetchers.geometLayerTime(store, sp.layer, now, false);
                } catch (RuntimeException ignored) {
                }
                if (after > 0 && after != before && curLayer.equals(id)) {
                    App.runUi(MapActivity.this, new Runnable() {
                        @Override
                        public void run() {
                            eval("window.MW_JS && MW_JS.reloadRadar && MW_JS.reloadRadar()");
                        }
                    });
                }
            }
        });
    }

    /**
     * 1.0.12: кнопка скорости — из единой системы кнопок (роль TONAL, 48dp, stadium 24dp),
     * подпись = текущая скорость («1×»). Поднята над картой (elevation 2dp).
     */
    private void styleSpeedButton() {
        if (btnSpeed == null) return;
        btnSpeed.setText(RadarSpeed.label(store.radarSpeed()));
        Buttons.applyToolbar(btnSpeed, palette, true);
        btnSpeed.setTextSize(ButtonSpec.TEXT_SP + 1f);
        btnSpeed.setAllCaps(false);
        applyCapsuleRipple(btnSpeed);
    }

    /** Выбор скорости анимации радара в компактном узком плавающем меню. */
    private void showSpeedDialog() {
        final int cur = store.radarSpeed();
        String[] labels = new String[RadarSpeed.ALLOWED.length];
        int sel = 0;
        for (int i = 0; i < RadarSpeed.ALLOWED.length; i++) {
            labels[i] = RadarSpeed.label(RadarSpeed.ALLOWED[i]);
            if (RadarSpeed.ALLOWED[i] == cur) sel = i;
        }
        int bottomOff = bottomBarHeightPx > 0 ? bottomBarHeightPx + Ui.dp(this, 8) : Ui.dp(this, 172);
        com.minis.weather.ui.MinisBottomSheet.choice(this, palette,
                getString(R.string.radar_speed), null, labels, sel, bottomOff,
                new com.minis.weather.ui.MinisBottomSheet.OnChoice() {
                    @Override
                    public void onSelect(int index) {
                        setRadarSpeed(RadarSpeed.ALLOWED[index]);
                    }
                });
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && store != null) Ui.applyFullscreen(this, store.fullscreen());
    }

    /** 1.0.10: выбор скорости — в prefs (radar_speed) и сразу в JS без перезагрузки. */
    private void setRadarSpeed(int percent) {
        int p = RadarSpeed.normalize(percent);
        store.setRadarSpeed(p);
        eval("MW_JS.setSpeed(" + p + ")");
        if (btnSpeed != null) btnSpeed.setText(RadarSpeed.label(p));
    }

    @Override
    protected void onDestroy() {
        try {
            legendMem.clear();
        } catch (RuntimeException ignored) {
        }
        try {
            bgExec.shutdown();
        } catch (Throwable ignored) {
        }
        if (web != null) {
            try {
                web.stopLoading();
                web.removeJavascriptInterface("MW");
                web.setWebChromeClient(null);
                web.setWebViewClient(new WebViewClient());
                if (web.getParent() instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) web.getParent()).removeView(web);
                }
                web.destroy();
            } catch (RuntimeException ignored) {
            }
            web = null;
        }
        super.onDestroy();
    }

    /**
     * 1.0.15: попросить карту перечитать кадры (после фонового обновления
     * GetCapabilities). Из фонового потока — через UI-поток WebView.
     */
    private void evalRadarReload() {
        App.runUi(MapActivity.this, new Runnable() {
            @Override
            public void run() {
                eval("window.MW_JS && MW_JS.reloadRadar && MW_JS.reloadRadar()");
            }
        });
    }

    /** 1.0.15: массив epoch-секунд в JSON. */
    private static void appendSeconds(StringBuilder b, long[] times) {
        b.append('[');
        for (int i = 0; i < times.length; i++) {
            if (i > 0) b.append(',');
            b.append(times[i] / 1000L);
        }
        b.append(']');
    }

    private void eval(String js) {
        if (webFailed || web == null) return;
        if (web != null) web.evaluateJavascript(js, null);
    }

    private String jsonStr(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': break;
                case '\t': b.append(' ');
                    break;
                default:
                    if (c < 0x20) b.append(' ');
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    private String alertsJson(Models.Alerts a) {
        StringBuilder b = new StringBuilder("[");
        if (a != null) {
            for (int i = 0; i < a.items.length; i++) {
                Models.AlertItem it = a.items[i];
                if (i > 0) b.append(',');
                b.append("{\"type\":").append(jsonStr(it.type))
                        .append(",\"name\":").append(jsonStr(it.nameEn))
                        .append(",\"ring\":[");
                if (it.ring != null) {
                    for (int k = 0; k < it.ring.length; k++) {
                        if (k > 0) b.append(',');
                        b.append(String.format(Locale.US, "[%.5f,%.5f]", it.ring[k][0], it.ring[k][1]));
                    }
                }
                b.append("]}");
            }
        }
        return b.append(']').toString();
    }

    // ------------------------------------------- 1.0.18: значение в точке (тап по карте)
    // Тап в WebView → MW.pointQuery(...) → фон: GetFeatureInfo активного слоя
    // (EPSG:3857, I/J в пикселях запроса) → разбор PointValues → плашка внизу карты.
    // Сеть только в фоне, ошибки молча («нет данных»), один запрос на тап.

    private void showPointValue(String text) {
        if (pointValue == null) return;
        pointValue.setText(text);
        pointValue.setVisibility(View.VISIBLE);
    }

    private void hidePointValue() {
        // 1.0.20: смена слоя/кадра отменяет ответы GetFeatureInfo, которые ещё в полёте
        pointSeq.incrementAndGet();
        pointKey = "";
        if (pointValue != null) pointValue.setVisibility(View.GONE);
    }

    /** Запрос и разбор — только из фонового потока. */
    private String pointText(String id, double minx, double miny, double maxx, double maxy,
                             double cssW, double cssH, double dpr,
                             double fx, double fy, double timeSec) {
        String nid = MapLayers.normalize(id);
        boolean fc = MapLayers.ID_RADAR.equals(nid) && curFrameForecast;
        String layer = PointValues.queryLayer(nid, snowRadar, fc);
        String style = PointValues.queryStyle(nid, snowRadar);
        String url = PointValues.featureInfoUrl(layer, style, minx, miny, maxx, maxy,
                cssW, cssH, dpr, fx, fy, Math.round(timeSec * 1000.0),
                PointValues.queryWithTime(nid));
        String body = null;
        try {
            body = Http.get(url);
        } catch (RuntimeException ignored) {
        }
        if (body == null || body.length() == 0) return getString(R.string.point_no_data);
        return formatPoint(PointValues.parse(nid, body));
    }

    /** Плашка значения: вид из PointValues → строка ресурса (числа — точка как разделитель). */
    private String formatPoint(PointValues.Result r) {
        if (r == null) return getString(R.string.point_no_data);
        switch (r.kind) {
            case PointValues.KIND_WIND:
                return String.format(Locale.US, getString(R.string.point_wind), Math.round(r.value));
            case PointValues.KIND_GUST:
                return String.format(Locale.US, getString(R.string.point_gust), Math.round(r.value));
            case PointValues.KIND_PRECIP:
                return String.format(Locale.US, getString(R.string.point_precip), r.value);
            case PointValues.KIND_RADAR:
                return String.format(Locale.US,
                        getString(snowRadar ? R.string.point_radar_snow : R.string.point_radar),
                        r.value);
            case PointValues.KIND_LIGHTNING:
                return String.format(Locale.US, getString(R.string.point_lightning), r.value);
            case PointValues.KIND_LIGHTNING_NONE:
                return getString(R.string.point_lightning_none);
            case PointValues.KIND_ALERT:
                return String.format(Locale.US, getString(R.string.point_alert),
                        r.text == null ? "" : r.text);
            case PointValues.KIND_ALERT_NONE:
                return getString(R.string.point_alert_none);
            default:
                return getString(R.string.point_no_data);
        }
    }

    public class Bridge {

        @JavascriptInterface
        public String init() {
            boolean sn = resolveSnowRadar();
            jsInitialized = true;
            StringBuilder b = new StringBuilder("{");
            b.append("\"lat\":").append(String.format(Locale.US, "%.5f", city.lat)).append(',');
            b.append("\"lon\":").append(String.format(Locale.US, "%.5f", city.lon)).append(',');
            b.append("\"name\":").append(jsonStr(city.name)).append(',');
            b.append("\"dark\":").append(palette.dark).append(',');
            b.append("\"bg\":").append(jsonStr(hex(palette.bg))).append(',');
            b.append("\"surface\":").append(jsonStr(hex(palette.surface))).append(',');
            b.append("\"accent\":").append(jsonStr(hex(palette.accent))).append(',');
            b.append("\"text\":").append(jsonStr(hex(palette.text))).append(',');
            b.append("\"alerts\":").append(alertsJson(alerts)).append(',');
            b.append("\"speed\":").append(store.radarSpeed()).append(',');
            // 1.0.15: контур покрытия радаров (тумблер в настройках)
            b.append("\"coverage\":").append(store.radarCoverage()).append(',');
            // 1.0.24: порог интенсивности радара (индекс палитры; 0 — фильтр выключен)
            b.append("\"minIdx\":").append(RadarFilter.minIndex(store.radarMinLevel())).append(',');
            // 1.0.16: выбранный слой карты и признак снежного радара (контур покрытия)
            b.append("\"layer\":").append(jsonStr(curLayer)).append(',');
            b.append("\"snow\":").append(sn).append(',');
            b.append("\"lang\":").append(jsonStr(Locale.getDefault().getLanguage()));
            return b.append('}').toString();
        }

        /**
         * Радар ECCC GeoMet: кадры (epoch-секунды) + параметры WMS + строки атрибуции.
         * 1.0.15: только кэш, без сети — JS не должен ждать GetCapabilities; свежий
         * документ подтягивается в фоне (см. onCreate) и по geometRefresh().
         */
        private volatile String geometCache;
        private volatile long geometCacheAt;

        void invalidateGeometCache() {
            geometCache = null;
            geometCacheAt = 0L;
        }

        /** Актуальная настройка контура покрытия (перечитывается на reloadRadar). */
        @JavascriptInterface
        public boolean radarCoverage() {
            return store.radarCoverage();
        }

        /** 1.0.24: порог интенсивности — индекс палитры (0 — выкл.), перечитывается на reloadRadar. */
        @JavascriptInterface
        public int radarMinIdx() {
            return RadarFilter.minIndex(store.radarMinLevel());
        }

        /** 1.0.24: подпись активного порога к статусу карты («≥ 0.2 cm/h»), "" — выкл. */
        @JavascriptInterface
        public String radarFilterLabel() {
            return RadarFilter.statusLabel(store.radarMinLevel(), snowRadar);
        }

        @JavascriptInterface
        public String geomet() {
            // 1.0.17: MW.geomet() зовётся из JS на каждый loadRadar() и читает 6 файлов +
            // разбирает GetCapabilities; кэшируем готовый JSON на 60 с (сброс — geometRefresh).
            long nowMs = android.os.SystemClock.uptimeMillis();
            if (geometCache != null && nowMs - geometCacheAt < 60000L) return geometCache;
            Fetchers.GeometRadar gr = Fetchers.geometRadarCached(store);
            long[] times = gr == null ? new long[0] : gr.times;
            StringBuilder b = new StringBuilder("{");
            b.append("\"base\":").append(jsonStr(Fetchers.GEOMET_WMS)).append(',');
            b.append("\"rain\":{\"layer\":").append(jsonStr(Fetchers.GEOMET_RAIN_LAYER))
                    .append(",\"style\":").append(jsonStr(Fetchers.GEOMET_RAIN_STYLE)).append("},");
            b.append("\"snow\":{\"layer\":").append(jsonStr(Fetchers.GEOMET_SNOW_LAYER))
                    .append(",\"style\":").append(jsonStr(Fetchers.GEOMET_SNOW_STYLE)).append("},");
            b.append("\"attribution\":").append(jsonStr(getString(R.string.radar_attribution))).append(',');
            b.append("\"nodata\":").append(jsonStr(getString(R.string.radar_no_data))).append(',');
            b.append("\"framesFmt\":").append(jsonStr(getString(R.string.radar_frames_fmt))).append(',');
            b.append("\"fromCaps\":").append(gr != null && gr.fromCaps).append(',');
            b.append("\"stale\":").append(gr != null && gr.stale).append(',');
            b.append("\"covTime\":").append(gr == null ? 0L : gr.coverageTime / 1000L).append(',');
            // 1.0.16: время кадра снежного контура покрытия (RADAR_COVERAGE_RSNO.INV)
            b.append("\"covTimeSnow\":").append(gr == null ? 0L : gr.coverageTimeSnow / 1000L).append(',');
            // 1.0.15: слои прогноза (экстраполяция на час вперёд) — свои слои и свои времена
            b.append("\"fc\":{\"rain\":{\"layer\":").append(jsonStr(RadarUrls.LAYER_RAIN_FC))
                    .append(",\"style\":").append(jsonStr(RadarUrls.STYLE_RAIN_FC)).append(",\"times\":");
            appendSeconds(b, gr == null ? new long[0] : gr.forecastRain);
            b.append("},\"snow\":{\"layer\":").append(jsonStr(RadarUrls.LAYER_SNOW_FC))
                    .append(",\"style\":").append(jsonStr(RadarUrls.STYLE_SNOW_FC)).append(",\"times\":");
            appendSeconds(b, gr == null ? new long[0] : gr.forecastSnow);
            b.append("}},");
            b.append("\"times\":[");
            for (int i = 0; i < times.length; i++) {
                if (i > 0) b.append(',');
                b.append(times[i] / 1000L);
            }
            geometCache = b.append("]}").toString();
            geometCacheAt = nowMs;
            return geometCache;
        }

        /**
         * 1.0.16: параметры не-радарных слоёв карты (ветер, порывы, осадки, молнии,
         * предупреждения): имя слоя GeoMet, стиль, время текущего кадра (epoch-секунды),
         * нужен ли TIME, нужен ли INTERPOLATION (только радару) и прозрачность наложения.
         * Только кэш, без сети: JS не должен ждать GetCapabilities (свежий документ
         * подтягивает warmLayer() и просит перерисовать слой).
         */
        @JavascriptInterface
        public String layerSpecs() {
            long now = System.currentTimeMillis();
            StringBuilder b = new StringBuilder("{");
            MapLayers.Spec[] all = MapLayers.all();
            boolean first = true;
            for (int i = 0; i < all.length; i++) {
                MapLayers.Spec sp = all[i];
                if (sp.radar) continue;
                long t = 0;
                if (sp.useTime) {
                    try {
                        t = Fetchers.geometLayerTimeCached(store, sp.layer, now);
                    } catch (RuntimeException ignored) {
                        t = 0;
                    }
                    if (t <= 0) t = now - (now % Math.max(1L, sp.defaultStepMs));
                }
                if (!first) b.append(',');
                first = false;
                b.append(jsonStr(sp.id)).append(":{");
                b.append("\"layer\":").append(jsonStr(sp.layer));
                b.append(",\"style\":").append(jsonStr(sp.style));
                b.append(",\"time\":").append(t / 1000L);
                b.append(",\"useTime\":").append(sp.useTime);
                b.append(",\"interp\":").append(sp.interpolation);
                b.append(",\"opacity\":").append(String.format(Locale.US, "%.2f", sp.opacity));
                b.append('}');
            }
            return b.append('}').toString();
        }

        /**
         * 1.0.16: URL GetMap слоя карты. Правила GeoMet по слоям (MapLayers):
         * INTERPOLATION=TRUE — только радарным слоям, TIME — только если у слоя есть
         * Dimension времени (у Current-Alerts его нет).
         */
        @JavascriptInterface
        public String layerUrl(String layer, String style,
                               double minx, double miny, double maxx, double maxy,
                               double cssW, double cssH, double dpr,
                               double timeSec, boolean interpolation, boolean withTime) {
            return Fetchers.geometLayerUrl(layer, style, minx, miny, maxx, maxy, cssW, cssH, dpr,
                    Math.round(timeSec * 1000.0), interpolation, withTime);
        }

        /**
         * 1.0.18: значение в точке — тап по карте. Один тап = один запрос; сеть и
         * разбор ответа идут в фоне (UI-поток не блокируется), ошибки молча дают
         * плашку «нет данных». fx/fy — доля точки внутри видимого экстента (0..1).
         */
        @JavascriptInterface
        public void pointQuery(final String id,
                               final double minx, final double miny,
                               final double maxx, final double maxy,
                               final double cssW, final double cssH, final double dpr,
                               final double fx, final double fy, final double timeSec) {
            // 1.0.20: у каждого тапа свой номер и ключ (слой|кадр|точка). Ответ, пришедший
            // после другого тапа или смены кадра, не должен перезаписывать плашку.
            final int seq = pointSeq.incrementAndGet();
            final String key = MapLayers.normalize(id) + "|" + Math.round(timeSec * 1000.0) + "|"
                    + String.format(Locale.US, "%.4f,%.4f", fx, fy) + "|" + (snowRadar ? "snow" : "rain");
            pointKey = key;
            App.pool().execute(new Runnable() {
                @Override
                public void run() {
                    String text;
                    try {
                        text = pointText(id, minx, miny, maxx, maxy, cssW, cssH, dpr,
                                fx, fy, timeSec);
                    } catch (RuntimeException e) {
                        text = getString(R.string.point_no_data);
                    }
                    final String out = text == null ? getString(R.string.point_no_data) : text;
                    App.runUi(MapActivity.this, new Runnable() {
                        @Override
                        public void run() {
                            if (seq != pointSeq.get() || !key.equals(pointKey)) return;
                            showPointValue(out);
                        }
                    });
                }
            });
        }

        /**
         * 1.0.15: URL GetMap одной картинки на кадр для видимого экстента. Собирает
         * модуль com.minis.weather.radar.RadarUrls (WIDTH/HEIGHT = css × dpr,
         * INTERPOLATION=TRUE, CRS=EPSG:3857, BBOX в метрах, без no-cache параметров).
         */
        @JavascriptInterface
        public String geometUrl(String layer, String style,
                                double minx, double miny, double maxx, double maxy,
                                double cssW, double cssH, double dpr, double timeSec) {
            return Fetchers.geometImageUrl(layer, style, minx, miny, maxx, maxy,
                    cssW, cssH, dpr, Math.round(timeSec * 1000.0));
        }

        /**
         * 1.0.15: URL контура покрытия радаров (слой RADAR_COVERAGE_*.INV, стиль под тему
         * карты, без INTERPOLATION — сервер иначе отвечает ServiceException).
         */
        @JavascriptInterface
        public String geometCovUrl(boolean snow, boolean darkTheme,
                                   double minx, double miny, double maxx, double maxy,
                                   double cssW, double cssH, double dpr, double timeSec) {
            return com.minis.weather.radar.RadarUrls.coverageMapUrl(snow, darkTheme,
                    minx, miny, maxx, maxy, cssW, cssH, dpr, Math.round(timeSec * 1000.0));
        }

        /** 1.0.15: тёмная ли сейчас тема карты (для выбора стиля контура покрытия). */
        @JavascriptInterface
        public boolean radarDarkTheme() {
            return palette != null && palette.dark;
        }

        /**
         * 1.0.15: ошибка загрузки кадра в WebView → перезапросить экстент времени
         * (GetCapabilities), как в официальном примере ECCC. Не чаще раза в минуту.
         */
        @JavascriptInterface
        public void geometRefresh() {
            invalidateGeometCache();
            long now = System.currentTimeMillis();
            if (now - lastRadarRefresh < 60000L) return;
            lastRadarRefresh = now;
            App.pool().execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Fetchers.geometRadar(store, true);
                    } catch (RuntimeException ignored) {
                    }
                    invalidateGeometCache();
                    evalRadarReload();
                }
            });
        }

        @JavascriptInterface
        public String radar() {
            com.minis.weather.data.Parse.RadarIndex ri = Fetchers.radar(store, false);
            if (ri == null) return "";
            StringBuilder b = new StringBuilder("{");
            b.append("\"host\":").append(jsonStr(ri.host)).append(",\"times\":[");
            for (int i = 0; i < ri.times.length; i++) {
                if (i > 0) b.append(',');
                b.append(ri.times[i]);
            }
            b.append("],\"paths\":[");
            for (int i = 0; i < ri.paths.length; i++) {
                if (i > 0) b.append(',');
                b.append(jsonStr(ri.paths[i]));
            }
            return b.append("]}").toString();
        }

        @JavascriptInterface
        public void frame(final int index, final int total, final String time) {
            frame(index, total, time, false);
        }

        /**
         * 1.0.15: кадр + признак прогноза (экстраполяция GeoMet). Кадры прогноза
         * помечаются в подписи словом «прогноз» и цветом акцента — видно, где
         * наблюдение, а где экстраполяция.
         */
        @JavascriptInterface
        public void frame(final int index, final int total, final String time, final boolean forecast) {
            final int offsetMin = frameOffsetMin;
            curFrameForecast = forecast;
            App.runUi(MapActivity.this, new Runnable() {
                @Override
                public void run() {
                    // 1.0.13: в метке только время кадра (позицию «i/n» показывает SeekBar) —
                    // иначе «12/12 14:20» не влезает в фиксированные 64dp и обрезается
                    if (frameLabel != null) {
                        final String want;
                        final int wantColor;
                        if (!MapLayers.ID_RADAR.equals(curLayer)) {
                            // 1.0.16: подпись слоя — имя слоя + время кадра
                            want = layerTitle(curLayer) + " · " + time;
                            wantColor = palette.text;
                        } else {
                            // 1.0.20: бейдж режима — «Forecast +Nm» в 2 строки, чтобы не двигать SeekBar
                            want = forecast
                                    ? time + "\n" + getString(R.string.radar_forecast_tag)
                                    + (offsetMin > 0 ? " +" + offsetMin + "m" : "") : time;
                            wantColor = forecast ? palette.accent : palette.muted;
                        }
                        // 1.0.17: setText только при изменении — иначе relayout на каждом тике
                        if (frameLabel.getTag() == null || !want.equals(frameLabel.getTag())) {
                            frameLabel.setTag(want);
                            frameLabel.setText(want);
                            frameLabel.setTextColor(wantColor);
                        }
                    }
                    // 1.0.20: кадр сменился — значение в точке от прошлого кадра больше не верно
                    if (pointValue != null && pointValue.getVisibility() == View.VISIBLE) hidePointValue();
                    // 1.0.13: позиция кадра — в нативный SeekBar; fromJs глушит обратный вызов
                    if (seek != null && total > 0) {
                        fromJs = true;
                        // 1.0.17: setMax только при смене числа кадров (он триггерит
                        // пересчёт/перерисовку SeekBar), а не на каждом тике анимации
                        if (seek.getMax() != total - 1) seek.setMax(total - 1);
                        int pos = Math.max(0, Math.min(total - 1, index));
                        if (!userSeeking && seek.getProgress() != pos) seek.setProgress(pos);
                        fromJs = false;
                    }
                }
            });
        }

        /** 1.0.20: смещение кадра прогноза в минутах (0 — наблюдённый кадр). */
        @JavascriptInterface
        public void frameOffset(final int minutes) {
            frameOffsetMin = minutes > 0 ? minutes : 0;
        }

        /**
         * 1.0.20: где на таймлайне граница «наблюдение → прогноз» (индекс последнего
         * наблюдённого кадра и всего кадров). По ней рисуется разделитель «now».
         */
        @JavascriptInterface
        public void frameNow(final int lastObs, final int total) {
            App.runUi(MapActivity.this, new Runnable() {
                @Override
                public void run() {
                    nowIndex = lastObs;
                    frameTotal = total;
                    placeNowDivider();
                }
            });
        }

        @JavascriptInterface
        public void status(final String msg) {
            App.runUi(MapActivity.this, new Runnable() {
                @Override
                public void run() {
                    status.setText(msg);
                }
            });
        }

        private String hex(int c) {
            return String.format(Locale.US, "#%06X", c & 0xFFFFFF);
        }
    }
}
