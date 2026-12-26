package com.minis.weather.ui;

import com.minis.weather.theme.Palette;

/**
 * 1.0.12: единая система кнопок (Material 3, три роли). Чистая Java — без платформенных классов,
 * поэтому проверяется настоящими ассертами в SelfTest (секция 30).
 *
 * Токены одни на всё приложение: высота 48dp (= Ui.TOUCH_DP), «stadium» радиус 24dp
 * (= H/2), горизонтальный padding текста 20dp, кегль 14sp, прозрачность disabled 0.38.
 */
public final class ButtonSpec {

    private ButtonSpec() {
    }

    public static final int H_DP = 48, PILL_RADIUS_DP = 24, ROW_RADIUS_DP = 12,
            PAD_H_DP = 16, ICON_BTN_DP = 48;
    public static final float TEXT_SP = 14f, DISABLED_ALPHA = 0.38f;

    /**
     * 1.0.20: плоская кнопка тулбара/шапки (ТЗ 1: высота 40–44dp, зазор 8dp,
     * скругление 10–12dp, глиф 24sp, без обводки и без elevation).
     * Те же значения продублированы токенами в res/values/dimens.xml
     * (toolbar_btn_height / toolbar_btn_gap / toolbar_btn_radius) — там их берёт разметка.
     */
    public static final int TOOLBAR_H_DP = 44, TOOLBAR_GAP_DP = 8, TOOLBAR_RADIUS_DP = 12,
            TOOLBAR_ICON_DP = 44;
    public static final float TOOLBAR_GLYPH_SP = 24f;

    /**
     * 1.0.20: заливка плоской кнопки тулбара — поверхность чуть светлее панели
     * (панель = surfaceVariant): в тёмной теме подмешиваем белый, в светлой — surface.
     */
    public static int toolbarFill(Palette p) {
        int toward = p.dark ? 0xFFFFFFFF : p.surface;
        return com.minis.weather.theme.Contrast.blend(p.surfaceVariant, toward, p.dark ? 0.10f : 0.65f);
    }

    /** Текст/глиф плоской кнопки тулбара — с порогом контраста 3.0 к её заливке. */
    public static int toolbarTextColor(Palette p) {
        return p.accentOn(toolbarFill(p));
    }

    /** Роль кнопки: PRIMARY (filled), TONAL (filled tonal), TEXT (text button). */
    public enum Role {PRIMARY, TONAL, TEXT}

    public static final String TAG_PRIMARY = "mw_btn_primary";
    public static final String TAG_TONAL = "mw_btn_tonal";
    public static final String TAG_TEXT = "mw_btn_text";
    /** 1.0.9: старый тег кнопки; остаётся алиасом TONAL (мягкая миграция разметок). */
    public static final String TAG_LEGACY = "mw_button";

    /** Цвет заливки (контента) кнопки: PRIMARY — accent, TONAL — surfaceVariant, TEXT — прозрачный. */
    public static int contentColor(Palette p, Role r) {
        if (r == Role.PRIMARY) return p.accent;
        if (r == Role.TONAL) return p.surfaceVariant;
        return 0;
    }

    /** Цвет текста кнопки: по роли и с порогом контраста 3.0 (accentOn). */
    public static int textColor(Palette p, Role r) {
        if (r == Role.PRIMARY) return p.onAccent;
        if (r == Role.TONAL) return p.accentOn(p.surfaceVariant);
        return p.accentOn(p.bg);
    }

    /**
     * 1.0.13: радиус скругления — один на все роли, из настройки «Скругление кнопок»
     * (Radii.buttonDp(), по умолчанию 24dp = «stadium»). Константы PILL_RADIUS_DP /
     * ROW_RADIUS_DP оставлены как исторические токены-значения по умолчанию.
     */
    public static int radiusDp(Role r) {
        return Radii.buttonDp();
    }

    /** Тег разметки для роли (обратимо к {@link #roleOfTag(String)}). */
    public static String tagOf(Role r) {
        if (r == Role.PRIMARY) return TAG_PRIMARY;
        if (r == Role.TONAL) return TAG_TONAL;
        return TAG_TEXT;
    }

    /** Роль по тегу разметки; null — это не кнопка. mw_button → TONAL (алиас). */
    public static Role roleOfTag(String tag) {
        if (tag == null) return null;
        if (TAG_PRIMARY.equals(tag)) return Role.PRIMARY;
        if (TAG_TONAL.equals(tag) || TAG_LEGACY.equals(tag)) return Role.TONAL;
        if (TAG_TEXT.equals(tag)) return Role.TEXT;
        return null;
    }
}
