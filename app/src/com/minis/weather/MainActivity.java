package com.minis.weather;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.data.MoonPhase;
import com.minis.weather.data.Parse;
import com.minis.weather.data.Store;
import com.minis.weather.data.Wmo;
import com.minis.weather.location.Locator;
import com.minis.weather.radar.MapLayers;
import com.minis.weather.roof.RoofWindow;
import com.minis.weather.theme.AlertColors;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Contrast;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.ui.ButtonSpec;
import com.minis.weather.ui.Buttons;
import com.minis.weather.ui.DailyView;
import com.minis.weather.ui.MetricVisuals;
import com.minis.weather.ui.PullScrollView;
import com.minis.weather.ui.Radii;
import com.minis.weather.ui.Ui;
import com.minis.weather.ui.WeatherMetricChart;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

/**
 * Главный экран Minis Weather в стиле Apple Weather + единый дизайн Minis:
 *  - компактная шапка с городом и крупной температурой;
 *  - интерактивная почасовая карточка с переключателем (Темп. | Осадки | Ветер);
 *  - 10-дневный прогноз с точкой текущей температуры (тап → многодневный график);
 *  - 2-колоночные визуальные карточки (компас ветра, барометр, дуга солнца, фаза Луны,
 *    шкалы УФ / AQHI / «Ощущается», осадки, влажность и точка росы, видимость, кровля),
 *    КАЖДАЯ карточка кликабельна и открывает свой интерактивный многодневный график;
 *  - плавающая капсула навигации снизу (в полноэкранном режиме сворачивается в кнопку слева).
 */
public class MainActivity extends Activity {

    private static final int HOURLY_TEMP = 0;
    private static final int HOURLY_PRECIP = 1;
    private static final int HOURLY_WIND = 2;

    private Store store;
    private Palette palette;
    private LinearLayout content;
    private FrameLayout root;
    private TextView tabWeather;
    private TextView tabMap;
    private TextView tabSettings;
    private View tabbar;
    private TextView navFab;
    private TextView tabCollapse;
    private boolean appliedFullscreen;
    private int appliedFontScale;
    private boolean navExpanded;
    private int lastScrollY;
    private int hourlyMode = HOURLY_TEMP;
    private ExecutorService io() { return App.pool(); }

    private Models.Forecast forecast;
    private long fetchedAt;
    private boolean loading;
    private final java.util.concurrent.atomic.AtomicInteger loadSeq =
            new java.util.concurrent.atomic.AtomicInteger(0);
    private Models.Alerts alerts;
    private Models.CityPage cityPage;
    private Models.Aqhi aqhi;
    private String statusLine = "";
    private TextView refreshHint;

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(AppFont.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        palette = ThemeManager.resolve(this, store);
        Ui.applyWindowTheme(this, palette);
        setContentView(R.layout.activity_main);
        root = findViewById(R.id.root);
        content = findViewById(R.id.content);
        Ui.applyWindow(this, palette);
        appliedFullscreen = store.fullscreen();
        appliedFontScale = store.appFontScale();
        Ui.applyInsets(findViewById(R.id.scroll), Ui.EDGE_TOP | Ui.EDGE_BOTTOM);
        Ui.applyInsets(findViewById(R.id.navOverlay), Ui.EDGE_BOTTOM);
        Ui.applyInsets(findViewById(R.id.refreshHint), Ui.EDGE_TOP);
        Ui.tint(root, palette);
        root.setBackgroundColor(palette.bg);

        tabbar = findViewById(R.id.tabbar);
        navFab = findViewById(R.id.navFab);
        tabCollapse = findViewById(R.id.tabCollapse);
        tabWeather = findViewById(R.id.tabWeather);
        tabMap = findViewById(R.id.tabMap);
        tabSettings = findViewById(R.id.tabSettings);
        styleTabs();
        if (navFab != null) {
            navFab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    navExpanded = true;
                    updateFullscreenNav();
                }
            });
        }
        if (tabCollapse != null) {
            tabCollapse.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    navExpanded = false;
                    updateFullscreenNav();
                }
            });
        }
        tabWeather.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(true);
            }
        });
        tabMap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MapActivity.class));
            }
        });
        tabSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        refreshHint = findViewById(R.id.refreshHint);
        if (refreshHint != null) {
            refreshHint.setTextColor(palette.muted);
            refreshHint.setBackground(Ui.round(palette.surfaceVariant, 999f, this));
        }
        PullScrollView scroll = findViewById(R.id.scroll);
        if (scroll != null) {
            scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    if (appliedFullscreen && navExpanded && scrollY - lastScrollY > Ui.dp(MainActivity.this, 18)) {
                        navExpanded = false;
                        updateFullscreenNav();
                    }
                    lastScrollY = scrollY;
                }
            });
            scroll.setOnPullListener(new PullScrollView.OnPullListener() {
                @Override
                public void onPull(float progress) {
                    if (refreshHint == null) return;
                    if (progress <= 0f) {
                        if (!loading) refreshHint.setVisibility(View.GONE);
                        return;
                    }
                    refreshHint.setText(R.string.refresh_pull_hint);
                    refreshHint.setVisibility(View.VISIBLE);
                    refreshHint.setAlpha(0.35f + 0.65f * progress);
                }

                @Override
                public void onRefresh() {
                    if (refreshHint != null) {
                        refreshHint.setText(R.string.refresh_running);
                        refreshHint.setAlpha(1f);
                        refreshHint.setVisibility(View.VISIBLE);
                    }
                    load(true);
                }
            });
        }
        maybeAskLocation();
        load(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Palette p = ThemeManager.resolve(this, store);
        if (p.bg != palette.bg || p.accent != palette.accent || p.dark != palette.dark
                || store.fullscreen() != appliedFullscreen
                || store.appFontScale() != appliedFontScale) {
            recreate();
            return;
        }
        Ui.applyFullscreen(this, appliedFullscreen);
        styleTabs();
        updateFullscreenNav();
        if (forecast != null) render();
        else if (!loading) load(false);
        long age = System.currentTimeMillis() - fetchedAt;
        if (!loading && (forecast == null || age > STALE_MS)) load(true);
    }

    private static final long STALE_MS = 10 * 60 * 1000L;

    private void styleTabs() {
        TextView[] tabs = {tabWeather, tabMap, tabSettings};
        for (int i = 0; i < tabs.length; i++) {
            TextView t = tabs[i];
            if (t == null) continue;
            t.setClickable(true);
            t.setFocusable(true);
            t.setMinHeight(Ui.dp(this, ButtonSpec.H_DP));
            t.setMinWidth(Ui.dp(this, ButtonSpec.H_DP));
            int padH = Math.max(Ui.dp(this, 10), Math.round(Ui.dp(this, 18) / Math.max(1f, Ui.fontScale(this))));
            t.setPadding(padH, 0, padH, 0);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            boolean active = i == 0;
            t.setSelected(active);
            t.setBackground(Ui.tabBg(palette, active, this));
            t.setTextColor(active ? palette.accentOn(palette.surfaceVariant) : palette.muted);
            t.setTypeface(AppFont.typeface(this), active ? Typeface.BOLD : Typeface.NORMAL);
        }
        if (navFab != null) {
            navFab.setBackground(Ui.floatingCapsule(palette, this));
            navFab.setTextColor(palette.text);
            navFab.setPadding(0, 0, 0, 0);
        }
        if (tabCollapse != null) {
            int ripple = (palette.accent & 0x00FFFFFF) | 0x2A000000;
            tabCollapse.setBackground(Ui.rippleBg(ripple, 0x00000000, 999f, this));
            tabCollapse.setTextColor(palette.muted);
            tabCollapse.setPadding(0, 0, 0, 0);
        }
        updateFullscreenNav();
    }

    private void updateFullscreenNav() {
        if (tabbar == null) return;
        if (!appliedFullscreen) {
            tabbar.setVisibility(View.VISIBLE);
            if (navFab != null) navFab.setVisibility(View.GONE);
            if (tabCollapse != null) tabCollapse.setVisibility(View.GONE);
        } else if (navExpanded) {
            tabbar.setVisibility(View.VISIBLE);
            if (navFab != null) navFab.setVisibility(View.GONE);
            if (tabCollapse != null) tabCollapse.setVisibility(View.VISIBLE);
        } else {
            tabbar.setVisibility(View.GONE);
            if (navFab != null) navFab.setVisibility(View.VISIBLE);
            if (tabCollapse != null) tabCollapse.setVisibility(View.GONE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && store != null) {
            Ui.applyFullscreen(this, store.fullscreen());
        }
    }

    private void maybeAskLocation() {
        if (!store.useLocation()) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 77);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 77) load(true);
    }

    private void load(final boolean force) {
        final int seq = loadSeq.incrementAndGet();
        final Models.City city = store.activeCity();
        if (city == null) {
            forecast = null;
            alerts = null;
            cityPage = null;
            aqhi = null;
            statusLine = "";
            loading = false;
            render();
            return;
        }
        statusLine = getString(R.string.loading);
        if (forecast == null) render();
        loading = true;
        io().execute(new Runnable() {
            @Override
            public void run() {
                Models.City c = city;
                if (c.current) {
                    double[] loc = Locator.locate(MainActivity.this, store);
                    if (loc == null) loc = new double[]{c.lat, c.lon};
                    c.lat = loc[0];
                    c.lon = loc[1];
                    c.name = store.get(Store.K_CURRENT_NAME, getString(R.string.city_current));
                    store.setCurrentName(c.name);
                }
                final Models.Forecast f = Fetchers.forecast(store, c, force);
                final Models.Alerts a = Fetchers.alerts(store, c, force);
                final Models.CityPage cp = Fetchers.cityPage(store, c, force);
                final Models.Aqhi aq = Fetchers.aqhi(store, c, force);
                if (store.rainEnabled()) {
                    try {
                        com.minis.weather.notify.RainNotifier.check(MainActivity.this, store, c, force);
                    } catch (RuntimeException ignored) {
                    }
                }
                App.runUi(MainActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        if (seq != loadSeq.get()) return;
                        forecast = f;
                        alerts = a;
                        cityPage = cp;
                        aqhi = aq;
                        statusLine = f == null ? getString(R.string.err_no_network) : "";
                        if (f != null) fetchedAt = System.currentTimeMillis();
                        loading = false;
                        render();
                    }
                });
            }
        });
    }

    private void openMetricChart(String metric, int dayIndex) {
        Intent i = new Intent(MainActivity.this, DayActivity.class);
        i.putExtra(DayActivity.EXTRA_INDEX, dayIndex);
        i.putExtra(DayActivity.EXTRA_METRIC, metric);
        if (forecast != null && forecast.daily != null
                && dayIndex >= 0 && dayIndex < forecast.daily.length) {
            i.putExtra(DayActivity.EXTRA_DATE, forecast.daily[dayIndex].dateIso);
        }
        startActivity(i);
    }

    private void openMapLayer(String layerId) {
        Intent i = new Intent(MainActivity.this, MapActivity.class);
        if (layerId != null) i.putExtra(MapActivity.EXTRA_LAYER, layerId);
        startActivity(i);
    }

    private void renderEmpty() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 24), Ui.dp(this, 48), Ui.dp(this, 24), Ui.dp(this, 24));

        TextView t = Ui.text(this, palette, R.string.city_empty_title, 20f, palette.text, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t);

        TextView hint = Ui.text(this, palette, R.string.city_empty_hint, 15f, palette.muted, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 20));
        box.addView(hint);

        TextView add = Buttons.make(this, palette, ButtonSpec.Role.PRIMARY, R.string.city_add,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(MainActivity.this, CityPickerActivity.class));
                    }
                });
        box.addView(add);

        content.addView(box);
    }

    private TextView chip(String text, final String targetMetric) {
        TextView t = Ui.text(this, palette, 0, 13f, palette.text, false);
        t.setText(text);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        t.setBackground(Ui.round(palette.surfaceVariant, 999f, this));
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMetricChart(targetMetric, 0);
            }
        });
        return t;
    }

    private RoofWindow.Window roofWindow(Models.Forecast f, long nowMs) {
        return RoofWindow.find(f.hourly, nowMs, f.utcOffsetSec,
                store.roofGustKmh(), store.roofPrecipPct(),
                store.roofWorkStartHour(), store.roofWorkEndHour(),
                store.roofTempMinC(), store.roofTempMaxC(),
                store.roofFeelsMinC(), store.roofFeelsMaxC());
    }

    private RoofWindow.NowStatus roofNowStatus(Models.Forecast f, long nowMs) {
        return RoofWindow.checkNow(f.hourly, nowMs, f.utcOffsetSec,
                store.roofGustKmh(), store.roofPrecipPct(),
                store.roofWorkStartHour(), store.roofWorkEndHour(),
                store.roofTempMinC(), store.roofTempMaxC(),
                store.roofFeelsMinC(), store.roofFeelsMaxC());
    }

    private String roofText(RoofWindow.Window w) {
        return RoofWindow.format(w, new RoofWindow.Labels() {
            @Override
            public String now() {
                return getString(R.string.roof_now);
            }

            @Override
            public String today(String from, String to) {
                return getString(R.string.roof_today, from, to);
            }

            @Override
            public String tomorrow(String from, String to) {
                return getString(R.string.roof_tomorrow, from, to);
            }

            @Override
            public String none() {
                return getString(R.string.roof_none);
            }
        });
    }

    private String roofReasonText(RoofWindow.Window w, RoofWindow.NowStatus st, String units) {
        int gustLimit = store.roofGustKmh();
        int precipLimit = store.roofPrecipPct();
        int tempMin = store.roofTempMinC();
        int tempMax = store.roofTempMaxC();
        int feelsMin = store.roofFeelsMinC();
        int feelsMax = store.roofFeelsMaxC();
        int startH = store.roofWorkStartHour();
        int endH = store.roofWorkEndHour();
        String gNow = Fmt.wind(st.gustKmh, units);
        String gLim = Fmt.wind(gustLimit, units);
        if (w.kind == RoofWindow.KIND_NOW) {
            return getString(R.string.roof_reason_now_until,
                    RoofWindow.endHm(w), Fmt.tempFull(st.tempC, units),
                    Fmt.tempFull(st.feelsC, units), gNow, st.precipPct);
        }
        if (st.reason == RoofWindow.REASON_OUTSIDE_HOURS) {
            return getString(R.string.roof_reason_hours, RoofWindow.hoursRange(startH, endH));
        }
        StringBuilder parts = new StringBuilder();
        if (st.gustBad) {
            parts.append(getString(R.string.roof_part_gust, gNow, gLim));
        }
        if (st.precipBad) {
            if (parts.length() > 0) parts.append(", ");
            parts.append(getString(R.string.roof_part_precip, st.precipPct, precipLimit));
        }
        if (st.tempLowBad) {
            if (parts.length() > 0) parts.append(", ");
            parts.append(getString(R.string.roof_part_temp,
                    Fmt.tempFull(st.tempC, units), Fmt.tempFull(tempMin, units)));
        } else if (st.tempHighBad) {
            if (parts.length() > 0) parts.append(", ");
            parts.append(getString(R.string.roof_part_temp_high,
                    Fmt.tempFull(st.tempC, units), Fmt.tempFull(tempMax, units)));
        }
        if (st.feelsLowBad) {
            if (parts.length() > 0) parts.append(", ");
            parts.append(getString(R.string.roof_part_feels,
                    Fmt.tempFull(st.feelsC, units), Fmt.tempFull(feelsMin, units)));
        } else if (st.feelsHighBad) {
            if (parts.length() > 0) parts.append(", ");
            parts.append(getString(R.string.roof_part_feels_high,
                    Fmt.tempFull(st.feelsC, units), Fmt.tempFull(feelsMax, units)));
        }
        if (parts.length() > 0) {
            return getString(R.string.roof_reason_now_prefix, parts.toString());
        }
        return "";
    }

    private String roofTargetMetric(RoofWindow.NowStatus st) {
        if (st != null && !st.gustBad) {
            if (st.precipBad && !st.tempBad && !st.feelsBad) return WeatherMetricChart.METRIC_PRECIP;
            if (st.feelsBad && !st.tempBad) return WeatherMetricChart.METRIC_FEELS;
            if (st.tempBad) return WeatherMetricChart.METRIC_TEMP;
        }
        return WeatherMetricChart.METRIC_WIND;
    }

    private View roofBanner(RoofWindow.Window w, final RoofWindow.NowStatus st) {
        TextView b = Ui.text(this, palette, 0, 14.5f, palette.text, true);
        b.setText(roofText(w));
        b.setGravity(Gravity.CENTER);
        b.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        Ui.touch(b, palette, palette.surfaceVariant, 20f);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMetricChart(roofTargetMetric(st), 0);
            }
        });
        return b;
    }

    private String ageText() {
        long ts = forecast != null && forecast.fetchedAt > 0 ? forecast.fetchedAt : fetchedAt;
        if (ts <= 0) return "";
        long age = System.currentTimeMillis() - ts;
        int bucket = Fmt.ageBucket(age);
        if (bucket == 0) return getString(R.string.updated_just);
        if (bucket == 1) return getString(R.string.updated_min, Fmt.ageValue(age));
        return getString(R.string.updated_hour, Fmt.ageValue(age));
    }

    private void render() {
        content.removeAllViews();
        if (refreshHint != null && !loading) refreshHint.setVisibility(View.GONE);
        final String units = store.units();
        Models.City city = store.activeCity();
        if (city == null) {
            renderEmpty();
            return;
        }
        Models.City cityShown = city;
        if (city.current) {
            double[] loc = store.lastLocation();
            if (loc == null) loc = new double[]{city.lat, city.lon};
            Models.City tmp = new Models.City();
            tmp.current = true;
            tmp.name = store.get(Store.K_CURRENT_NAME, getString(R.string.city_current));
            tmp.lat = loc[0];
            tmp.lon = loc[1];
            cityShown = tmp;
        }

        // ---------- 1. Hero-шапка (в стиле Apple Weather) ----------
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));

        TextView cityName = Ui.text(this, palette, 0, 16f, palette.text, true);
        cityName.setText((city.current ? "\u27A4 " : "") + cityShown.name
                + (cityShown.admin1 != null && cityShown.admin1.length() > 0 && !city.current
                ? ", " + cityShown.admin1 : ""));
        Buttons.apply(cityName, palette, ButtonSpec.Role.TONAL);
        cityName.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CityPickerActivity.class));
            }
        });
        head.addView(cityName);

        if (forecast != null) {
            Models.WeatherNow n = forecast.now;

            LinearLayout hero = new LinearLayout(this);
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.setGravity(Gravity.CENTER);
            hero.setPadding(0, Ui.dp(this, 6), 0, 0);
            ImageView heroIcon = new ImageView(this);
            heroIcon.setImageResource(Wmo.condDrawable(n.weatherCode, n.isDay));
            heroIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            heroIcon.setContentDescription(getString(Wmo.textRes(n.weatherCode)));
            int heroSide = getResources().getDimensionPixelSize(R.dimen.hero_icon_size);
            hero.addView(heroIcon, new LinearLayout.LayoutParams(heroSide, heroSide));

            TextView temp = Ui.text(this, palette, 0, 76f, palette.text, false);
            float heroFs = Math.min(Math.max(1f, Ui.fontScale(this)), 1.22f);
            temp.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.dp(this, 76f) * heroFs);
            temp.setSingleLine(true);
            temp.setText(Fmt.temp(n.tempC, units));
            temp.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tempLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tempLp.leftMargin = Ui.dp(this, 8);
            hero.addView(temp, tempLp);
            hero.setClickable(true);
            hero.setFocusable(true);
            hero.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openMetricChart(WeatherMetricChart.METRIC_TEMP, 0);
                }
            });
            head.addView(hero);

            TextView cond = Ui.text(this, palette, 0, 18f, palette.text, true);
            cond.setText(getString(Wmo.textRes(n.weatherCode)));
            cond.setGravity(Gravity.CENTER);
            head.addView(cond);

            TextView hl = Ui.text(this, palette, 0, 15f, palette.muted, false);
            String hlText = forecast.daily.length > 0
                    ? String.format(Locale.US, getString(R.string.hi_lo),
                    Fmt.temp(forecast.daily[0].tMax, units), Fmt.temp(forecast.daily[0].tMin, units))
                    + "  \u00B7  " + String.format(Locale.US, getString(R.string.feels_like), Fmt.temp(n.feelsC, units))
                    : String.format(Locale.US, getString(R.string.feels_like), Fmt.temp(n.feelsC, units));
            hl.setText(hlText);
            hl.setGravity(Gravity.CENTER);
            hl.setPadding(0, Ui.dp(this, 4), 0, 0);
            head.addView(hl);

            // Кликабельные чипы-пилюли порывов и осадков (тап → сразу график)
            boolean stackChips = Ui.fontScale(this) >= 1.25f;
            LinearLayout chips = new LinearLayout(this);
            chips.setOrientation(stackChips ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            chips.setGravity(Gravity.CENTER);
            chips.setPadding(0, Ui.dp(this, 10), 0, 0);
            chips.addView(chip(getString(R.string.chip_gust, Fmt.wind(n.gustKmh, units)),
                    WeatherMetricChart.METRIC_WIND), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams gapLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (stackChips) gapLp.topMargin = Ui.dp(this, 6);
            else gapLp.leftMargin = Ui.dp(this, 8);
            chips.addView(chip(getString(R.string.chip_precip, Fmt.precip(n.precipMm, units)),
                    WeatherMetricChart.METRIC_PRECIP), gapLp);
            head.addView(chips);

            String age = ageText();
            if (age.length() > 0) {
                TextView updated = Ui.text(this, palette, 0, 12f, palette.muted, false);
                updated.setText(age);
                updated.setGravity(Gravity.CENTER);
                updated.setPadding(0, Ui.dp(this, 6), 0, 0);
                head.addView(updated);
            }

            if (alerts != null && alerts.items.length > 0) {
                Models.AlertItem first = alerts.items[0];
                String txt = alerts.items.length == 1
                        ? getString(R.string.alert_banner_one, bannerTitle(first))
                        : getString(R.string.alert_banner_many, alerts.items.length);
                TextView banner = Ui.text(this, palette, 0, 14f, palette.text, true);
                banner.setText("\u26A0  " + txt);
                banner.setGravity(Gravity.CENTER);
                banner.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
                int sevColor = severityColor(first.type);
                banner.setBackground(Ui.rippleBg((sevColor & 0x00FFFFFF) | 0x33000000, sevColor, 20f, this));
                banner.setTextColor(Contrast.pickInk(sevColor));
                banner.setClickable(true);
                banner.setFocusable(true);
                banner.setMinHeight(Ui.dp(this, Ui.TOUCH_DP));
                banner.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(MainActivity.this, AlertActivity.class));
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, Ui.dp(this, 10), 0, 0);
                head.addView(banner, lp);
            }
        } else {
            TextView t = Ui.text(this, palette, 0, 16f, palette.muted, false);
            t.setText(statusLine.length() > 0 ? statusLine : getString(R.string.loading));
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 30), 0, Ui.dp(this, 30));
            head.addView(t);
        }
        content.addView(head);

        if (forecast == null) return;

        int cardGap = Ui.dp(this, 12);

        // ---------- 2. Интерактивная почасовая карточка (Темп. | Осадки | Ветер) ----------
        content.addView(buildHourlyConditionsCard(units), cardLp(cardGap));

        // ---------- 3. Окна для работы на улице (Outside work windows) ----------
        long nowMs = System.currentTimeMillis();
        RoofWindow.Window workWin = roofWindow(forecast, nowMs);
        RoofWindow.NowStatus workNow = roofNowStatus(forecast, nowMs);
        LinearLayout roofCard = Ui.card(this, palette);
        LinearLayout roofHdrRow = new LinearLayout(this);
        roofHdrRow.setOrientation(LinearLayout.HORIZONTAL);
        roofHdrRow.setGravity(Gravity.CENTER_VERTICAL);
        roofHdrRow.setPadding(0, 0, 0, Ui.dp(this, 8));
        TextView roofHdr = Ui.text(this, palette, R.string.roof_title, 12.5f, palette.muted, true);
        roofHdr.setAllCaps(true);
        roofHdrRow.addView(roofHdr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView roofHoursBtn = Ui.text(this, palette, 0, 12f, palette.accentOn(palette.surface), true);
        roofHoursBtn.setText(RoofWindow.hoursRange(store.roofWorkStartHour(), store.roofWorkEndHour()) + " \u2699");
        roofHoursBtn.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        roofHoursBtn.setClickable(true);
        roofHoursBtn.setFocusable(true);
        roofHoursBtn.setBackground(Ui.rippleBg((palette.accent & 0x00FFFFFF) | 0x24000000, 0x00000000, Radii.buttonDp(), this));
        roofHoursBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, SettingsActivity.class);
                i.putExtra(SettingsActivity.EXTRA_ROOF, true);
                startActivity(i);
            }
        });
        roofHdrRow.addView(roofHoursBtn);
        roofCard.addView(roofHdrRow);
        roofCard.addView(roofBanner(workWin, workNow));
        String reason = roofReasonText(workWin, workNow, units);
        if (reason.length() > 0) {
            TextView reasonTv = Ui.text(this, palette, 0, 12.5f, palette.muted, false);
            reasonTv.setText(reason);
            reasonTv.setGravity(Gravity.CENTER);
            reasonTv.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), 0);
            roofCard.addView(reasonTv);
        }
        content.addView(roofCard, cardLp(cardGap));

        // ---------- 4. Прогноз на 10 дней (тап по дню → график дня) ----------
        LinearLayout dailyCard = Ui.card(this, palette);
        TextView dailyHdr = Ui.text(this, palette, R.string.daily_title, 13f, palette.muted, true);
        dailyHdr.setAllCaps(true);
        dailyHdr.setPadding(0, 0, 0, Ui.dp(this, 8));
        dailyCard.addView(dailyHdr);
        DailyView daily = new DailyView(this, palette);
        daily.setData(forecast, units);
        daily.setOnDayClickListener(new DailyView.OnDayClickListener() {
            @Override
            public void onDayClick(int index) {
                openMetricChart(WeatherMetricChart.METRIC_TEMP, index);
            }
        });
        int dayRowH = Math.round(Ui.dimPx(this, R.dimen.day_row_min_height) * Math.max(1f, Ui.fontScale(this)));
        dailyCard.addView(daily, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dayRowH * Math.max(1, forecast.daily.length)));
        content.addView(dailyCard, cardLp(cardGap));

        // ---------- 5. Быстрая карточка карты/радара (как Wind Map bar в Apple Weather) ----------
        content.addView(buildMapShortcutCard(), cardLp(cardGap));

        // ---------- 6. 2-колоночные интерактивные карточки с визуальными приборами ----------
        content.addView(buildVisualMetricGrid(units), cardLp(cardGap));

        // ---------- 7. Официально от ECCC ----------
        if (cityPage != null) {
            LinearLayout eccc = Ui.card(this, palette);
            TextView eh = Ui.text(this, palette, R.string.eccc_title, 12.5f, palette.muted, true);
            eh.setAllCaps(true);
            eh.setPadding(0, 0, 0, Ui.dp(this, 8));
            eccc.addView(eh);
            TextView t1 = Ui.text(this, palette, 0, 15f, palette.text, true);
            t1.setText(String.format(Locale.US, getString(R.string.eccc_station), cityPage.station));
            eccc.addView(t1);
            TextView t2 = Ui.text(this, palette, 0, 14f, palette.muted, false);
            t2.setText(cityPage.conditionEn + " \u00B7 " + Fmt.temp(cityPage.tempC, units)
                    + (cityPage.windChillC < -50 ? "" : " \u00B7 " + String.format(Locale.US,
                    getString(R.string.feels_like), Fmt.temp(cityPage.windChillC, units))));
            eccc.addView(t2);
            TextView t3 = Ui.text(this, palette, 0, 13f, palette.muted, false);
            t3.setText(String.format(Locale.US, getString(R.string.eccc_updated),
                    new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(new Date(cityPage.updatedAt))));
            eccc.addView(t3);
            if (cityPage.forecastText != null && cityPage.forecastText.length() > 0) {
                TextView t4 = Ui.text(this, palette, 0, 14f, palette.text, false);
                t4.setText(cityPage.forecastText);
                t4.setPadding(0, Ui.dp(this, 8), 0, 0);
                eccc.addView(t4);
            }
            content.addView(eccc, cardLp(cardGap));
        }

        AppFont.applyAll(content);
    }

    private LinearLayout.LayoutParams cardLp(int topMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMarginPx;
        return lp;
    }

    /** Интерактивная почасовая карточка: заголовок + капсула [Темп. | Осадки | Ветер] + лента 24ч. */
    private LinearLayout buildHourlyConditionsCard(final String units) {
        LinearLayout card = Ui.card(this, palette);

        float fs = Math.max(1f, Ui.fontScale(this));
        boolean stackHdr = fs >= 1.2f;
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(stackHdr ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        hdr.setGravity(stackHdr ? Gravity.START : Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView hTitle = Ui.text(this, palette, R.string.hourly_title, 15.5f, palette.text, true);
        TextView hSub = Ui.text(this, palette, 0, 12.5f, palette.muted, false);
        hSub.setText(hourlyMode == HOURLY_PRECIP ? getString(R.string.metric_precip)
                : (hourlyMode == HOURLY_WIND ? getString(R.string.metric_wind) + " (" + Fmt.windUnit(units) + ")"
                : getString(R.string.metric_temp) + " (" + Fmt.tempUnit(units) + ")"));
        titleCol.addView(hTitle);
        titleCol.addView(hSub);
        if (stackHdr) {
            hdr.addView(titleCol, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        // 3-режимная капсула-переключатель (Темп. | Осадки | Ветер)
        LinearLayout pillGroup = new LinearLayout(this);
        pillGroup.setOrientation(LinearLayout.HORIZONTAL);
        pillGroup.setBackground(Ui.round(palette.surfaceVariant, 999f, this));
        int pp = Ui.dp(this, 3);
        pillGroup.setPadding(pp, pp, pp, pp);

        int[] modeRes = {R.string.hourly_mode_temp, R.string.hourly_mode_precip, R.string.hourly_mode_wind};
        int activeInk = Contrast.pickInk(palette.accent);
        for (int i = 0; i < 3; i++) {
            final int m = i;
            boolean active = (hourlyMode == m);
            TextView seg = Ui.text(this, palette, modeRes[i], 12f, active ? activeInk : palette.muted, active);
            seg.setSingleLine(true);
            seg.setEllipsize(android.text.TextUtils.TruncateAt.END);
            seg.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            seg.setGravity(Gravity.CENTER);
            if (active) seg.setBackground(Ui.round(palette.accent, 999f, this));
            seg.setClickable(true);
            seg.setFocusable(true);
            seg.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (hourlyMode != m) {
                        hourlyMode = m;
                        render();
                    }
                }
            });
            if (stackHdr) {
                pillGroup.addView(seg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                pillGroup.addView(seg, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        if (stackHdr) {
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.topMargin = Ui.dp(this, 10);
            hdr.addView(pillGroup, plp);
        } else {
            hdr.addView(pillGroup);
        }
        card.addView(hdr);

        // Горизонтальная лента 24 часов от текущего часа
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 2));

        long nowLocal = System.currentTimeMillis() + forecast.utcOffsetSec * 1000L;
        int start = 0;
        for (int i = 0; i < forecast.hourly.length; i++) {
            long t = Parse.parseIso(forecast.hourly[i].timeIso);
            if (t >= nowLocal - 1800000L) {
                start = i;
                break;
            }
        }
        int end = Math.min(forecast.hourly.length, start + 24);
        final String targetMetric = hourlyMode == HOURLY_PRECIP ? WeatherMetricChart.METRIC_PRECIP
                : (hourlyMode == HOURLY_WIND ? WeatherMetricChart.METRIC_WIND : WeatherMetricChart.METRIC_TEMP);

        int ripple = (palette.accent & 0x00FFFFFF) | 0x22000000;
        int colMinW = Math.round(Ui.dp(this, 56) * fs);
        int colPadH = Ui.dp(this, 8);
        int colPadV = Ui.dp(this, 6);
        for (int i = start; i < end; i++) {
            Models.HourPoint h = forecast.hourly[i];
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(colPadH, colPadV, colPadH, colPadV);
            col.setMinimumWidth(colMinW);
            col.setBackground(Ui.rippleBg(ripple, 0x00000000, 14f, this));
            col.setClickable(true);
            col.setFocusable(true);

            LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

            TextView tTime = Ui.text(this, palette, 0, 12.5f, i == start ? palette.text : palette.muted, i == start);
            tTime.setText(i == start ? getString(R.string.now) : Parse.hm(h.timeIso));
            tTime.setSingleLine(true);
            tTime.setGravity(Gravity.CENTER);
            col.addView(tTime, wrapLp);

            if (hourlyMode == HOURLY_TEMP) {
                ImageView ic = new ImageView(this);
                ic.setImageResource(Wmo.condDrawable(h.weatherCode));
                ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int isz = Ui.dp(this, 28);
                col.addView(ic, Ui.lpMargins(isz, isz, 0, Ui.dp(this, 8), 0, Ui.dp(this, 8)));

                TextView tVal = Ui.text(this, palette, 0, 15.5f, palette.text, true);
                tVal.setText(Fmt.temp(h.tempC, units));
                tVal.setSingleLine(true);
                tVal.setGravity(Gravity.CENTER);
                col.addView(tVal, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else if (hourlyMode == HOURLY_PRECIP) {
                TextView tProb = Ui.text(this, palette, 0, 12f, palette.precip, true);
                tProb.setText(h.probPrecip + "%");
                tProb.setSingleLine(true);
                tProb.setGravity(Gravity.CENTER);
                tProb.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));
                col.addView(tProb, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                TextView tVal = Ui.text(this, palette, 0, 14.5f, palette.text, true);
                tVal.setText(Fmt.precip(h.precipMm, units));
                tVal.setSingleLine(true);
                tVal.setGravity(Gravity.CENTER);
                col.addView(tVal, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                TextView tDir = Ui.text(this, palette, 0, 13f, palette.accent, true);
                tDir.setText(Fmt.compass(h.windDirDeg));
                tDir.setSingleLine(true);
                tDir.setGravity(Gravity.CENTER);
                tDir.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));
                col.addView(tDir, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                TextView tVal = Ui.text(this, palette, 0, 14.5f, palette.text, true);
                tVal.setText(String.valueOf(Math.round(Fmt.windValue(h.windKmh, units))));
                tVal.setSingleLine(true);
                tVal.setGravity(Gravity.CENTER);
                col.addView(tVal, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            col.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openMetricChart(targetMetric, 0);
                }
            });
            strip.addView(col, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        hsv.addView(strip);
        card.addView(hsv);
        return card;
    }

    /** Карточка быстрого перехода на карту/радар (в едином стиле карточек 20dp). */
    private View buildMapShortcutCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 16);
        card.setPadding(p, Ui.dp(this, 14), p, Ui.dp(this, 14));
        card.setBackground(Ui.rippleBg((palette.accent & 0x00FFFFFF) | 0x26000000,
                palette.surface, 20f, this));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, palette, R.string.sec_map, 15.5f, palette.text, true);
        TextView sub = Ui.text(this, palette, R.string.open_map_sub, 13f, palette.muted, false);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(title);
        texts.addView(sub);
        card.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chev = Ui.text(this, palette, 0, 20f, palette.muted, false);
        chev.setText("\u203A");
        card.addView(chev);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMapLayer(null);
            }
        });
        return card;
    }

    /** 2-колоночная сетка интерактивных визуальных карточек (как на скринах Apple Weather 2 и 3). */
    private LinearLayout buildVisualMetricGrid(String units) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int gap = Ui.dp(this, 10);
        Models.WeatherNow n = forecast.now;
        Models.DayPoint today = forecast.daily.length > 0 ? forecast.daily[0] : null;
        Models.DayPoint tomorrow = forecast.daily.length > 1 ? forecast.daily[1] : null;

        // Строка 1: ОЩУЩАЕТСЯ | ВЕТЕР (компас)
        container.addView(twoColRow(buildFeelsCard(n, units), buildWindCompassCard(n, units), gap));

        // Полная ширина: КАЧЕСТВО ВОЗДУХА (AQHI), если доступно
        if (aqhi != null) {
            LinearLayout aqCard = buildAqhiCard();
            LinearLayout.LayoutParams aqlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            aqlp.topMargin = gap;
            container.addView(aqCard, aqlp);
        }

        // Строка 2: ВОСХОД / ЗАКАТ (синусоида) | ФАЗА ЛУНЫ И ОБЛАЧНОСТЬ
        if (today != null) {
            LinearLayout r2 = twoColRow(buildSunCard(today), buildMoonCard(n), gap);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp2.topMargin = gap;
            container.addView(r2, lp2);
        }

        // Строка 3: УФ-ИНДЕКС (шкала) | ОСАДКИ
        LinearLayout r3 = twoColRow(buildUvCard(today), buildPrecipCard(n, today, tomorrow, units), gap);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = gap;
        container.addView(r3, lp3);

        // Строка 4: ВИДИМОСТЬ | ВЛАЖНОСТЬ И ТОЧКА РОСЫ
        LinearLayout r4 = twoColRow(buildVisibilityCard(units), buildHumidityCard(n, units), gap);
        LinearLayout.LayoutParams lp4 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp4.topMargin = gap;
        container.addView(r4, lp4);

        // Строка 5: ДАВЛЕНИЕ (барометр) | ОБЛАЧНОСТЬ (или просто барометр на всю ширину)
        LinearLayout r5 = buildPressureCard(n, units);
        LinearLayout.LayoutParams lp5 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp5.topMargin = gap;
        container.addView(r5, lp5);

        return container;
    }

    private LinearLayout twoColRow(View left, View right, int gapPx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        llp.setMarginEnd(gapPx);
        row.addView(left, llp);
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return row;
    }

    /** Базовая кликабельная карточка-виджет 20dp с заголовком в верхнем регистре и рябью. */
    private LinearLayout interactiveMetricCard(int titleRes, final String targetMetric) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 14);
        card.setPadding(p, p, p, p);
        card.setBackground(Ui.rippleBg((palette.accent & 0x00FFFFFF) | 0x26000000,
                palette.surface, 20f, this));
        card.setClickable(true);
        card.setFocusable(true);
        card.setMinimumHeight(Ui.dp(this, 152));

        TextView hdr = Ui.text(this, palette, titleRes, 11.5f, palette.muted, true);
        hdr.setAllCaps(true);
        card.addView(hdr);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMetricChart(targetMetric, 0);
            }
        });
        return card;
    }

    private LinearLayout buildFeelsCard(Models.WeatherNow n, String units) {
        LinearLayout c = interactiveMetricCard(R.string.metric_feels, WeatherMetricChart.METRIC_FEELS);
        TextView big = Ui.text(this, palette, 0, 28f, palette.text, true);
        big.setText(Fmt.temp(n.feelsC, units));
        big.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(big);

        TextView act = Ui.text(this, palette, 0, 13.5f, palette.muted, false);
        act.setText(getString(R.string.actual_temp_fmt, Fmt.temp(n.tempC, units)));
        act.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        c.addView(act);

        double diff = n.feelsC - n.tempC;
        float frac = (float) ((diff + 15.0) / 30.0);
        int[] cols = new int[]{0xFF38BDF8, palette.accent, 0xFFF97316};
        c.addView(new MetricVisuals.SpectrumBarView(this, palette, cols, frac),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 16)));

        int descRes = diff <= -2.0 ? R.string.feels_colder
                : (diff >= 2.0 ? R.string.feels_warmer : R.string.feels_similar);
        TextView desc = Ui.text(this, palette, descRes, 12.5f, palette.muted, false);
        desc.setPadding(0, Ui.dp(this, 8), 0, 0);
        c.addView(desc);
        return c;
    }

    private LinearLayout buildWindCompassCard(Models.WeatherNow n, String units) {
        LinearLayout c = interactiveMetricCard(R.string.metric_wind, WeatherMetricChart.METRIC_WIND);
        MetricVisuals.WindCompassView compass = new MetricVisuals.WindCompassView(
                this, palette, n.windDirDeg,
                String.valueOf(Math.round(Fmt.windValue(n.windKmh, units))),
                Fmt.windUnit(units));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 106), Ui.dp(this, 106));
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        clp.topMargin = Ui.dp(this, 4);
        c.addView(compass, clp);

        TextView gust = Ui.text(this, palette, 0, 12.5f, palette.muted, false);
        gust.setText(getString(R.string.gusts_short_fmt, Fmt.wind(n.gustKmh, units)));
        gust.setGravity(Gravity.CENTER);
        gust.setPadding(0, Ui.dp(this, 4), 0, 0);
        c.addView(gust);
        return c;
    }

    private LinearLayout buildAqhiCard() {
        LinearLayout c = interactiveMetricCard(R.string.det_aqhi, WeatherMetricChart.METRIC_VISIBILITY);
        c.setMinimumHeight(Ui.dp(this, 118));
        TextView big = Ui.text(this, palette, 0, 26f, palette.text, true);
        big.setText(Fmt.num1(aqhi.value) + " · " + aqhiLevel(aqhi.value));
        big.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
        c.addView(big);

        float frac = (float) Math.min(1.0, Math.max(0.0, (aqhi.value - 1.0) / 10.0));
        c.addView(new MetricVisuals.SpectrumBarView(this, palette, MetricVisuals.SpectrumBarView.aqhiColors(), frac),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 16)));
        return c;
    }

    private LinearLayout buildSunCard(Models.DayPoint today) {
        LinearLayout c = interactiveMetricCard(R.string.det_sun, WeatherMetricChart.METRIC_TEMP);
        String sr = Parse.hm(today.sunriseIso);
        String ss = Parse.hm(today.sunsetIso);
        float riseF = hmToFrac(sr, 0.28f);
        float setF = hmToFrac(ss, 0.78f);
        long localMs = System.currentTimeMillis() + forecast.utcOffsetSec * 1000L;
        long secOfDay = ((localMs / 1000L) % 86400L + 86400L) % 86400L;
        float nowF = secOfDay / 86400f;
        boolean beforeRise = nowF < riseF;

        TextView big = Ui.text(this, palette, 0, 24f, palette.text, true);
        big.setText(beforeRise ? sr : ss);
        big.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
        c.addView(big);

        c.addView(new MetricVisuals.SunArcView(this, palette, nowF, riseF, setF),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 50)));

        TextView sub = Ui.text(this, palette, 0, 12.5f, palette.muted, false);
        sub.setText((beforeRise ? getString(R.string.sunset_label) + ": " + ss
                : getString(R.string.sunrise_label) + ": " + sr));
        sub.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(sub);
        return c;
    }

    private LinearLayout buildMoonCard(Models.WeatherNow n) {
        LinearLayout c = interactiveMetricCard(R.string.moon_title, WeatherMetricChart.METRIC_TEMP);
        long nowUtc = System.currentTimeMillis();
        double phase = MoonPhase.phase(nowUtc);
        int pIdx = MoonPhase.phaseIndex(nowUtc);
        int[] moonNames = {R.string.moon_0, R.string.moon_1, R.string.moon_2, R.string.moon_3,
                R.string.moon_4, R.string.moon_5, R.string.moon_6, R.string.moon_7};

        MetricVisuals.MoonPhaseView moon = new MetricVisuals.MoonPhaseView(this, palette, phase);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 62));
        mlp.gravity = Gravity.CENTER_HORIZONTAL;
        mlp.topMargin = Ui.dp(this, 8);
        c.addView(moon, mlp);

        TextView name = Ui.text(this, palette, moonNames[pIdx], 13.5f, palette.text, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(name);

        TextView cld = Ui.text(this, palette, 0, 12f, palette.muted, false);
        cld.setText(getString(R.string.cloud_sub_fmt, n.cloudCover));
        cld.setGravity(Gravity.CENTER);
        cld.setPadding(0, Ui.dp(this, 2), 0, 0);
        c.addView(cld);
        return c;
    }

    private LinearLayout buildUvCard(Models.DayPoint today) {
        LinearLayout c = interactiveMetricCard(R.string.metric_uv, WeatherMetricChart.METRIC_UV);
        double uv = today != null ? today.uvMax : 0;
        TextView big = Ui.text(this, palette, 0, 28f, palette.text, true);
        big.setText(Fmt.num0(uv));
        big.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(big);

        TextView lvl = Ui.text(this, palette, 0, 14f, palette.text, true);
        lvl.setText(uvLevel(uv));
        lvl.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        c.addView(lvl);

        float frac = (float) Math.min(1.0, Math.max(0.0, uv / 11.0));
        c.addView(new MetricVisuals.SpectrumBarView(this, palette, MetricVisuals.SpectrumBarView.uvColors(), frac),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 16)));
        return c;
    }

    private LinearLayout buildPrecipCard(Models.WeatherNow n, Models.DayPoint today, Models.DayPoint tomorrow, String units) {
        LinearLayout c = interactiveMetricCard(R.string.metric_precip, WeatherMetricChart.METRIC_PRECIP);
        double sum = today != null ? today.precipSum : n.precipMm;
        TextView big = Ui.text(this, palette, 0, 26f, palette.text, true);
        big.setText(Fmt.precip(sum, units));
        big.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(big);

        TextView sub = Ui.text(this, palette, R.string.precip_today_sub, 14f, palette.text, true);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        c.addView(sub);

        if (tomorrow != null) {
            TextView tmr = Ui.text(this, palette, 0, 12.5f, palette.muted, false);
            tmr.setText(getString(R.string.precip_tomorrow_fmt, Fmt.precip(tomorrow.precipSum, units)));
            tmr.setPadding(0, Ui.dp(this, 10), 0, 0);
            c.addView(tmr);
        }
        return c;
    }

    private LinearLayout buildVisibilityCard(String units) {
        LinearLayout c = interactiveMetricCard(R.string.metric_visibility, WeatherMetricChart.METRIC_VISIBILITY);
        double vis = Parse.currentVisibilityM(forecast, System.currentTimeMillis());
        TextView big = Ui.text(this, palette, 0, 26f, palette.text, true);
        big.setText(vis > 0 ? Fmt.visibility(vis, units) : "—");
        big.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(big);

        int descRes = vis >= 15000 ? R.string.vis_clear : (vis >= 5000 ? R.string.vis_good : R.string.vis_low);
        TextView desc = Ui.text(this, palette, descRes, 13f, palette.muted, false);
        desc.setPadding(0, Ui.dp(this, 14), 0, 0);
        c.addView(desc);
        return c;
    }

    private LinearLayout buildHumidityCard(Models.WeatherNow n, String units) {
        LinearLayout c = interactiveMetricCard(R.string.metric_humidity, WeatherMetricChart.METRIC_HUMIDITY);
        TextView big = Ui.text(this, palette, 0, 28f, palette.text, true);
        big.setText(n.humidity + "%");
        big.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(big);

        if (!Double.isNaN(n.dewPointC)) {
            TextView dp = Ui.text(this, palette, 0, 13f, palette.muted, false);
            dp.setText(getString(R.string.dew_point_fmt, Fmt.temp(n.dewPointC, units)));
            dp.setPadding(0, Ui.dp(this, 14), 0, 0);
            c.addView(dp);
        }
        return c;
    }

    private LinearLayout buildPressureCard(Models.WeatherNow n, String units) {
        LinearLayout c = interactiveMetricCard(R.string.metric_pressure, WeatherMetricChart.METRIC_PRESSURE);
        c.setMinimumHeight(Ui.dp(this, 136));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 4), 0, 0);

        String pFull = Fmt.pressure(n.pressureHpa, units);
        String[] parts = pFull.split(" ");
        String num = parts.length > 0 ? parts[0] : pFull;
        String unit = parts.length > 1 ? parts[1] : "";
        int trend = Parse.pressureTrend(forecast, System.currentTimeMillis());

        MetricVisuals.PressureGaugeView gauge = new MetricVisuals.PressureGaugeView(
                this, palette, n.pressureHpa, trend, num, unit,
                getString(R.string.pressure_low), getString(R.string.pressure_high));
        row.addView(gauge, new LinearLayout.LayoutParams(Ui.dp(this, 114), Ui.dp(this, 114)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(Ui.dp(this, 16), 0, 0, 0);
        TextView pBig = Ui.text(this, palette, 0, 22f, palette.text, true);
        pBig.setText(pFull);
        info.addView(pBig);
        TextView pSub = Ui.text(this, palette, 0, 13f, palette.muted, false);
        pSub.setText(n.pressureHpa + " hPa");
        pSub.setPadding(0, Ui.dp(this, 4), 0, 0);
        info.addView(pSub);
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        c.addView(row);
        return c;
    }

    private float hmToFrac(String hm, float fallback) {
        if (hm == null || hm.length() < 5 || hm.charAt(2) != ':') return fallback;
        try {
            int hh = Integer.parseInt(hm.substring(0, 2));
            int mm = Integer.parseInt(hm.substring(3, 5));
            return (hh * 60 + mm) / 1440f;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String uvLevel(double uv) {
        if (uv < 3) return getString(R.string.uv_low);
        if (uv < 6) return getString(R.string.uv_moderate);
        if (uv < 8) return getString(R.string.uv_high);
        if (uv < 11) return getString(R.string.uv_veryhigh);
        return getString(R.string.uv_extreme);
    }

    private String aqhiLevel(double v) {
        if (v <= 3) return getString(R.string.aqhi_low);
        if (v <= 6) return getString(R.string.aqhi_moderate);
        if (v <= 10) return getString(R.string.aqhi_high);
        return getString(R.string.aqhi_veryhigh);
    }

    private String bannerTitle(Models.AlertItem it) {
        int k = com.minis.weather.theme.AlertLabels.key(it.type);
        String type = k == 3 ? getString(R.string.alert_type_warning)
                : k == 2 ? getString(R.string.alert_type_watch)
                : k == 1 ? getString(R.string.alert_type_statement) : "";
        return type.length() == 0 ? it.nameEn : type + ": " + it.nameEn;
    }

    public static int severityColor(String type) {
        return AlertColors.forType(type);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }
}
