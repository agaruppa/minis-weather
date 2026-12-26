package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import com.minis.weather.theme.Contrast;
import com.minis.weather.theme.Palette;

/** M3-ползунок (порт идеи SysLine): дискретное значение, шаг step. */
public class M3Slider extends View {

    public interface Listener {
        void onValueChanged(int value);

        void onValueSettled(int value);
    }

    private final Palette palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int min = 0, max = 100, step = 1, value = 0;
    private Listener listener;

    public M3Slider(Context c, Palette p) {
        super(c);
        this.palette = p;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setRange(int min, int max, int step) {
        this.min = min;
        this.max = Math.max(max, min + step);
        this.step = Math.max(1, step);
        if (value < min) value = min;
        if (value > this.max) value = this.max;
        invalidate();
    }

    /** 1.0.13: пределы и шаг по отдельности (настройка «Скругление кнопок»: 0..24 шаг 4). */
    public void setMin(int v) {
        min = v;
        max = Math.max(max, min + step);
        value = clamp(value);
        invalidate();
    }

    public void setMax(int v) {
        max = Math.max(v, min + step);
        value = clamp(value);
        invalidate();
    }

    public void setStep(int v) {
        step = Math.max(1, v);
        value = clamp(value);
        invalidate();
    }

    public void setValue(int v) {
        value = clamp(v);
        invalidate();
    }

    public int getValue() {
        return value;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private int clamp(int v) {
        if (v < min) return min;
        if (v > max) return max;
        int steps = Math.round((v - min) / (float) step);
        return Math.min(max, min + steps * step);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        // 1.0.21 (ревизия №14): высота ползунка — тач-зона 48dp (Ui.TOUCH_DP), было 44dp
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 200), wSpec),
                resolveSize(Ui.dp(getContext(), Ui.TOUCH_DP), hSpec));
    }

    /**
     * 1.0.21 (ревизия №14): для TalkBack ползунок — это slider: класс SeekBar,
     * диапазон RangeInfo и текущее значение в описании.
     */
    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.SeekBar.class.getName());
        info.setRangeInfo(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.obtain(
                android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                min, max, value));
        info.setContentDescription(getContext().getString(
                com.minis.weather.R.string.slider_cd, value));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float cy = h / 2f;
        float pad = Ui.dp(getContext(), 10);
        float left = pad, right = w - pad;
        float frac = (max - min) == 0 ? 0 : (value - min) / (float) (max - min);
        float cx = left + (right - left) * frac;

        float trackH = Ui.dp(getContext(), 4);
        paint.setColor(Contrast.blend(palette.surface, palette.text, 0.25f));
        c.drawRoundRect(left, cy - trackH / 2f, right, cy + trackH / 2f, trackH / 2f, trackH / 2f, paint);
        paint.setColor(palette.accent);
        c.drawRoundRect(left, cy - trackH / 2f, cx, cy + trackH / 2f, trackH / 2f, trackH / 2f, paint);

        // насечки
        int ticks = (max - min) / step;
        if (ticks > 0 && ticks <= 12) {
            paint.setColor(Contrast.blend(palette.surface, palette.text, 0.35f));
            for (int i = 0; i <= ticks; i++) {
                float tx = left + (right - left) * (i / (float) ticks);
                c.drawCircle(tx, cy + Ui.dp(getContext(), 10), Ui.dp(getContext(), 1.5f), paint);
            }
        }
        paint.setColor(palette.accent);
        c.drawCircle(cx, cy, Ui.dp(getContext(), 10), paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                float pad = Ui.dp(getContext(), 10);
                float left = pad, right = getWidth() - pad;
                float frac = (e.getX() - left) / (right - left);
                if (frac < 0) frac = 0;
                if (frac > 1) frac = 1;
                int v = clamp(Math.round(min + (max - min) * frac));
                if (v != value) {
                    value = v;
                    invalidate();
                    if (listener != null) listener.onValueChanged(value);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (listener != null) listener.onValueSettled(value);
                return true;
        }
        return super.onTouchEvent(e);
    }
}
