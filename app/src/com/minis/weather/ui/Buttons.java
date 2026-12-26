package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;

/**
 * 1.0.12: android-слой единой системы кнопок (см. {@link ButtonSpec}).
 * Все размеры, радиусы, цвета и рябь — только через ButtonSpec / Ui.touch / Ui.rippleBg.
 */
public final class Buttons {

    private Buttons() {
    }

    /** Новая кнопка с текстом из ресурса. */
    public static TextView make(Context c, Palette p, ButtonSpec.Role role, int textRes,
                                View.OnClickListener l) {
        TextView t = Ui.text(c, p, textRes, ButtonSpec.TEXT_SP, ButtonSpec.textColor(p, role), false);
        apply(t, p, role);
        t.setOnClickListener(l);
        return t;
    }

    /** Новая кнопка с готовым текстом. */
    public static TextView make(Context c, Palette p, ButtonSpec.Role role, CharSequence text,
                                View.OnClickListener l) {
        TextView t = Ui.text(c, p, 0, ButtonSpec.TEXT_SP, ButtonSpec.textColor(p, role), false);
        t.setText(text);
        apply(t, p, role);
        t.setOnClickListener(l);
        return t;
    }

    /**
     * Стилизует готовую view (из XML или созданную кодом) по роли: кегль 14sp, без капса,
     * gravity CENTER, зона ≥ 48dp, padding 20dp по горизонтали, цвет текста и заливка по роли,
     * рябь по маске (content 20%, для TEXT — accent 20%), clickable/focusable.
     */
    public static <T extends View> T apply(T v, Palette p, ButtonSpec.Role role) {
        if (v == null) return null;
        Context c = v.getContext();
        v.setMinimumHeight(Ui.dp(c, ButtonSpec.H_DP));
        v.setMinimumWidth(Ui.dp(c, ButtonSpec.H_DP));
        // 1.0.17: иконочная кнопка (фиксированная ширина 48dp) — без бокового padding 20dp,
        // иначе глиф обрезается (btnBack/btnRadar/зум/слои в шапке карты). Раньше это
        // лечилось только точечно для btnRadar.
        int padH = Ui.dp(c, ButtonSpec.PAD_H_DP);
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && lp.width > 0 && lp.width <= Ui.dp(c, ButtonSpec.ICON_BTN_DP)) padH = 0;
        v.setPadding(padH, 0, padH, 0);
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextSize(ButtonSpec.TEXT_SP);
            t.setAllCaps(false);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(ButtonSpec.textColor(p, role));
            t.setTypeface(AppFont.typeface(c), Typeface.NORMAL);
        }
        int content = ButtonSpec.contentColor(p, role);
        int rippleSrc = role == ButtonSpec.Role.TEXT ? p.accent : content;
        int ripple = (rippleSrc & 0x00FFFFFF) | 0x33000000;
        v.setBackground(Ui.rippleBg(ripple, content, ButtonSpec.radiusDp(role), c));
        v.setClickable(true);
        v.setFocusable(true);
        v.setTag(ButtonSpec.tagOf(role));
        return v;
    }

    /**
     * 1.0.20: плоская кнопка тулбара/шапки (ТЗ 1, решение владельца 3а — «без обводки»):
     * высота 44dp, радиус 12dp (chip=true → pill), плоская заливка чуть светлее панели,
     * без рамки и без elevation, глиф 24sp по центру. Рябь — от цвета заливки.
     * Система ролей (PRIMARY/TONAL/TEXT) не тронута: это расширение для тулбаров.
     */
    public static <T extends View> T applyToolbar(T v, Palette p, boolean chip) {
        if (v == null) return null;
        Context c = v.getContext();
        int h = Ui.dp(c, ButtonSpec.TOOLBAR_H_DP);
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null) {
            lp.height = h;
            if (lp.width > 0 && lp.width <= Ui.dp(c, ButtonSpec.ICON_BTN_DP)) {
                lp.width = Ui.dp(c, ButtonSpec.TOOLBAR_ICON_DP);
            }
            v.setLayoutParams(lp);
        }
        v.setMinimumHeight(h);
        v.setMinimumWidth(h);
        v.setPadding(chip ? Ui.dp(c, 12) : 0, 0, chip ? Ui.dp(c, 12) : 0, 0);
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextSize(ButtonSpec.TOOLBAR_GLYPH_SP);
            t.setAllCaps(false);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(ButtonSpec.toolbarTextColor(p));
            t.setTypeface(AppFont.typeface(c), Typeface.BOLD);
            t.setSingleLine(true);
        }
        int fill = ButtonSpec.toolbarFill(p);
        int ripple = (ButtonSpec.toolbarTextColor(p) & 0x00FFFFFF) | 0x33000000;
        // Единая геометрия капсул/кругов по всему приложению (без разнобоя квадратных и круглых кнопок)
        int radius = 999;
        v.setBackground(Ui.rippleBg(ripple, fill, radius, c));
        v.setElevation(0f);
        v.setClickable(true);
        v.setFocusable(true);
        v.setTag(ButtonSpec.TAG_TONAL);
        return v;
    }

    /** Состояние disabled: прозрачность 0.38 и снятие кликабельности. */
    public static void setEnabled(TextView v, boolean enabled) {
        if (v == null) return;
        v.setEnabled(enabled);
        v.setClickable(enabled);
        v.setFocusable(enabled);
        v.setAlpha(enabled ? 1f : ButtonSpec.DISABLED_ALPHA);
    }
}
