package com.minis.weather.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.minis.weather.theme.Palette;

/** Мелкие помощники UI: dp, карточки, заголовки, применение палитры. */
public final class Ui {

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static float sp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                c.getResources().getDisplayMetrics());
    }

    public static float fontScale(Context c) {
        if (c == null || c.getResources() == null) return 1f;
        float fs = c.getResources().getConfiguration().fontScale;
        return fs > 0f ? fs : 1f;
    }

    public static GradientDrawable round(int color, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable round(int color, float radiusDp, int strokeColor, Context c) {
        GradientDrawable g = round(color, radiusDp, c);
        g.setStroke(dp(c, 1), strokeColor);
        return g;
    }

    /**
     * Единая настройка окна для всех экранов (DESIGN.md 4.9):
     *  - фон окна и системных полос — p.bg;
     *  - иконки статус-бара и навигационной полосы — по яркости p.bg (тёмная/светлая тема);
     *  - отступы под системные панели (edge-to-edge, targetSdk 35): сверху status bar +
     *    display cutout, снизу navigation bar (жестовая полоса), по бокам — вырез в ландшафте.
     *    Клавиатура (IME) не учитывается: экраны не должны прыгать при вводе.
     */
    /** Минимальная зона нажатия по гайдлайнам Material — 48dp. */
    public static final int TOUCH_DP = 48;

    // ------------------------------------------------ 1.0.9: покраска разметки палитрой
    /**
     * Роли view в разметке (android:tag). В XML не осталось ни одного статического цвета:
     * экран целиком красится кодом из палитры (иначе в тёмной теме разметка брала
     * системные светлые @color/surface и текст становился белым на белом).
     */
    public static final String TAG_PAGE = "mw_page";
    public static final String TAG_CARD = "mw_card";
    public static final String TAG_TABBAR = "mw_tabbar";
    public static final String TAG_PREVIEW = "mw_preview";
    public static final String TAG_PANEL = "mw_panel";
    public static final String TAG_TITLE = "mw_title";
    public static final String TAG_SECTION = "mw_section";
    public static final String TAG_LABEL = "mw_label";
    /** 1.0.9: старый тег кнопки — алиас TONAL (см. ButtonSpec.roleOfTag). */
    public static final String TAG_BUTTON = "mw_button";
    /** 1.0.12: теги ролей единой системы кнопок. */
    public static final String TAG_BTN_PRIMARY = ButtonSpec.TAG_PRIMARY;
    public static final String TAG_BTN_TONAL = ButtonSpec.TAG_TONAL;
    public static final String TAG_BTN_TEXT = ButtonSpec.TAG_TEXT;
    public static final String TAG_INPUT = "mw_input";
    public static final String TAG_TAB = "mw_tab";

    /**
     * Красит дерево view цветами палитры (1.0.9): фон страницы — p.bg, карточки и
     * панель вкладок — p.surface, превью и панели — p.surfaceVariant, заголовки — p.text,
     * подписи — p.muted, заголовки секций и кнопки — p.accent, поля ввода — p.text на
     * p.surfaceVariant. Вызывается после setContentView на каждом экране.
     */
    public static void tint(View root, Palette p) {
        if (root == null || p == null) return;
        Context c = root.getContext();
        Object o = root.getTag();
        String tag = o == null ? "" : String.valueOf(o);
        if (TAG_PAGE.equals(tag)) {
            root.setBackgroundColor(p.bg);
        } else if (TAG_CARD.equals(tag)) {
            root.setBackground(round(p.surface, 20f, c));
        } else if (TAG_TABBAR.equals(tag)) {
            // Единый стиль Minis News: плавающая капсула-пилюля с тонкой рамкой
            root.setBackground(floatingCapsule(p, c));
        } else if (TAG_PREVIEW.equals(tag)) {
            root.setBackground(round(p.surfaceVariant, 20f, c));
        } else if (TAG_PANEL.equals(tag)) {
            root.setBackgroundColor(p.surfaceVariant);
        }
        if (root instanceof android.widget.EditText || TAG_INPUT.equals(tag)) {
            if (root instanceof TextView) {
                ((TextView) root).setTextColor(p.text);
                ((TextView) root).setHintTextColor(p.muted);
            }
            root.setBackground(round(p.surfaceVariant, Radii.SMALL_DP, p.divider, c));
        } else if (root instanceof TextView) {
            TextView tv = (TextView) root;
            if (TAG_SECTION.equals(tag)) {
                // 1.0.11: акцент как текст — с порогом контраста 3.0 к фону страницы
                tv.setTextColor(p.accentOn(p.bg));
            } else if (TAG_LABEL.equals(tag)) {
                tv.setTextColor(p.muted);
            } else if (ButtonSpec.roleOfTag(tag) != null) {
                // 1.0.12: единая система кнопок (mw_btn_primary / mw_btn_tonal / mw_btn_text,
                // старый mw_button = алиас TONAL): кегль, зона 48dp, цвет, радиус и рябь по роли
                Buttons.apply(tv, p, ButtonSpec.roleOfTag(tag));
            } else if (!TAG_TAB.equals(tag)) {
                // вкладки красят себя сами (styleTabs), чтобы не сбить активную
                tv.setTextColor(p.text);
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) tint(g.getChildAt(i), p);
        }
    }

    /** Фон вкладки плавающей капсулы: активная — мягкая пилюля p.surfaceVariant, неактивная — прозрачная. */
    public static android.graphics.drawable.RippleDrawable tabBg(Palette p, boolean active, Context c) {
        int ripple = (p.accent & 0x00FFFFFF) | 0x2A000000;
        return rippleBg(ripple, active ? p.surfaceVariant : 0x00000000, 999f, c);
    }

    /** Плавающая тёмная/светлая капсула навигации (единый стиль Minis: мягкая подложка + деликатная грань). */
    public static GradientDrawable floatingCapsule(Palette p, Context c) {
        int fill = (p.surface & 0x00FFFFFF) | 0xF2000000;
        int border = (p.text & 0x00FFFFFF) | 0x14000000;
        return round(fill, 999f, border, c);
    }

    /** Круглая плашка под иконку категории настроек (40dp, как в Minis Launcher / Minis News). */
    public static GradientDrawable circleBadge(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /**
     * Оформляет кнопку «Назад» в шапке по образцу Minis Launcher / Minis News:
     * прозрачная круглая кнопка 48×48dp с векторной стрелкой «←» цвета p.text и мягкой рябью.
     */
    public static void styleBackButton(View v, Palette p) {
        if (v == null || p == null) return;
        Context c = v.getContext();
        int ripple = (p.text & 0x00FFFFFF) | 0x26000000;
        v.setBackground(rippleBg(ripple, 0x00000000, 999f, c));
        v.setMinimumWidth(dp(c, TOUCH_DP));
        v.setMinimumHeight(dp(c, TOUCH_DP));
        v.setPadding(0, 0, 0, 0);
        v.setClickable(true);
        v.setFocusable(true);
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setText("");
            tv.setGravity(Gravity.CENTER);
            int iconPx = dp(c, 22);
            android.graphics.drawable.Drawable ic = c.getResources().getDrawable(
                    com.minis.weather.R.drawable.ic_arrow_back, c.getTheme()).mutate();
            ic.setColorFilter(p.text, android.graphics.PorterDuff.Mode.SRC_IN);
            ic.setBounds(0, 0, iconPx, iconPx);
            tv.setCompoundDrawables(null, null, null, null);
            int inset = Math.max(0, (dp(c, TOUCH_DP) - iconPx) / 2);
            tv.setPadding(inset, 0, inset, 0);
            tv.setCompoundDrawables(ic, null, null, null);
        }
    }

    /**
     * 1.0.21 (ревизия №4): плоская панель во всю ширину — заливка цветом панели и
     * тонкий разделитель 1dp сверху, без скруглений и полей (таб-бар главной).
     */
    public static android.graphics.drawable.LayerDrawable flatPanel(int color, int divider, Context c) {
        GradientDrawable line = new GradientDrawable();
        line.setShape(GradientDrawable.RECTANGLE);
        line.setColor(divider);
        GradientDrawable body = new GradientDrawable();
        body.setShape(GradientDrawable.RECTANGLE);
        body.setColor(color);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{line, body});
        ld.setLayerInset(1, 0, dp(c, 1), 0, 0);
        return ld;
    }

    /** 1.0.21: размер из dimens.xml в пикселях (dp/sp — как записано в ресурсе). */
    public static int dimPx(Context c, int dimenRes) {
        return c.getResources().getDimensionPixelSize(dimenRes);
    }

    /** 1.0.21: кегль из dimens.xml (sp-ресурс) — токен вместо литерала в коде. */
    public static void setTextPx(TextView t, Context c, int dimenRes) {
        if (t == null) return;
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                c.getResources().getDimension(dimenRes));
    }

    /**
     * Фон кликабельного элемента: содержимое (заливка/обводка) + рябь по маске.
     * Одна и та же форма у содержимого и маски — рябь не вылезает за скругление.
     */
    public static android.graphics.drawable.RippleDrawable rippleBg(int rippleColor, int contentColor,
                                                                    float radiusDp, Context c) {
        GradientDrawable content = round(contentColor, radiusDp, c);
        GradientDrawable mask = round(0xFFFFFFFF, radiusDp, c);
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(rippleColor), content, mask);
    }

    /**
     * Делает view полноценной кнопкой: сам принимает тап (clickable/focusable),
     * зона нажатия — вся видимая плашка, но не меньше 48dp по высоте и ширине.
     */
    public static <T extends TextView> T touch(T v, Palette p, int bgContentColor, float radiusDp) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setMinHeight(dp(v.getContext(), TOUCH_DP));
        v.setMinWidth(dp(v.getContext(), TOUCH_DP));
        v.setGravity(Gravity.CENTER);
        int ripple = (p.accent & 0x00FFFFFF) | 0x33000000;
        v.setBackground(rippleBg(ripple, bgContentColor, radiusDp, v.getContext()));
        return v;
    }

    /**
     * 1.0.10: полярность окна ДО отрисовки — вызывается в каждой Activity перед setContentView.
     * Тема (values/styles.xml) больше не содержит статических цветов, иначе при тёмной
     * полярности и светлой системе на старте вспыхивало светлое окно. Здесь же ставим фон
     * окна, цвета системных полос и иконки полос — всё из палитры, до первого кадра.
     */
    public static void applyWindowTheme(Activity a, Palette p) {
        if (a == null || p == null) return;
        try {
            Window w = a.getWindow();
            if (w == null) return;
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(p.bg));
            w.setStatusBarColor(p.bg);
            w.setNavigationBarColor(p.bg);
            if (Build.VERSION.SDK_INT >= 29) {
                w.setStatusBarContrastEnforced(false);
                w.setNavigationBarContrastEnforced(false);
            }
            applyBarIcons(w, p);
        } catch (Throwable ignored) {
        }
    }

    public static void applyWindow(Activity a, Palette p) {
        Window w = a.getWindow();
        View decor = w.getDecorView();
        decor.setBackgroundColor(p.bg);
        w.setStatusBarColor(p.bg);
        w.setNavigationBarColor(p.bg);
        if (Build.VERSION.SDK_INT >= 29) {
            // без полупрозрачной «шторки» контраста поверх нашего фона
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        applyBarIcons(w, p);
        // 1.0.17: сперва включаем настоящий edge-to-edge, потом вешаем слушатель.
        // Без setDecorFitsSystemWindows(false) DecorView сам съедает инсеты, слушатель
        // получает нули, и получается «кнопки наезжают на жестовую полосу».
        edgeToEdge(a);
        View content = a.findViewById(android.R.id.content);
        // 1.0.21 (ревизия №3): контейнер получает только боковые инсеты. Верх и низ
        // раздают сами экраны по образцу MapActivity: шапка — EDGE_TOP, нижняя панель
        // (таб-бар/список) — EDGE_BOTTOM, иначе под панелью оставалась полоса p.bg.
        applyInsets(content != null ? content : decor, EDGE_SIDES);
        applyFullscreen(a, new com.minis.weather.data.Store(a).fullscreen());
    }

    /**
     * Полноэкранный режим в стиле Minis News: скрывает статус-бар и панель навигации
     * (BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE на API 30+, IMMERSIVE_STICKY на API < 30).
     */
    public static void applyFullscreen(Activity a, boolean enabled) {
        if (a == null) return;
        try {
            Window w = a.getWindow();
            if (w == null) return;
            if (Build.VERSION.SDK_INT >= 28) {
                android.view.WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode = enabled
                        ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
                w.setAttributes(lp);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                Fullscreen30.set(w, enabled);
                return;
            }
            View d = w.getDecorView();
            int flags = d.getSystemUiVisibility();
            int fsMask = View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            if (enabled) {
                flags |= fsMask;
            } else {
                flags &= ~fsMask;
            }
            d.setSystemUiVisibility(flags);
        } catch (Throwable ignored) {
        }
    }

    /** Маска краёв для {@link #applyInsets(View, int)}. */
    public static final int EDGE_TOP = 1;
    public static final int EDGE_BOTTOM = 2;
    public static final int EDGE_SIDES = 4;
    public static final int EDGE_ALL = EDGE_TOP | EDGE_BOTTOM | EDGE_SIDES;

    /** 1.0.17: окно реально edge-to-edge (API 30+ — setDecorFitsSystemWindows(false)). */
    public static void edgeToEdge(Activity a) {
        if (a == null) return;
        try {
            Window w = a.getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                Edge30.set(w);
                return;
            }
            View d = w.getDecorView();
            d.setSystemUiVisibility(d.getSystemUiVisibility()
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } catch (Throwable ignored) {
        }
    }

    /** Иконки системных полос: тёмные на светлом фоне и светлые на тёмном. */
    public static void applyBarIcons(Window w, Palette p) {
        boolean light = !p.dark;
        if (Build.VERSION.SDK_INT >= 30) {
            BarIcons30.set(w, light);
            return;
        }
        View decor = w.getDecorView();
        int f = decor.getSystemUiVisibility();
        f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if (light) {
            f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(f);
    }

    /**
     * Отступы под системные панели. API 30+: WindowInsets.Type.systemBars() + displayCutout();
     * API 26–29: устаревшие getSystemWindowInsetTop/Bottom/Left/Right (работают и не падают).
     * Возвращаем insets дальше без consume — вложенные view их не обрабатывают.
     */
    /**
     * 1.0.17: отступы под системные панели на КОНКРЕТНОМ view (шапка — EDGE_TOP,
     * нижняя панель — EDGE_BOTTOM, контейнер — EDGE_SIDES). Базовый padding вьюхи
     * сохраняется (раньше он затирался нулями/инсетами), insets возвращаются дальше
     * без consume — дети их не теряют. Вызывать ПОСЛЕ setContentView; при динамическом
     * добавлении вьюхи — ещё раз (внутри есть requestApplyInsets).
     */
    public static void applyInsets(final View v, final int edges) {
        if (v == null) return;
        int[] saved = BASE_PAD.get(v);
        if (saved == null) {
            saved = new int[]{v.getPaddingLeft(), v.getPaddingTop(),
                    v.getPaddingRight(), v.getPaddingBottom()};
            BASE_PAD.put(v, saved);
        }
        final int[] base = saved;
        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                int l, t, r, b;
                boolean fs = false;
                try {
                    fs = new com.minis.weather.data.Store(view.getContext()).fullscreen();
                } catch (Throwable ignored) {
                }
                if (Build.VERSION.SDK_INT >= 30) {
                    int[] e = fs ? Insets30.edgesFullscreen(insets) : Insets30.edges(insets);
                    l = e[0];
                    t = e[1];
                    r = e[2];
                    b = e[3];
                } else {
                    l = insets.getSystemWindowInsetLeft();
                    t = fs ? 0 : insets.getSystemWindowInsetTop();
                    r = insets.getSystemWindowInsetRight();
                    b = fs ? 0 : insets.getSystemWindowInsetBottom();
                }
                int nl = base[0] + ((edges & EDGE_SIDES) != 0 ? l : 0);
                int nt = base[1] + ((edges & EDGE_TOP) != 0 ? t : 0);
                int nr = base[2] + ((edges & EDGE_SIDES) != 0 ? r : 0);
                int nb = base[3] + ((edges & EDGE_BOTTOM) != 0 ? b : 0);
                if (view.getPaddingLeft() != nl || view.getPaddingTop() != nt
                        || view.getPaddingRight() != nr || view.getPaddingBottom() != nb) {
                    view.setPadding(nl, nt, nr, nb);
                }
                return insets;
            }
        });
        v.requestApplyInsets();
    }

    /** Совместимость: старый вызов без маски — все края. */
    public static void applyInsets(final View root) {
        applyInsets(root, EDGE_ALL);
    }

    private static final java.util.WeakHashMap<View, int[]> BASE_PAD =
            new java.util.WeakHashMap<View, int[]>();

    /**
     * API 30+ вынесен в отдельный класс: на Android 8–10 ссылки на WindowInsetsController,
     * WindowInsets.Type и Insets не должны даже верифицироваться.
     */
    private static final class BarIcons30 {
        static void set(Window w, boolean light) {
            WindowInsetsController c = w.getInsetsController();
            if (c == null) return;
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(light ? mask : 0, mask);
        }
    }

    private static final class Edge30 {
        static void set(Window w) {
            w.setDecorFitsSystemWindows(false);
        }
    }

    private static final class Fullscreen30 {
        static void set(Window w, boolean enabled) {
            WindowInsetsController c = w.getInsetsController();
            if (c == null) return;
            if (enabled) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            } else {
                c.show(WindowInsets.Type.systemBars());
            }
        }
    }

    private static final class Insets30 {
        /** left/right — systemBars()|displayCutout(), top — statusBars()|displayCutout(),
         *  bottom — systemBars()|displayCutout() (жестовая полоса/3 кнопки). */
        static int[] edges(WindowInsets insets) {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets top = insets.getInsets(
                    WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
            return new int[]{bars.left, top.top, bars.right, bars.bottom};
        }

        /** В полноэкранном режиме системные бары скрыты — не держим пустую полосу сверху/снизу. */
        static int[] edgesFullscreen(WindowInsets insets) {
            Insets cutout = insets.getInsets(WindowInsets.Type.displayCutout());
            return new int[]{cutout.left, 0, cutout.right, 0};
        }
    }

    public static LinearLayout card(Context c, Palette p) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(p.surface, 20f, c));
        int pad = dp(c, 16);
        l.setPadding(pad, pad, pad, pad);
        return l;
    }

    public static TextView text(Context c, Palette p, int resId, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        if (resId != 0) t.setText(resId);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(com.minis.weather.theme.AppFont.typeface(c), bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setIncludeFontPadding(false);
        return t;
    }

    /**
     * 1.0.21 (ревизия №9/10): ОДИН заголовок секции на всё приложение — кегль из
     * dimens (section_title_sp), цвет accentOn(bg), без ALL CAPS. Иконка — по желанию
     * (24dp, цвет тот же), тогда заголовок становится строкой «иконка + текст».
     */
    public static TextView sectionTitle(Context c, Palette p, int resId) {
        return sectionTitle(c, p, resId, 0);
    }

    public static TextView sectionTitle(Context c, Palette p, int resId, int iconRes) {
        TextView t = text(c, p, resId, 13f, p.accentOn(p.bg), true);
        setTextPx(t, c, com.minis.weather.R.dimen.section_title_sp);
        t.setAllCaps(false);
        t.setTag(TAG_SECTION);
        if (iconRes == 0) {
            t.setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 6));
            return t;
        }
        // заголовок с иконкой: сам TextView — строка, иконка слева через compound drawable
        int side = dimPx(c, com.minis.weather.R.dimen.section_icon);
        android.graphics.drawable.Drawable d = c.getResources().getDrawable(iconRes, c.getTheme());
        d = d.mutate();
        d.setColorFilter(p.accentOn(p.bg), android.graphics.PorterDuff.Mode.SRC_IN);
        d.setBounds(0, 0, side, side);
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(c, 8));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(c, 4), dp(c, 12), dp(c, 4), dp(c, 8));
        return t;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpMargins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    public static View spacer(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, hDp)));
        return v;
    }

    /**
     * 1.0.12: делегат единой системы кнопок — кнопка роли TONAL (сигнатура сохранена,
     * вызовы в SettingsActivity не меняются).
     */
    public static TextView button(Context c, Palette p, int resId, View.OnClickListener l) {
        return Buttons.make(c, p, ButtonSpec.Role.TONAL, resId, l);
    }
}
