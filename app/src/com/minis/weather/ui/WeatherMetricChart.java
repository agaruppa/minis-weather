package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;

/**
 * Интерактивный многодневный график погоды на чистом Android Canvas (GPL-3.0)
 * по аналогии с Apple Weather:
 *  - поддерживает 8 метрик (Температура, Ощущается, Ветер + Порывы, Осадки, УФ, Влажность, Давление, Видимость);
 *  - для ветра рисует полосу стрелок направления сверху и 2 кривые (скорость + порывы);
 *  - прошедшие часы сегодня — пунктиром, линия «сейчас» + яркая точка, будущее — сплошной градиентной заливкой;
 *  - интерактивный скраббинг пальцем по любому часу дня с живым коллбэком в заголовок.
 */
public class WeatherMetricChart extends View {

    public static final String METRIC_TEMP = "temp";
    public static final String METRIC_FEELS = "feels";
    public static final String METRIC_WIND = "wind";
    public static final String METRIC_PRECIP = "precip";
    public static final String METRIC_UV = "uv";
    public static final String METRIC_HUMIDITY = "humidity";
    public static final String METRIC_PRESSURE = "pressure";
    public static final String METRIC_VISIBILITY = "visibility";

    public interface OnScrubListener {
        /** hourIndex == -1 означает, что палец отпущен (показать сводное/текущее значение). */
        void onScrub(int hourIndex, Models.HourPoint point);
    }

    private final Palette palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Models.HourPoint[] hours = new Models.HourPoint[0];
    private String metric = METRIC_TEMP;
    private String units = Fmt.METRIC;
    /** Индекс текущего часа (0..23) если показан сегодняшний день, иначе -1. */
    private int nowIndex = -1;
    private int scrubIndex = -1;
    private OnScrubListener scrubListener;

    private float plotLeft, plotRight, plotTop, plotBottom;

    public WeatherMetricChart(Context c, Palette p) {
        super(c);
        this.palette = p;
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setStrokeCap(Paint.Cap.ROUND);
        dashPaint.setPathEffect(new DashPathEffect(new float[]{Ui.dp(c, 5), Ui.dp(c, 4)}, 0));
    }

    public void setOnScrubListener(OnScrubListener l) {
        this.scrubListener = l;
    }

    public void setData(Models.HourPoint[] dayHours, String metric, String units, int nowIndex) {
        this.hours = dayHours == null ? new Models.HourPoint[0] : dayHours;
        this.metric = metric == null ? METRIC_TEMP : metric;
        this.units = Fmt.norm(units);
        this.nowIndex = nowIndex;
        this.scrubIndex = -1;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 320), wSpec),
                resolveSize(Ui.dp(getContext(), 240), hSpec));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (hours.length == 0 || plotRight <= plotLeft) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            float frac = (e.getX() - plotLeft) / (plotRight - plotLeft);
            if (frac < 0f) frac = 0f;
            if (frac > 1f) frac = 1f;
            int idx = Math.round(frac * (hours.length - 1));
            if (idx != scrubIndex) {
                scrubIndex = idx;
                invalidate();
                if (scrubListener != null) scrubListener.onScrub(idx, hours[idx]);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            scrubIndex = -1;
            invalidate();
            if (scrubListener != null) scrubListener.onScrub(-1, null);
            return true;
        }
        return super.onTouchEvent(e);
    }

    private double primaryVal(Models.HourPoint h) {
        if (METRIC_TEMP.equals(metric)) return Fmt.tempValue(h.tempC, units);
        if (METRIC_FEELS.equals(metric)) return Fmt.tempValue(Double.isNaN(h.feelsC) ? h.tempC : h.feelsC, units);
        if (METRIC_WIND.equals(metric)) return Fmt.windValue(h.windKmh, units);
        if (METRIC_PRECIP.equals(metric)) return Fmt.precipValue(h.precipMm, units);
        if (METRIC_UV.equals(metric)) return h.uvIndex;
        if (METRIC_HUMIDITY.equals(metric)) return h.humidity >= 0 ? h.humidity : Double.NaN;
        if (METRIC_PRESSURE.equals(metric)) {
            if (Double.isNaN(h.pressureHpa)) return Double.NaN;
            return Fmt.imperial(units) ? h.pressureHpa * 0.0295299831 : h.pressureHpa / 10.0;
        }
        if (METRIC_VISIBILITY.equals(metric)) {
            if (Double.isNaN(h.visibilityM)) return Double.NaN;
            return Fmt.imperial(units) ? h.visibilityM / 1609.344 : h.visibilityM / 1000.0;
        }
        return Fmt.tempValue(h.tempC, units);
    }

    private double secondaryVal(Models.HourPoint h) {
        if (METRIC_WIND.equals(metric)) return Fmt.windValue(Math.max(h.gustKmh, h.windKmh), units);
        if (METRIC_TEMP.equals(metric) && !Double.isNaN(h.feelsC)) return Fmt.tempValue(h.feelsC, units);
        if (METRIC_FEELS.equals(metric)) return Fmt.tempValue(h.tempC, units);
        return Double.NaN;
    }

    private int primaryColor() {
        if (METRIC_WIND.equals(metric)) return 0xFF22D3AA;
        if (METRIC_PRECIP.equals(metric)) return palette.precip;
        if (METRIC_UV.equals(metric)) return 0xFFFFB300;
        if (METRIC_HUMIDITY.equals(metric)) return 0xFF38BDF8;
        if (METRIC_PRESSURE.equals(metric)) return 0xFFA78BFA;
        if (METRIC_VISIBILITY.equals(metric)) return 0xFF60A5FA;
        return palette.accent;
    }

    private int secondaryColor() {
        if (METRIC_WIND.equals(metric)) return 0xFF65A30D;
        return (palette.muted & 0x00FFFFFF) | 0xBB000000;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (hours.length < 2) return;
        Context ctx = getContext();
        float w = getWidth(), h = getHeight();
        boolean isWind = METRIC_WIND.equals(metric);
        boolean isPrecip = METRIC_PRECIP.equals(metric);

        // Вычисляем диапазон min..max
        double minV = Double.MAX_VALUE, maxV = -Double.MAX_VALUE;
        for (Models.HourPoint hp : hours) {
            double v1 = primaryVal(hp);
            if (!Double.isNaN(v1)) {
                minV = Math.min(minV, v1);
                maxV = Math.max(maxV, v1);
            }
            double v2 = secondaryVal(hp);
            if (!Double.isNaN(v2)) {
                minV = Math.min(minV, v2);
                maxV = Math.max(maxV, v2);
            }
        }
        if (minV == Double.MAX_VALUE) {
            minV = 0;
            maxV = 10;
        }
        if (isWind || isPrecip || METRIC_UV.equals(metric) || METRIC_VISIBILITY.equals(metric)) {
            minV = 0;
        }
        if (METRIC_HUMIDITY.equals(metric)) {
            minV = 0;
            maxV = 100;
        } else if (isPrecip) {
            maxV = Math.max(maxV * 1.25, Fmt.imperial(units) ? 0.2 : 2.0);
        } else if (METRIC_UV.equals(metric)) {
            maxV = Math.max(Math.ceil(maxV) + 1, 6);
        } else {
            double span = Math.max(1.0, maxV - minV);
            maxV += span * 0.14;
            if (!isWind && !METRIC_VISIBILITY.equals(metric)) minV -= span * 0.10;
        }
        if (maxV <= minV) maxV = minV + 1.0;

        int gridColor = (palette.muted & 0x00FFFFFF) | 0x33000000;
        paint.setTypeface(AppFont.typeface(ctx));
        float axisTextSz = Ui.sp(ctx, 11f);
        paint.setTextSize(axisTextSz);

        float fs = Math.max(1f, Ui.fontScale(ctx));
        float maxAxisLabelW = 0f;
        int ySteps = 4;
        for (int s = 0; s <= ySteps; s++) {
            double val = minV + (maxV - minV) * (s / (float) ySteps);
            maxAxisLabelW = Math.max(maxAxisLabelW, paint.measureText(formatAxisVal(val)));
        }
        float rightAxisW = Math.max(Ui.dp(ctx, 40) * fs, maxAxisLabelW + Ui.dp(ctx, 10));
        float topArrowH = isWind ? Ui.dp(ctx, 26) : Ui.dp(ctx, 10);
        float bottomAxisH = Ui.dp(ctx, 26) * fs;

        plotLeft = Ui.dp(ctx, 8);
        plotRight = w - rightAxisW;
        plotTop = topArrowH;
        plotBottom = h - bottomAxisH;
        float plotW = Math.max(1f, plotRight - plotLeft);
        float plotH = Math.max(1f, plotBottom - plotTop);

        // 1) Горизонтальная сетка и правая ось Y
        for (int s = 0; s <= ySteps; s++) {
            float frac = s / (float) ySteps;
            float y = plotBottom - frac * plotH;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(ctx, 0.8f));
            paint.setColor(gridColor);
            c.drawLine(plotLeft, y, plotRight, y, paint);

            double val = minV + (maxV - minV) * frac;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(palette.muted);
            paint.setTextAlign(Paint.Align.LEFT);
            c.drawText(formatAxisVal(val), plotRight + Ui.dp(ctx, 6), y + axisTextSz * 0.35f, paint);
        }

        // 2) Вертикальная сетка (00:00, 06:00, 12:00, 18:00) и подписи X
        int[] xMarks = new int[]{0, 6, 12, 18};
        for (int xm : xMarks) {
            if (xm >= hours.length) continue;
            float x = xOf(xm, plotW);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(ctx, 0.8f));
            paint.setColor(gridColor);
            c.drawLine(x, plotTop, x, plotBottom, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(palette.muted);
            paint.setTextAlign(xm == 0 ? Paint.Align.LEFT : Paint.Align.CENTER);
            String label = hours[xm].timeIso != null && hours[xm].timeIso.length() >= 16
                    ? hours[xm].timeIso.substring(11, 16) : (xm + ":00");
            c.drawText(label, x, h - Ui.dp(ctx, 6), paint);
        }

        // 3) Для ветра: полоса стрелок направления ветра вдоль верхнего края (как на скрине 1!)
        if (isWind) {
            int step = Math.max(1, hours.length / 11);
            for (int i = 0; i < hours.length; i += step) {
                float ax = xOf(i, plotW);
                float ay = topArrowH * 0.45f;
                boolean past = nowIndex >= 0 && i < nowIndex;
                drawWindArrow(c, ax, ay, hours[i].windDirDeg,
                        past ? ((palette.muted & 0x00FFFFFF) | 0x88000000) : palette.text);
            }
        }

        int col1 = primaryColor();
        int col2 = secondaryColor();

        // 4) Осадки: столбики + кривая, остальные: плавная кривая с градиентной заливкой
        if (isPrecip) {
            float barW = Math.max(Ui.dp(ctx, 4), (plotW / hours.length) * 0.62f);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < hours.length; i++) {
                double v = primaryVal(hours[i]);
                if (Double.isNaN(v)) continue;
                float x = xOf(i, plotW);
                float y = yOf(v, minV, maxV, plotH);
                boolean past = nowIndex >= 0 && i < nowIndex;
                paint.setColor((col1 & 0x00FFFFFF) | (past ? 0x55000000 : 0xCC000000));
                float r = Ui.dp(ctx, 3);
                c.drawRoundRect(x - barW / 2f, y, x + barW / 2f, plotBottom, r, r, paint);
            }
        } else {
            // Сначала вторичная кривая (порывы или «ощущается»)
            drawSeries(c, false, col2, minV, maxV, plotW, plotH, false);
            // Основная кривая с градиентной заливкой
            drawSeries(c, true, col1, minV, maxV, plotW, plotH, true);
        }

        // 5) Линия «сейчас» + яркая точка
        if (nowIndex >= 0 && nowIndex < hours.length) {
            double nv = primaryVal(hours[nowIndex]);
            float nx = xOf(nowIndex, plotW);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(ctx, 1f));
            paint.setColor((palette.text & 0x00FFFFFF) | 0x55000000);
            c.drawLine(nx, plotTop, nx, plotBottom, paint);
            if (!Double.isNaN(nv)) {
                float ny = yOf(nv, minV, maxV, plotH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(palette.bg);
                c.drawCircle(nx, ny, Ui.dp(ctx, 5.5f), paint);
                paint.setColor(palette.text);
                c.drawCircle(nx, ny, Ui.dp(ctx, 3.6f), paint);
            }
        }

        // 6) Интерактивный курсор скраббинга
        if (scrubIndex >= 0 && scrubIndex < hours.length) {
            float sx = xOf(scrubIndex, plotW);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(ctx, 1.5f));
            paint.setColor(palette.text);
            c.drawLine(sx, plotTop, sx, plotBottom, paint);
            double sv = primaryVal(hours[scrubIndex]);
            if (!Double.isNaN(sv)) {
                float sy = yOf(sv, minV, maxV, plotH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(col1);
                c.drawCircle(sx, sy, Ui.dp(ctx, 6f), paint);
                paint.setColor(palette.text);
                c.drawCircle(sx, sy, Ui.dp(ctx, 3f), paint);
            }
        }
    }

    private void drawSeries(Canvas c, boolean primary, int color, double minV, double maxV,
                            float plotW, float plotH, boolean withArea) {
        int n = hours.length;
        float[] xs = new float[n];
        float[] ys = new float[n];
        boolean[] ok = new boolean[n];
        int validCount = 0;
        for (int i = 0; i < n; i++) {
            double v = primary ? primaryVal(hours[i]) : secondaryVal(hours[i]);
            if (!Double.isNaN(v)) {
                xs[i] = xOf(i, plotW);
                ys[i] = yOf(v, minV, maxV, plotH);
                ok[i] = true;
                validCount++;
            }
        }
        if (validCount < 2) return;

        int split = (nowIndex > 0 && nowIndex < n) ? nowIndex : 0;

        // Прошедший участок (пунктир + приглушённая заливка)
        if (split > 0) {
            Path pastLine = buildSmoothPath(xs, ys, ok, 0, split);
            if (withArea) {
                Path pastArea = new Path(pastLine);
                int first = firstValid(ok, 0, split);
                int last = lastValid(ok, 0, split);
                if (first >= 0 && last > first) {
                    pastArea.lineTo(xs[last], plotBottom);
                    pastArea.lineTo(xs[first], plotBottom);
                    pastArea.close();
                    fillPaint.setStyle(Paint.Style.FILL);
                    fillPaint.setShader(new LinearGradient(0, plotTop, 0, plotBottom,
                            (color & 0x00FFFFFF) | 0x38000000,
                            (color & 0x00FFFFFF) | 0x08000000,
                            Shader.TileMode.CLAMP));
                    c.drawPath(pastArea, fillPaint);
                    fillPaint.setShader(null);
                }
            }
            dashPaint.setColor((color & 0x00FFFFFF) | (primary ? 0x88000000 : 0x55000000));
            dashPaint.setStrokeWidth(Ui.dp(getContext(), primary ? 2.4f : 1.8f));
            c.drawPath(pastLine, dashPaint);
        }

        // Будущий/основной участок (сплошная кривая + насыщенная градиентная заливка)
        Path futureLine = buildSmoothPath(xs, ys, ok, split, n - 1);
        if (withArea) {
            Path futureArea = new Path(futureLine);
            int first = firstValid(ok, split, n - 1);
            int last = lastValid(ok, split, n - 1);
            if (first >= 0 && last > first) {
                futureArea.lineTo(xs[last], plotBottom);
                futureArea.lineTo(xs[first], plotBottom);
                futureArea.close();
                fillPaint.setStyle(Paint.Style.FILL);
                fillPaint.setShader(new LinearGradient(0, plotTop, 0, plotBottom,
                        (color & 0x00FFFFFF) | 0x66000000,
                        (color & 0x00FFFFFF) | 0x0A000000,
                        Shader.TileMode.CLAMP));
                c.drawPath(futureArea, fillPaint);
                fillPaint.setShader(null);
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(getContext(), primary ? 3.0f : 2.0f));
        paint.setColor(primary ? color : ((color & 0x00FFFFFF) | 0xAA000000));
        c.drawPath(futureLine, paint);
    }

    private Path buildSmoothPath(float[] xs, float[] ys, boolean[] ok, int from, int to) {
        Path path = new Path();
        int prev = -1;
        for (int i = from; i <= to && i < xs.length; i++) {
            if (!ok[i]) continue;
            if (prev < 0) {
                path.moveTo(xs[i], ys[i]);
            } else {
                float mx = (xs[prev] + xs[i]) * 0.5f;
                path.cubicTo(mx, ys[prev], mx, ys[i], xs[i], ys[i]);
            }
            prev = i;
        }
        return path;
    }

    private int firstValid(boolean[] ok, int from, int to) {
        for (int i = from; i <= to && i < ok.length; i++) if (ok[i]) return i;
        return -1;
    }

    private int lastValid(boolean[] ok, int from, int to) {
        for (int i = Math.min(to, ok.length - 1); i >= from; i--) if (ok[i]) return i;
        return -1;
    }

    private void drawWindArrow(Canvas c, float cx, float cy, int windDirDeg, int color) {
        c.save();
        // Направление, куда дует ветер: windDirDeg + 180
        c.rotate(windDirDeg + 180f, cx, cy);
        float len = Ui.dp(getContext(), 5.5f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(getContext(), 1.6f));
        paint.setColor(color);
        c.drawLine(cx, cy + len, cx, cy - len, paint);
        c.drawLine(cx, cy - len, cx - Ui.dp(getContext(), 3f), cy - len + Ui.dp(getContext(), 3.2f), paint);
        c.drawLine(cx, cy - len, cx + Ui.dp(getContext(), 3f), cy - len + Ui.dp(getContext(), 3.2f), paint);
        c.restore();
    }

    private float xOf(int index, float plotW) {
        return plotLeft + plotW * (index / (float) Math.max(1, hours.length - 1));
    }

    private float yOf(double val, double minV, double maxV, float plotH) {
        double f = (val - minV) / (maxV - minV);
        if (f < 0) f = 0;
        if (f > 1) f = 1;
        return plotBottom - (float) f * plotH;
    }

    private String formatAxisVal(double v) {
        if (METRIC_TEMP.equals(metric) || METRIC_FEELS.equals(metric)) return Math.round(v) + "°";
        if (METRIC_HUMIDITY.equals(metric)) return Math.round(v) + "%";
        if (METRIC_PRECIP.equals(metric) || METRIC_PRESSURE.equals(metric)) return Fmt.trim(v, 1);
        return String.valueOf(Math.round(v));
    }
}
