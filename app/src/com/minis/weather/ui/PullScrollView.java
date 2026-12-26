package com.minis.weather.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/**
 * 1.0.16: ScrollView с «потяни вниз для обновления» — без внешних зависимостей
 * (проект собирается без gradle/androidx, SwipeRefreshLayout недоступен).
 *
 * Жест считается только когда список уже наверху (scrollY == 0). Слушатель получает
 * прогресс 0..1 (для подсказки/индикатора) и onRefresh() при отпускании за порогом.
 * Собственного индикатора нет — его рисует активити (MainActivity.refreshHint).
 */
public class PullScrollView extends ScrollView {

    public interface OnPullListener {
        /** 0 — не тянут, 1 — порог достигнут. */
        void onPull(float progress);

        /** Палец отпущен за порогом — можно обновлять. */
        void onRefresh();
    }

    private final int slop;
    private final float thresholdPx;
    private float downY;
    private boolean pulling;
    private OnPullListener listener;

    public PullScrollView(Context c) {
        this(c, null);
    }

    public PullScrollView(Context c, AttributeSet a) {
        super(c, a);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        thresholdPx = 64f * c.getResources().getDisplayMetrics().density;
    }

    public void setOnPullListener(OnPullListener l) {
        listener = l;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev != null) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = ev.getY();
                    pulling = false;
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dy = ev.getY() - downY;
                    if (getScrollY() <= 0 && dy > slop) {
                        pulling = true;
                        if (listener != null) {
                            listener.onPull(Math.min(1f, (dy - slop) / thresholdPx));
                        }
                    } else if (pulling) {
                        pulling = false;
                        if (listener != null) listener.onPull(0f);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean fire = pulling && ev.getActionMasked() == MotionEvent.ACTION_UP
                            && getScrollY() <= 0 && (ev.getY() - downY - slop) >= thresholdPx;
                    pulling = false;
                    if (listener != null) {
                        listener.onPull(0f);
                        if (fire) listener.onRefresh();
                    }
                    break;
                }
                default:
                    break;
            }
        }
        return super.onTouchEvent(ev);
    }
}
