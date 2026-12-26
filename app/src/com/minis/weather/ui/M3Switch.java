package com.minis.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.minis.weather.theme.Palette;

/** M3-переключатель (порт идеи SysLine): дорожка + ползунок, анимация 160 мс. */
public class M3Switch extends View {

    public interface Listener {
        void onCheckedChanged(boolean checked);
    }

    private final Palette palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean checked;
    private float pos;
    private Listener listener;

    public M3Switch(Context c, Palette p) {
        super(c);
        this.palette = p;
        setClickable(true);
        setFocusable(true);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle(true);
            }
        });
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean v, boolean animate) {
        checked = v;
        if (!animate) {
            pos = v ? 1f : 0f;
            invalidate();
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(pos, v ? 1f : 0f);
        a.setDuration(160);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator anim) {
                pos = (Float) anim.getAnimatedValue();
                invalidate();
            }
        });
        a.start();
    }

    public void toggle(boolean notify) {
        setChecked(!checked, true);
        if (notify && listener != null) listener.onCheckedChanged(checked);
    }

    /** 1.0.21 (ревизия №13): для TalkBack переключатель — это switch с состоянием checked. */
    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Switch.class.getName());
        info.setCheckable(true);
        info.setChecked(checked);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = Ui.dp(getContext(), 52);
        int h = Ui.dp(getContext(), 32);
        setMeasuredDimension(resolveSize(w, wSpec), resolveSize(h, hSpec));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float trackH = h * 0.62f;
        float top = (h - trackH) / 2f;
        float r = trackH / 2f;
        int off = com.minis.weather.theme.Contrast.blend(palette.surface, palette.text, 0.25f);
        paint.setColor(com.minis.weather.theme.Contrast.blend(off, palette.accent, pos));
        c.drawRoundRect(0, top, w, top + trackH, r, r, paint);

        float thumbR = h * 0.38f;
        float cx = thumbR + (w - 2 * thumbR) * pos;
        paint.setColor(com.minis.weather.theme.Contrast.blend(palette.text, palette.onAccent, pos));
        c.drawCircle(cx, h / 2f, thumbR, paint);
    }
}
