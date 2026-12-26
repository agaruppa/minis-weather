package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.minis.weather.theme.Palette;

/** M3-подобный сегментированный переключатель (порт идеи SysLine). */
public class SegmentedControl extends LinearLayout {

    public interface Listener {
        void onSelected(int index);
    }

    private final Palette palette;
    private String[] labels = new String[0];
    private TextView[] views = new TextView[0];
    private int selected = 0;
    private Listener listener;

    public SegmentedControl(Context c, Palette p) {
        super(c);
        this.palette = p;
        setOrientation(HORIZONTAL);
        setBackground(Ui.round(p.surfaceVariant, Radii.buttonDp(), c));
        int pad = Ui.dp(c, 4);
        setPadding(pad, pad, pad, pad);
    }

    public void setLabels(String[] labels) {
        this.labels = labels;
        removeAllViews();
        views = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = new TextView(getContext());
            t.setText(labels[i]);
            t.setTextSize(13f);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(getContext(), 6), Ui.dp(getContext(), 10), Ui.dp(getContext(), 6), Ui.dp(getContext(), 10));
            t.setMaxLines(2);
            t.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selected == idx) return;
                    setSelected(idx, true);
                }
            });
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            addView(t, lp);
            views[i] = t;
        }
        refresh();
    }

    public void setSelected(int index, boolean notify) {
        if (index < 0 || index >= views.length) return;
        selected = index;
        refresh();
        if (notify && listener != null) listener.onSelected(index);
    }

    public int getSelected() {
        return selected;
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    private void refresh() {
        // 1.0.12: фон сегмента всегда через Ui.rippleBg — рябь по роли сегмента,
        // радиус из ButtonSpec (12dp), зона нажатия не меньше 48dp
        android.content.Context c = getContext();
        for (int i = 0; i < views.length; i++) {
            boolean sel = i == selected;
            int content = sel ? palette.accent : 0x00000000;
            int rippleSrc = sel ? palette.onAccent : palette.accent;
            int ripple = (rippleSrc & 0x00FFFFFF) | 0x33000000;
            views[i].setMinHeight(Ui.dp(c, ButtonSpec.H_DP));
            views[i].setBackground(Ui.rippleBg(ripple, content, Radii.buttonDp(), c));
            views[i].setTextColor(sel ? palette.onAccent : palette.muted);
            views[i].setTypeface(com.minis.weather.theme.AppFont.typeface(c), sel ? Typeface.BOLD : Typeface.NORMAL);
        }
    }
}
