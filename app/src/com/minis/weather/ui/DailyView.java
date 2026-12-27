package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewConfiguration;

import com.minis.weather.R;
import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.data.Wmo;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Список 10 дней на Canvas: день, иконка, вероятность осадков, шкала min..max, температуры.
 *
 * Колонки считает {@link DailyLayout} по ИЗМЕРЕННЫМ ширинам текстов (шрифт может быть
 * кастомным из лончера), поэтому «Tomorrow» и «81%» не наезжают на иконку ни на 360dp,
 * ни на узком экране: колонка дня всегда вмещает самую длинную подпись целиком, а при
 * нехватке места ужимаются иконка, зазоры и колонки %/min/max (см. DailyLayout).
 */
public class DailyView extends View {

    /** 1.0.12: нажатие на строку дня → подробности дня (DayActivity). */
    public interface OnDayClickListener {
        void onDayClick(int index);
    }

    private final Palette palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 1.0.12: подсветка нажатой строки (accent 12%). */
    private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Models.DayPoint[] days = new Models.DayPoint[0];
    private double currentTempC = Double.NaN;
    private String units = Fmt.METRIC;
    private OnDayClickListener dayListener;
    /** Индекс нажатой строки (или -1): DOWN внутри строки, сброс по slop/UP/CANCEL. */
    private int pressedIdx = -1;
    private int downIdx = -1;
    private float downY;

    public DailyView(Context c, Palette p) {
        super(c);
        this.palette = p;
        // 1.0.12: строки дней — интерактивные (тап → подробности дня)
        setClickable(true);
        setFocusable(true);
        setSoundEffectsEnabled(true);
        setContentDescription(c.getString(R.string.daily_hint));
    }

    public void setOnDayClickListener(OnDayClickListener l) {
        this.dayListener = l;
    }

    /**
     * Индекс строки по координате y. Геометрия ровно та же, что в onDraw:
     * rowH = getHeight() / (float) days.length (деление именно на float —
     * целочисленное дало бы другой индекс на последней строке при нечётной высоте).
     */
    private int dayAt(float y) {
        if (days == null || days.length == 0) return -1;
        float rowH = getHeight() / (float) days.length;
        if (rowH <= 0) return -1;
        int i = (int) Math.floor(y / rowH);
        return (i < 0 || i >= days.length) ? -1 : i;
    }

    /**
     * 1.0.12: тап по строке дня. Родителю перехват НЕ запрещаем —
     * ScrollView сам перехватывает MOVE после slop и присылает ACTION_CANCEL,
     * поэтому вертикальный скролл списка не ломается.
     */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e == null) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downIdx = dayAt(e.getY());
            if (downIdx < 0) {
                pressedIdx = -1;
                return false;
            }
            downY = e.getY();
            pressedIdx = downIdx;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            if (pressedIdx >= 0 && Math.abs(e.getY() - downY) > slop) {
                pressedIdx = -1;
                invalidate();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            int up = dayAt(e.getY());
            if (pressedIdx >= 0 && up == downIdx) {
                playSoundEffect(SoundEffectConstants.CLICK);
                performClick();
                if (dayListener != null) dayListener.onDayClick(downIdx);
            }
            pressedIdx = -1;
            downIdx = -1;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            pressedIdx = -1;
            downIdx = -1;
            invalidate();
            return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    public void setData(Models.Forecast f, String units) {
        this.units = Fmt.norm(units);
        days = f == null || f.daily == null ? new Models.DayPoint[0] : f.daily;
        currentTempC = (f != null && f.now != null) ? f.now.tempC : Double.NaN;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int rowH = Math.round(Ui.dp(getContext(), 40) * Math.max(1f, Ui.fontScale(getContext())));
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 320), wSpec),
                resolveSize(rowH * Math.max(1, days.length), hSpec));
    }

    /** Подпись дня: Today / Tomorrow / «Пн» и т.д. — через DayLabels (общая с DayActivity). */
    private String dayLabel(int i, Models.DayPoint d, SimpleDateFormat in, SimpleDateFormat out) {
        return DayLabels.label(i, d.dateIso, getContext().getString(R.string.today),
                getContext().getString(R.string.tomorrow), in, out);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (days.length == 0) return;
        float w = getWidth();
        float rowH = getHeight() / (float) days.length;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (Models.DayPoint d : days) {
            min = Math.min(min, Fmt.tempValue(d.tMin, units));
            max = Math.max(max, Fmt.tempValue(d.tMax, units));
        }
        if (max - min < 1) max = min + 1;

        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("EEE", Locale.getDefault());

        float s = Math.min(1f, w / dp(304));
        float labelSize = Ui.sp(getContext(), 12.5f) * s;
        float tempSize = Ui.sp(getContext(), 13f) * s;
        float probSize = Ui.sp(getContext(), 11f) * s;
        paint.setTypeface(AppFont.typeface(getContext()));

        // 1) измеряем тексты — от них зависят ширины колонок
        paint.setTextSize(labelSize);
        float dayNeed = 0f;
        String[] labels = new String[days.length];
        for (int i = 0; i < days.length; i++) {
            labels[i] = dayLabel(i, days[i], in, out);
            dayNeed = Math.max(dayNeed, paint.measureText(labels[i]));
        }
        paint.setTextSize(tempSize);
        float minNeed = 0f, maxNeed = 0f;
        boolean anyProb = false;
        for (Models.DayPoint d : days) {
            minNeed = Math.max(minNeed, paint.measureText(Fmt.temp(d.tMin, units)));
            maxNeed = Math.max(maxNeed, paint.measureText(Fmt.temp(d.tMax, units)));
            if (d.probPrecip >= 20) anyProb = true;
        }
        paint.setTextSize(probSize);
        float probNeed = anyProb ? paint.measureText("100%") : 0f;

        DailyLayout.Box box = DailyLayout.compute(w, dp(1), dayNeed, probNeed, minNeed, maxNeed);
        float secScale = Math.max(0.75f, box.scale);
        float drawProbSize = probSize * secScale;
        float drawTempSize = tempSize * secScale;
        float barH = dp(5) * s;

        // 1.0.12: подсветка нажатой строки — accent 12%, до отрисовки содержимого строк
        if (pressedIdx >= 0 && pressedIdx < days.length) {
            float r = dp(12);
            pressPaint.setStyle(Paint.Style.FILL);
            pressPaint.setColor((palette.accent & 0x00FFFFFF) | 0x1F000000);
            c.drawRoundRect(0, pressedIdx * rowH + 2, w, (pressedIdx + 1) * rowH - 2, r, r, pressPaint);
        }

        for (int i = 0; i < days.length; i++) {
            Models.DayPoint d = days[i];
            float cy = i * rowH + rowH / 2f;

            // 2) день недели: колонка уже вмещает самую длинную подпись (DailyLayout),
            //    fit/ellipsize оставлены страховкой и при штатной геометрии не срабатывают
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(palette.text);
            String label = labels[i];
            paint.setTextSize(labelSize);
            float tw = paint.measureText(label);
            float fitSize = DailyLayout.fitTextSize(labelSize, tw, box.dayW, 0.72f);
            paint.setTextSize(fitSize);
            CharSequence fit = TextUtils.ellipsize(label, new TextPaint(paint), box.dayW,
                    TextUtils.TruncateAt.END);
            c.drawText(fit.toString(), box.dayX, cy + fitSize * 0.36f, paint);

            // 3) иконка — строго правее колонки дня.
            // box.iconX — ЛЕВАЯ кромка бокса иконки, WeatherIcon.draw ждёт ЦЕНТР:
            // без этой поправки иконка наезжала на подпись дня (регрессия 1.0.5).
            paint.setTextSize(tempSize);
            WeatherIcon.draw(c, Wmo.icon(d.weatherCode), box.iconX + box.iconSize / 2f, cy,
                    box.iconSize, paint);

            // 4) вероятность осадков — своя колонка справа от иконки
            // (иконка могла оставить Paint в режиме STROKE — текст рисуем заливкой)
            paint.setStyle(Paint.Style.FILL);
            if (d.probPrecip >= 20) {
                paint.setTextSize(drawProbSize);
                paint.setColor(palette.accent);
                paint.setTextAlign(Paint.Align.RIGHT);
                c.drawText(d.probPrecip + "%", box.probRight, cy + drawProbSize * 0.36f, paint);
            }

            // 5) полоса температур — между колонками min и max, с зазорами + точка текущей темп. сегодня
            float y = cy - barH / 2f;
            if (box.barRight > box.barLeft) {
                paint.setColor(palette.surfaceVariant);
                c.drawRoundRect(box.barLeft, y, box.barRight, y + barH, barH / 2, barH / 2, paint);
                float l = (float) ((Fmt.tempValue(d.tMin, units) - min) / (max - min));
                float r = (float) ((Fmt.tempValue(d.tMax, units) - min) / (max - min));
                float bx1 = box.barLeft + (box.barRight - box.barLeft) * l;
                float bx2 = box.barLeft + (box.barRight - box.barLeft) * r;
                paint.setColor(palette.accent);
                c.drawRoundRect(bx1, y, Math.max(bx2, bx1 + barH), y + barH, barH / 2, barH / 2, paint);
                if (i == 0 && !Double.isNaN(currentTempC)) {
                    float curF = (float) ((Fmt.tempValue(currentTempC, units) - min) / (max - min));
                    if (curF < 0f) curF = 0f;
                    if (curF > 1f) curF = 1f;
                    float dotX = box.barLeft + (box.barRight - box.barLeft) * curF;
                    paint.setColor(palette.surface);
                    c.drawCircle(dotX, cy, barH * 0.95f, paint);
                    paint.setColor(palette.text);
                    c.drawCircle(dotX, cy, barH * 0.62f, paint);
                }
            }

            // Тонкий разделитель между строками дней (как в Apple Weather)
            if (i < days.length - 1) {
                paint.setColor((palette.muted & 0x00FFFFFF) | 0x22000000);
                c.drawRect(box.dayX, (i + 1) * rowH - 1f, box.maxRight, (i + 1) * rowH, paint);
            }

            // 6) температуры: min слева от полосы, max — у правого края, обе в своих колонках
            paint.setTextSize(drawTempSize);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setColor(palette.muted);
            c.drawText(Fmt.temp(d.tMin, units), box.minRight, cy + drawTempSize * 0.36f, paint);
            paint.setColor(palette.text);
            c.drawText(Fmt.temp(d.tMax, units), box.maxRight, cy + drawTempSize * 0.36f, paint);
        }
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }
}
