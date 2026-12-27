package com.minis.weather;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.data.Parse;
import com.minis.weather.data.Store;
import com.minis.weather.data.Wmo;
import com.minis.weather.radar.MapLayers;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Contrast;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.ui.DayLabels;
import com.minis.weather.ui.MinisBottomSheet;
import com.minis.weather.ui.Ui;
import com.minis.weather.ui.WeatherMetricChart;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Интерактивный многодневный экран графиков и подробностей дня (в стиле Apple Weather):
 *  - лента выбора любого из 10 дней прогноза сверху с круглой подсветкой активного дня;
 *  - крупное значение + переключатель метрики (капсула → MinisBottomSheet);
 *  - сенсорный график WeatherMetricChart со скраббингом по часам;
 *  - сводка за день с иконкой состояния (Wmo.condDrawable) и быстрый переход на карту.
 */
public class DayActivity extends Activity {

    public static final String EXTRA_DATE = "date";
    public static final String EXTRA_INDEX = "index";
    public static final String EXTRA_METRIC = "metric";

    private static final String[] ALL_METRICS = new String[]{
            WeatherMetricChart.METRIC_TEMP,
            WeatherMetricChart.METRIC_FEELS,
            WeatherMetricChart.METRIC_WIND,
            WeatherMetricChart.METRIC_PRECIP,
            WeatherMetricChart.METRIC_UV,
            WeatherMetricChart.METRIC_HUMIDITY,
            WeatherMetricChart.METRIC_PRESSURE,
            WeatherMetricChart.METRIC_VISIBILITY
    };

    private Store store;
    private Palette palette;
    private LinearLayout content;
    private Models.Forecast forecast;
    private int selectedIdx = 0;
    private String selectedMetric = WeatherMetricChart.METRIC_TEMP;

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(AppFont.wrapContext(newBase));
    }

    private TextView readoutMain;
    private TextView readoutSub;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        palette = ThemeManager.resolve(this, store);
        Ui.applyWindowTheme(this, palette);
        setContentView(R.layout.activity_day);
        Ui.applyWindow(this, palette);
        Ui.applyInsets(findViewById(R.id.dayHeader), Ui.EDGE_TOP);
        Ui.applyInsets(findViewById(R.id.dayScroll), Ui.EDGE_BOTTOM);
        Ui.tint(findViewById(android.R.id.content), palette);

        content = findViewById(R.id.dayContent);
        TextView headerTitle = findViewById(R.id.dayTitle);
        if (headerTitle != null) {
            headerTitle.setTextSize(22f);
            headerTitle.setTypeface(AppFont.typeface(this), Typeface.BOLD);
        }
        View closeBtn = findViewById(R.id.dayClose);
        Ui.styleBackButton(closeBtn, palette);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        final Models.City city = store.activeCity();
        final String date = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_DATE);
        final int index = getIntent() == null ? 0 : getIntent().getIntExtra(EXTRA_INDEX, 0);
        String m = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_METRIC);
        if (m != null && m.length() > 0) selectedMetric = m;

        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                final Models.Forecast f = city == null ? null : Fetchers.forecast(store, city, false);
                App.runUi(DayActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        initForecast(f, date, index);
                    }
                });
            }
        });
    }

    private void initForecast(Models.Forecast f, String date, int index) {
        this.forecast = f;
        if (f == null || f.daily == null || f.daily.length == 0) {
            finish();
            return;
        }
        selectedIdx = -1;
        if (date != null && date.length() >= 10) {
            for (int i = 0; i < f.daily.length; i++) {
                if (date.equals(f.daily[i].dateIso)) {
                    selectedIdx = i;
                    break;
                }
            }
        }
        if (selectedIdx < 0) {
            selectedIdx = (index >= 0 && index < f.daily.length) ? index : 0;
        }
        render();
    }

    private void render() {
        if (content == null || forecast == null || forecast.daily == null || forecast.daily.length == 0) return;
        if (selectedIdx < 0 || selectedIdx >= forecast.daily.length) selectedIdx = 0;
        content.removeAllViews();

        final Models.DayPoint day = forecast.daily[selectedIdx];
        final String units = store.units();
        final Models.HourPoint[] slice = DayLabels.hoursOfDay(forecast.hourly, day.dateIso);

        // Заголовок экрана = название активной метрики
        TextView title = findViewById(R.id.dayTitle);
        if (title != null) title.setText(metricTitle(selectedMetric));

        // 1) Лента выбора дня из 10 дней прогноза (как на скрине Apple Weather!)
        content.addView(buildDayStrip());

        // Полная дата выбранного дня
        TextView fullDate = Ui.text(this, palette, 0, 14f, palette.muted, false);
        fullDate.setText(formatFullDate(day.dateIso));
        fullDate.setGravity(Gravity.CENTER);
        fullDate.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        content.addView(fullDate);

        // Индекс текущего часа (если выбран сегодняшний день)
        final int nowHourIdx = (selectedIdx == 0) ? currentHourIndex(slice) : -1;

        // 2) Строка крупного значения + капсула переключения метрики справа
        LinearLayout readoutRow = new LinearLayout(this);
        readoutRow.setOrientation(LinearLayout.HORIZONTAL);
        readoutRow.setGravity(Gravity.CENTER_VERTICAL);
        readoutRow.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), Ui.dp(this, 10));

        LinearLayout readoutCol = new LinearLayout(this);
        readoutCol.setOrientation(LinearLayout.VERTICAL);
        readoutMain = Ui.text(this, palette, 0, 28f, palette.text, true);
        readoutSub = Ui.text(this, palette, 0, 13.5f, palette.muted, false);
        readoutSub.setPadding(0, Ui.dp(this, 2), 0, 0);
        readoutCol.addView(readoutMain);
        readoutCol.addView(readoutSub);
        readoutRow.addView(readoutCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Капсула-переключатель метрики (999dp pill)
        TextView metricPill = Ui.text(this, palette, 0, 13.5f, palette.text, true);
        metricPill.setText(metricTitle(selectedMetric) + " \u25BE");
        metricPill.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        metricPill.setMinHeight(Ui.dp(this, 40));
        metricPill.setGravity(Gravity.CENTER);
        int pillRipple = (palette.accent & 0x00FFFFFF) | 0x30000000;
        metricPill.setBackground(Ui.rippleBg(pillRipple, palette.surfaceVariant, 999f, this));
        metricPill.setClickable(true);
        metricPill.setFocusable(true);
        metricPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMetricPicker();
            }
        });
        readoutRow.addView(metricPill);
        content.addView(readoutRow);

        updateDefaultReadout(day, slice, nowHourIdx, units);

        // 3) Интерактивный многодневный график (240dp) в карточке 20dp
        LinearLayout chartCard = Ui.card(this, palette);
        chartCard.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 10));
        if (slice.length >= 2) {
            WeatherMetricChart chart = new WeatherMetricChart(this, palette);
            chart.setData(slice, selectedMetric, units, nowHourIdx);
            chart.setOnScrubListener(new WeatherMetricChart.OnScrubListener() {
                @Override
                public void onScrub(int hourIndex, Models.HourPoint point) {
                    if (hourIndex < 0 || point == null) {
                        updateDefaultReadout(day, slice, nowHourIdx, units);
                    } else {
                        updateScrubReadout(point, units);
                    }
                }
            });
            chartCard.addView(chart, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 240)));
        } else {
            TextView none = Ui.text(this, palette, R.string.day_hourly_missing, 14f, palette.muted, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, Ui.dp(this, 32), 0, Ui.dp(this, 32));
            chartCard.addView(none);
        }
        content.addView(chartCard);

        // 4) Сводка за день (Daily Summary) с иконкой состояния
        TextView sumHdr = Ui.text(this, palette, R.string.daily_summary_title, 16f, palette.text, true);
        sumHdr.setPadding(Ui.dp(this, 4), Ui.dp(this, 18), Ui.dp(this, 4), Ui.dp(this, 8));
        content.addView(sumHdr);

        LinearLayout sumCard = Ui.card(this, palette);
        LinearLayout sumRow = new LinearLayout(this);
        sumRow.setOrientation(LinearLayout.HORIZONTAL);
        sumRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        icon.setImageResource(Wmo.condDrawable(day.weatherCode));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setContentDescription(getString(Wmo.textRes(day.weatherCode)));
        int isz = Ui.dp(this, 44);
        sumRow.addView(icon, Ui.lpMargins(isz, isz, 0, 0, Ui.dp(this, 12), 0));

        LinearLayout sumTexts = new LinearLayout(this);
        sumTexts.setOrientation(LinearLayout.VERTICAL);
        TextView condTv = Ui.text(this, palette, Wmo.textRes(day.weatherCode), 15f, palette.text, true);
        sumTexts.addView(condTv);
        TextView sumBody = Ui.text(this, palette, 0, 14f, palette.muted, false);
        sumBody.setText(buildDailySummary(day, slice, units));
        sumBody.setPadding(0, Ui.dp(this, 4), 0, 0);
        sumBody.setLineSpacing(Ui.dp(this, 2), 1f);
        sumTexts.addView(sumBody);
        sumRow.addView(sumTexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sumCard.addView(sumRow);
        content.addView(sumCard);

        // 5) Ключевые показатели выбранного дня (2-колоночная сетка)
        java.util.ArrayList<String[]> metrics = new java.util.ArrayList<String[]>();
        metrics.add(new String[]{getString(R.string.det_precip), String.format(Locale.US, getString(R.string.precip_fmt),
                Fmt.precip(day.precipSum, units), day.probPrecip)});
        metrics.add(new String[]{getString(R.string.det_wind), String.format(Locale.US, getString(R.string.day_wind_max),
                Fmt.wind(day.windMaxKmh, units))});
        metrics.add(new String[]{getString(R.string.det_uv), String.format(Locale.US, getString(R.string.uv_fmt),
                Fmt.num1(day.uvMax), uvLevel(day.uvMax))});
        metrics.add(new String[]{getString(R.string.det_sun), String.format(Locale.US, getString(R.string.sun_fmt),
                Parse.hm(day.sunriseIso), Parse.hm(day.sunsetIso))});
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(this, 12);
        content.addView(buildMetricGrid(metrics), flp);

        // 6) Карточка «Открыть на карте» (сразу на нужном слое)
        LinearLayout mapCard = new LinearLayout(this);
        mapCard.setOrientation(LinearLayout.HORIZONTAL);
        mapCard.setGravity(Gravity.CENTER_VERTICAL);
        int mp = Ui.dp(this, 16);
        mapCard.setPadding(mp, mp, mp, mp);
        mapCard.setBackground(Ui.rippleBg((palette.accent & 0x00FFFFFF) | 0x26000000,
                palette.surface, 20f, this));
        mapCard.setClickable(true);
        mapCard.setFocusable(true);
        LinearLayout mapTexts = new LinearLayout(this);
        mapTexts.setOrientation(LinearLayout.VERTICAL);
        mapTexts.addView(Ui.text(this, palette, R.string.open_map_card, 16f, palette.text, true));
        TextView mapSub = Ui.text(this, palette, R.string.open_map_sub, 13f, palette.muted, false);
        mapSub.setPadding(0, Ui.dp(this, 2), 0, 0);
        mapTexts.addView(mapSub);
        mapCard.addView(mapTexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chev = Ui.text(this, palette, 0, 20f, palette.muted, false);
        chev.setText("\u203A");
        mapCard.addView(chev);
        mapCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(DayActivity.this, MapActivity.class);
                i.putExtra(MapActivity.EXTRA_LAYER, mapLayerForMetric(selectedMetric));
                startActivity(i);
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(this, 12);
        content.addView(mapCard, mlp);

        AppFont.applyAll(content);
    }

    /** Горизонтальная лента выбора дня из 10 дней прогноза. */
    private View buildDayStrip() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4));

        SimpleDateFormat inFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat dowFmt = new SimpleDateFormat("EE", Locale.getDefault());
        int activeInk = Contrast.pickInk(palette.accent);
        int ripple = (palette.accent & 0x00FFFFFF) | 0x26000000;

        float fs = Math.max(1f, Ui.fontScale(this));
        int itemMinW = Math.round(Ui.dp(this, 48) * fs);
        int circ = Math.round(Ui.dp(this, 36) * Math.min(fs, 1.35f));
        for (int i = 0; i < forecast.daily.length; i++) {
            final int idx = i;
            Models.DayPoint d = forecast.daily[i];
            boolean sel = (i == selectedIdx);

            String dow = "";
            String dayNum = d.dateIso.length() >= 10 ? d.dateIso.substring(8, 10) : String.valueOf(i + 1);
            if (dayNum.startsWith("0")) dayNum = dayNum.substring(1);
            try {
                Date parsed = inFmt.parse(d.dateIso);
                if (parsed != null) dow = dowFmt.format(parsed).toUpperCase(Locale.getDefault());
            } catch (Exception ignored) {
            }

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
            item.setBackground(Ui.rippleBg(ripple, 0x00000000, 14f, this));
            item.setClickable(true);
            item.setFocusable(true);
            item.setMinimumWidth(itemMinW);

            TextView tvDow = Ui.text(this, palette, 0, 11.5f, palette.muted, true);
            tvDow.setText(dow);
            tvDow.setSingleLine(true);
            tvDow.setGravity(Gravity.CENTER);
            item.addView(tvDow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView tvNum = Ui.text(this, palette, 0, 15.5f, sel ? activeInk : palette.text, sel);
            tvNum.setText(dayNum);
            tvNum.setSingleLine(true);
            tvNum.setGravity(Gravity.CENTER);
            if (sel) tvNum.setBackground(Ui.circleBadge(palette.accent));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(circ, circ);
            nlp.topMargin = Ui.dp(this, 4);
            item.addView(tvNum, nlp);

            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selectedIdx != idx) {
                        selectedIdx = idx;
                        render();
                    }
                }
            });
            row.addView(item, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        hsv.addView(row);
        return hsv;
    }

    private void showMetricPicker() {
        String[] labels = new String[ALL_METRICS.length];
        int sel = 0;
        for (int i = 0; i < ALL_METRICS.length; i++) {
            labels[i] = metricTitle(ALL_METRICS[i]);
            if (ALL_METRICS[i].equals(selectedMetric)) sel = i;
        }
        MinisBottomSheet.choice(this, palette, getString(R.string.pick_metric_title), null, labels, sel,
                new MinisBottomSheet.OnChoice() {
                    @Override
                    public void onSelect(int index) {
                        selectedMetric = ALL_METRICS[index];
                        render();
                    }
                });
    }

    private void updateDefaultReadout(Models.DayPoint day, Models.HourPoint[] slice, int nowHourIdx, String units) {
        if (readoutMain == null || readoutSub == null) return;
        Models.WeatherNow n = (selectedIdx == 0 && forecast != null) ? forecast.now : null;
        if (WeatherMetricChart.METRIC_TEMP.equals(selectedMetric)) {
            if (n != null) {
                readoutMain.setText(Fmt.temp(n.tempC, units));
                readoutSub.setText(String.format(Locale.US, getString(R.string.hi_lo),
                        Fmt.temp(day.tMax, units), Fmt.temp(day.tMin, units)));
            } else {
                readoutMain.setText(Fmt.temp(day.tMax, units) + " / " + Fmt.temp(day.tMin, units));
                readoutSub.setText(getString(Wmo.textRes(day.weatherCode)));
            }
        } else if (WeatherMetricChart.METRIC_FEELS.equals(selectedMetric)) {
            if (n != null) {
                readoutMain.setText(Fmt.temp(n.feelsC, units));
                readoutSub.setText(getString(R.string.actual_temp_fmt, Fmt.temp(n.tempC, units)));
            } else {
                double[] mm = minMaxFeels(slice, day);
                readoutMain.setText(Fmt.temp(mm[1], units) + " / " + Fmt.temp(mm[0], units));
                readoutSub.setText(String.format(Locale.US, getString(R.string.hi_lo),
                        Fmt.temp(day.tMax, units), Fmt.temp(day.tMin, units)));
            }
        } else if (WeatherMetricChart.METRIC_WIND.equals(selectedMetric)) {
            if (n != null) {
                readoutMain.setText(Fmt.wind(n.windKmh, units) + " " + Fmt.compass(n.windDirDeg));
                readoutSub.setText(getString(R.string.gusts_short_fmt, Fmt.wind(n.gustKmh, units)));
            } else {
                double maxG = maxGust(slice, day.windMaxKmh);
                readoutMain.setText(getString(R.string.day_wind_max, Fmt.wind(day.windMaxKmh, units)));
                readoutSub.setText(getString(R.string.gusts_short_fmt, Fmt.wind(maxG, units)));
            }
        } else if (WeatherMetricChart.METRIC_PRECIP.equals(selectedMetric)) {
            readoutMain.setText(Fmt.precip(day.precipSum, units));
            readoutSub.setText(String.format(Locale.US, getString(R.string.precip_fmt),
                    Fmt.precip(day.precipSum, units), day.probPrecip));
        } else if (WeatherMetricChart.METRIC_UV.equals(selectedMetric)) {
            double uv = (nowHourIdx >= 0 && nowHourIdx < slice.length) ? slice[nowHourIdx].uvIndex : day.uvMax;
            readoutMain.setText(Fmt.num1(uv) + " · " + uvLevel(uv));
            readoutSub.setText("Max " + Fmt.num1(day.uvMax) + " (" + uvLevel(day.uvMax) + ")");
        } else if (WeatherMetricChart.METRIC_HUMIDITY.equals(selectedMetric)) {
            if (n != null) {
                readoutMain.setText(n.humidity + "%");
                readoutSub.setText(Double.isNaN(n.dewPointC) ? "" : getString(R.string.dew_point_fmt, Fmt.temp(n.dewPointC, units)));
            } else {
                int[] hm = minMaxHumidity(slice);
                readoutMain.setText(hm[0] >= 0 ? (hm[0] + "–" + hm[1] + "%") : "—");
                readoutSub.setText(getString(R.string.det_humidity));
            }
        } else if (WeatherMetricChart.METRIC_PRESSURE.equals(selectedMetric)) {
            if (n != null && n.pressureHpa > 0) {
                readoutMain.setText(Fmt.pressure(n.pressureHpa, units));
                readoutSub.setText(getString(R.string.det_pressure));
            } else {
                double[] pm = minMaxPressure(slice);
                readoutMain.setText(!Double.isNaN(pm[0]) ? Fmt.pressure(pm[0], units) : "—");
                readoutSub.setText(!Double.isNaN(pm[1]) ? (Fmt.pressure(pm[0], units) + " – " + Fmt.pressure(pm[1], units)) : "");
            }
        } else if (WeatherMetricChart.METRIC_VISIBILITY.equals(selectedMetric)) {
            double vis = (nowHourIdx >= 0 && nowHourIdx < slice.length)
                    ? slice[nowHourIdx].visibilityM : avgVisibility(slice);
            readoutMain.setText(Double.isNaN(vis) ? "—" : Fmt.visibility(vis, units));
            readoutSub.setText(visibilityDesc(vis));
        }
    }

    private void updateScrubReadout(Models.HourPoint p, String units) {
        if (readoutMain == null || readoutSub == null) return;
        String hm = Parse.hm(p.timeIso);
        if (WeatherMetricChart.METRIC_TEMP.equals(selectedMetric)) {
            readoutMain.setText(Fmt.temp(p.tempC, units));
            readoutSub.setText(hm + " · " + getString(R.string.feels_like, Fmt.temp(Double.isNaN(p.feelsC) ? p.tempC : p.feelsC, units)));
        } else if (WeatherMetricChart.METRIC_FEELS.equals(selectedMetric)) {
            readoutMain.setText(Fmt.temp(Double.isNaN(p.feelsC) ? p.tempC : p.feelsC, units));
            readoutSub.setText(hm + " · " + getString(R.string.actual_temp_fmt, Fmt.temp(p.tempC, units)));
        } else if (WeatherMetricChart.METRIC_WIND.equals(selectedMetric)) {
            readoutMain.setText(Fmt.wind(p.windKmh, units) + " " + Fmt.compass(p.windDirDeg));
            readoutSub.setText(hm + " · " + getString(R.string.gusts_short_fmt, Fmt.wind(Math.max(p.gustKmh, p.windKmh), units)));
        } else if (WeatherMetricChart.METRIC_PRECIP.equals(selectedMetric)) {
            readoutMain.setText(Fmt.precip(p.precipMm, units));
            readoutSub.setText(hm + " · " + p.probPrecip + "%");
        } else if (WeatherMetricChart.METRIC_UV.equals(selectedMetric)) {
            readoutMain.setText(Fmt.num1(p.uvIndex) + " · " + uvLevel(p.uvIndex));
            readoutSub.setText(hm);
        } else if (WeatherMetricChart.METRIC_HUMIDITY.equals(selectedMetric)) {
            readoutMain.setText(p.humidity >= 0 ? (p.humidity + "%") : "—");
            readoutSub.setText(hm + (Double.isNaN(p.dewPointC) ? "" : (" · " + getString(R.string.dew_point_fmt, Fmt.temp(p.dewPointC, units)))));
        } else if (WeatherMetricChart.METRIC_PRESSURE.equals(selectedMetric)) {
            readoutMain.setText(Double.isNaN(p.pressureHpa) ? "—" : Fmt.pressure(p.pressureHpa, units));
            readoutSub.setText(hm);
        } else if (WeatherMetricChart.METRIC_VISIBILITY.equals(selectedMetric)) {
            readoutMain.setText(Double.isNaN(p.visibilityM) ? "—" : Fmt.visibility(p.visibilityM, units));
            readoutSub.setText(hm + " · " + visibilityDesc(p.visibilityM));
        }
    }

    private String buildDailySummary(Models.DayPoint day, Models.HourPoint[] slice, String units) {
        if (WeatherMetricChart.METRIC_WIND.equals(selectedMetric)) {
            double minW = Double.MAX_VALUE, maxW = 0, maxG = 0;
            for (Models.HourPoint h : slice) {
                minW = Math.min(minW, h.windKmh);
                maxW = Math.max(maxW, h.windKmh);
                maxG = Math.max(maxG, Math.max(h.gustKmh, h.windKmh));
            }
            if (minW == Double.MAX_VALUE) {
                minW = 0;
                maxW = day.windMaxKmh;
                maxG = day.windMaxKmh;
            }
            return getString(R.string.summary_wind_fmt,
                    Fmt.wind(minW, units), Fmt.wind(maxW, units), Fmt.wind(maxG, units));
        }
        if (WeatherMetricChart.METRIC_PRECIP.equals(selectedMetric)) {
            return getString(R.string.summary_precip_fmt, Fmt.precip(day.precipSum, units), day.probPrecip);
        }
        if (WeatherMetricChart.METRIC_UV.equals(selectedMetric)) {
            return getString(R.string.summary_uv_fmt, Fmt.num1(day.uvMax), uvLevel(day.uvMax));
        }
        if (WeatherMetricChart.METRIC_HUMIDITY.equals(selectedMetric)) {
            int[] hm = minMaxHumidity(slice);
            double sumDp = 0;
            int cntDp = 0;
            for (Models.HourPoint h : slice) {
                if (!Double.isNaN(h.dewPointC)) {
                    sumDp += h.dewPointC;
                    cntDp++;
                }
            }
            String dpStr = cntDp > 0 ? Fmt.temp(sumDp / cntDp, units) : "—";
            return hm[0] >= 0 ? getString(R.string.summary_humidity_fmt, hm[0], hm[1], dpStr)
                    : getString(R.string.summary_temp_fmt, Fmt.temp(day.tMin, units), Fmt.temp(day.tMax, units), Fmt.precip(day.precipSum, units));
        }
        if (WeatherMetricChart.METRIC_PRESSURE.equals(selectedMetric)) {
            double[] pm = minMaxPressure(slice);
            if (!Double.isNaN(pm[0]) && !Double.isNaN(pm[1])) {
                return getString(R.string.summary_pressure_fmt, Fmt.pressure(pm[0], units), Fmt.pressure(pm[1], units));
            }
        }
        if (WeatherMetricChart.METRIC_VISIBILITY.equals(selectedMetric)) {
            double minV = Double.MAX_VALUE, maxV = 0;
            for (Models.HourPoint h : slice) {
                if (!Double.isNaN(h.visibilityM)) {
                    minV = Math.min(minV, h.visibilityM);
                    maxV = Math.max(maxV, h.visibilityM);
                }
            }
            if (minV < Double.MAX_VALUE) {
                return getString(R.string.summary_vis_fmt, Fmt.visibility(minV, units), Fmt.visibility(maxV, units));
            }
        }
        return getString(R.string.summary_temp_fmt,
                Fmt.temp(day.tMin, units), Fmt.temp(day.tMax, units), Fmt.precip(day.precipSum, units));
    }

    private int currentHourIndex(Models.HourPoint[] slice) {
        if (slice == null || slice.length == 0 || forecast == null) return -1;
        long localNow = System.currentTimeMillis() + forecast.utcOffsetSec * 1000L;
        int bestIdx = -1;
        long bestDiff = Long.MAX_VALUE;
        for (int i = 0; i < slice.length; i++) {
            long t = Parse.parseIso(slice[i].timeIso);
            if (t <= 0) continue;
            long d = Math.abs(t - localNow);
            if (d < bestDiff) {
                bestDiff = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private String formatFullDate(String dateIso) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso);
            if (d != null) {
                String s = new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(d);
                return s.length() > 0 ? Character.toUpperCase(s.charAt(0)) + s.substring(1) : s;
            }
        } catch (Exception ignored) {
        }
        return dateIso;
    }

    private String metricTitle(String m) {
        if (WeatherMetricChart.METRIC_FEELS.equals(m)) return getString(R.string.metric_feels);
        if (WeatherMetricChart.METRIC_WIND.equals(m)) return getString(R.string.metric_wind);
        if (WeatherMetricChart.METRIC_PRECIP.equals(m)) return getString(R.string.metric_precip);
        if (WeatherMetricChart.METRIC_UV.equals(m)) return getString(R.string.metric_uv);
        if (WeatherMetricChart.METRIC_HUMIDITY.equals(m)) return getString(R.string.metric_humidity);
        if (WeatherMetricChart.METRIC_PRESSURE.equals(m)) return getString(R.string.metric_pressure);
        if (WeatherMetricChart.METRIC_VISIBILITY.equals(m)) return getString(R.string.metric_visibility);
        return getString(R.string.metric_temp);
    }

    private String mapLayerForMetric(String m) {
        if (WeatherMetricChart.METRIC_WIND.equals(m)) return MapLayers.ID_WIND;
        if (WeatherMetricChart.METRIC_PRECIP.equals(m)) return MapLayers.ID_PRECIP;
        return MapLayers.ID_RADAR;
    }

    private double[] minMaxFeels(Models.HourPoint[] slice, Models.DayPoint day) {
        double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
        for (Models.HourPoint h : slice) {
            double v = Double.isNaN(h.feelsC) ? h.tempC : h.feelsC;
            if (!Double.isNaN(v)) {
                mn = Math.min(mn, v);
                mx = Math.max(mx, v);
            }
        }
        return mn == Double.MAX_VALUE ? new double[]{day.tMin, day.tMax} : new double[]{mn, mx};
    }

    private double maxGust(Models.HourPoint[] slice, double fallback) {
        double mx = fallback;
        for (Models.HourPoint h : slice) mx = Math.max(mx, Math.max(h.gustKmh, h.windKmh));
        return mx;
    }

    private int[] minMaxHumidity(Models.HourPoint[] slice) {
        int mn = 101, mx = -1;
        for (Models.HourPoint h : slice) {
            if (h.humidity >= 0) {
                mn = Math.min(mn, h.humidity);
                mx = Math.max(mx, h.humidity);
            }
        }
        return mx < 0 ? new int[]{-1, -1} : new int[]{mn, mx};
    }

    private double[] minMaxPressure(Models.HourPoint[] slice) {
        double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
        for (Models.HourPoint h : slice) {
            if (!Double.isNaN(h.pressureHpa)) {
                mn = Math.min(mn, h.pressureHpa);
                mx = Math.max(mx, h.pressureHpa);
            }
        }
        return mn == Double.MAX_VALUE ? new double[]{Double.NaN, Double.NaN} : new double[]{mn, mx};
    }

    private double avgVisibility(Models.HourPoint[] slice) {
        double sum = 0;
        int n = 0;
        for (Models.HourPoint h : slice) {
            if (!Double.isNaN(h.visibilityM)) {
                sum += h.visibilityM;
                n++;
            }
        }
        return n > 0 ? sum / n : Double.NaN;
    }

    private String visibilityDesc(double meters) {
        if (Double.isNaN(meters)) return "";
        if (meters >= 15000) return getString(R.string.vis_clear);
        if (meters >= 5000) return getString(R.string.vis_good);
        return getString(R.string.vis_low);
    }

    private LinearLayout buildMetricGrid(java.util.List<String[]> items) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        int gap = Ui.dp(this, 10);
        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout left = metricTile(items.get(i)[0], items.get(i)[1]);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (i + 1 < items.size()) llp.setMarginEnd(gap);
            row.addView(left, llp);
            if (i + 1 < items.size()) {
                LinearLayout right = metricTile(items.get(i + 1)[0], items.get(i + 1)[1]);
                row.addView(right, new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) rlp.topMargin = gap;
            grid.addView(row, rlp);
        }
        return grid;
    }

    private LinearLayout metricTile(String label, String value) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(Ui.round(palette.surface, 20f, this));
        int p = Ui.dp(this, 14);
        tile.setPadding(p, p, p, p);
        TextView l = Ui.text(this, palette, 0, 12.5f, palette.muted, false);
        l.setText(label);
        tile.addView(l);
        TextView v = Ui.text(this, palette, 0, 16f, palette.text, true);
        v.setText(value);
        v.setPadding(0, Ui.dp(this, 6), 0, 0);
        tile.addView(v);
        return tile;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && store != null) Ui.applyFullscreen(this, store.fullscreen());
    }

    private String uvLevel(double uv) {
        if (uv < 3) return getString(R.string.uv_low);
        if (uv < 6) return getString(R.string.uv_moderate);
        if (uv < 8) return getString(R.string.uv_high);
        if (uv < 11) return getString(R.string.uv_veryhigh);
        return getString(R.string.uv_extreme);
    }
}
