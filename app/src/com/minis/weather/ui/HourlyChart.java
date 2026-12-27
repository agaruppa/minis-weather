package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/** Почасовой график на Canvas: кривая температуры, иконки, столбики осадков, подписи часов. */
public class HourlyChart extends View {

    private final Palette palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Models.HourPoint[] hours = new Models.HourPoint[0];
    private String units = Fmt.METRIC;
    /** 1.0.12: подпись «сейчас» рисуется только у текущего дня (первый столбец). */
    private boolean firstIsNow = true;

    public HourlyChart(Context c, Palette p) {
        super(c);
        this.palette = p;
    }

    /** 1.0.21 (ревизия №17): кегль текста на canvas — в sp, а не в dp. */
    private float sp(float v) {
        return android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, v,
                getResources().getDisplayMetrics());
    }

    public void setData(Models.Forecast f, String units, long now) {
        if (f == null || f.hourly == null) {
            apply(new Models.HourPoint[0], units, true);
            return;
        }
        int start = 0;
        long best = Long.MAX_VALUE;
        for (int i = 0; i < f.hourly.length; i++) {
            long t = com.minis.weather.data.Parse.parseIso(f.hourly[i].timeIso) - f.utcOffsetSec * 1000L;
            long d = Math.abs(t - now);
            if (d < best) {
                best = d;
                start = i;
            }
        }
        int n = Math.min(24, f.hourly.length - start);
        if (n < 0) n = 0;
        Models.HourPoint[] slice = new Models.HourPoint[n];
        System.arraycopy(f.hourly, start, slice, 0, n);
        apply(slice, units, true);
    }

    /**
     * 1.0.12: готовый срез часов (например, 24 часа одного дня из DayActivity).
     * firstIsNow = true только для сегодняшнего дня — тогда первый столбец подписан «сейчас».
     */
    public void setData(Models.HourPoint[] slice, String units, boolean firstIsNow) {
        apply(slice, units, firstIsNow);
    }

    private void apply(Models.HourPoint[] h, String units, boolean firstIsNow) {
        this.units = Fmt.norm(units);
        this.firstIsNow = firstIsNow;
        this.hours = h == null ? new Models.HourPoint[0] : h;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int h = Math.round(Ui.dp(getContext(), 168) * Math.max(1f, Ui.fontScale(getContext())));
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 320), wSpec), resolveSize(h, hSpec));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (hours.length == 0) return;
        paint.setTypeface(AppFont.typeface(getContext()));
        float fs = Math.max(1f, Ui.fontScale(getContext()));
        float padTop = Ui.dp(getContext(), 44) * fs;
        float padBottom = Ui.dp(getContext(), 34) * fs;
        float plotH = h - padTop - padBottom;
        float colW = w / hours.length;

        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (Models.HourPoint hp : hours) {
            double t = Fmt.tempValue(hp.tempC, units);
            if (t < min) min = t;
            if (t > max) max = t;
        }
        if (max - min < 1) {
            max = min + 1;
        }

        // столбики осадков (снизу)
        float barBase = h - padBottom;
        float barMax = Ui.dp(getContext(), 16);
        for (int i = 0; i < hours.length; i++) {
            double p = hours[i].precipMm;
            if (p > 0.05) {
                float bh = (float) Math.min(1.0, p / 3.0) * barMax;
                // 1.0.21 (ревизия №17): цвет осадков — токен палитры, не литерал
                paint.setColor(palette.precip);
                paint.setAlpha(150);
                paint.setStyle(Paint.Style.FILL);
                c.drawRoundRect(i * colW + colW * 0.3f, barBase - bh, i * colW + colW * 0.7f, barBase,
                        colW * 0.2f, colW * 0.2f, paint);
                paint.setAlpha(255);
            }
        }

        // кривая
        Path path = new Path();
        float[] xs = new float[hours.length];
        float[] ys = new float[hours.length];
        for (int i = 0; i < hours.length; i++) {
            float x = i * colW + colW / 2f;
            double t = Fmt.tempValue(hours[i].tempC, units);
            float y = padTop + (float) ((max - t) / (max - min)) * plotH;
            xs[i] = x;
            ys[i] = y;
        }
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i < hours.length; i++) {
            float mx = (xs[i - 1] + xs[i]) / 2f;
            path.cubicTo(mx, ys[i - 1], mx, ys[i], xs[i], ys[i]);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 2));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(palette.accent);
        c.drawPath(path, paint);

        // точки + подписи температуры + иконки
        // 1.0.21 (ревизия №2): иконка занимает ВЕРХНЮЮ полосу padTop, подпись температуры
        // прижимается ниже полосы иконки (clamp) — иконка больше не затирает градусы.
        paint.setStyle(Paint.Style.FILL);
        float iconSize = Math.min(colW * 0.9f, Ui.dp(getContext(), 20));
        float iconCy = iconSize / 2f + Ui.dp(getContext(), 2);
        float iconBottom = iconCy + iconSize / 2f;
        float tempSp = 12f;
        paint.setTextSize(sp(tempSp));
        Paint.FontMetrics fm = paint.getFontMetrics();
        float labelMinY = iconBottom + (fm.descent - fm.ascent) + Ui.dp(getContext(), 2);
        for (int i = 0; i < hours.length; i++) {
            // 1.0.21 (P3): одна ветка i%2==0 на точку и подпись — не два одинаковых if
            final boolean even = i % 2 == 0;
            if (even) {
                c.drawCircle(xs[i], ys[i], Ui.dp(getContext(), 2.4f), paint);
            }
            // иконка — в верхней полосе, над всей областью подписей
            WeatherIcon.draw(c, com.minis.weather.data.Wmo.icon(hours[i].weatherCode),
                    xs[i], iconCy, iconSize, paint);
            paint.setStyle(Paint.Style.FILL);
            if (even) {
                paint.setTextSize(sp(tempSp));
                paint.setColor(palette.text);
                paint.setTextAlign(Paint.Align.CENTER);
                float ly = ys[i] - Ui.dp(getContext(), 6);
                if (ly < labelMinY) ly = labelMinY;
                c.drawText(Fmt.temp(hours[i].tempC, units), xs[i], ly, paint);
            }
        }

        // часы
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(sp(11f));
        paint.setColor(palette.muted);
        Calendar cal = Calendar.getInstance();
        for (int i = 0; i < hours.length; i += 2) {
            cal.setTimeInMillis(com.minis.weather.data.Parse.parseIso(hours[i].timeIso));
            String label = (i == 0 && firstIsNow) ? getContext().getString(com.minis.weather.R.string.now)
                    : String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY));
            c.drawText(label, xs[i], h - Ui.dp(getContext(), 14), paint);
        }
        // подпись «%» вероятности под столбиком там, где она высокая
        paint.setTextSize(sp(10f));
        paint.setColor(palette.muted);
        for (int i = 0; i < hours.length; i++) {
            if (hours[i].probPrecip >= 30 && i % 2 == 0) {
                c.drawText(hours[i].probPrecip + "%", xs[i], barBase - barMax - Ui.dp(getContext(), 2), paint);
            }
        }
    }
}
