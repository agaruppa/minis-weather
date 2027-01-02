package com.minis.weather.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;

/**
 * Современная нижняя шторка в едином стиле Minis Launcher / Minis News (чистый Android SDK, без androidx):
 * скруглённые верхние углы 24dp, центральная полоска-ручка, жирный заголовок, воздушные строки с «✓»
 * и скруглённые кнопки подтверждения — вместо системных AlertDialog и тесных диалогов по центру.
 */
public final class MinisBottomSheet {

    private MinisBottomSheet() {
    }

    public static final class Option {
        public final String title;
        public final String subtitle;

        public Option(String title, String subtitle) {
            this.title = title;
            this.subtitle = subtitle;
        }
    }

    public interface OnChoice {
        void onSelect(int index);
    }

    /** Нижняя шторка выбора одного варианта (поддерживает заголовки и опциональные подписи). */
    public static Dialog choice(Activity activity, Palette palette, String title, String subtitle,
                                Option[] options, int selectedIndex, final OnChoice onChoice) {
        if (activity == null || activity.isFinishing() || options == null) return null;
        final Dialog dlg = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout sheet = createSheetContainer(activity, palette);

        addHeader(activity, palette, sheet, title, subtitle);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);

        int ripple = (palette.accent & 0x00FFFFFF) | 0x2A000000;
        int accentInk = palette.accentOn(palette.surface);
        int selectedFill = (palette.accent & 0x00FFFFFF) | 0x1A000000;

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            final Option opt = options[i];
            final boolean selected = (i == selectedIndex);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(activity, 52));
            row.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 12), Ui.dp(activity, 14), Ui.dp(activity, 12));
            row.setBackground(Ui.rippleBg(ripple, selected ? selectedFill : 0x00000000, 14f, activity));
            row.setClickable(true);
            row.setFocusable(true);

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);

            TextView tvTitle = Ui.text(activity, palette, 0, 16f,
                    selected ? accentInk : palette.text, selected);
            tvTitle.setText(opt.title);
            texts.addView(tvTitle);

            if (opt.subtitle != null && opt.subtitle.length() > 0) {
                TextView tvSub = Ui.text(activity, palette, 0, 13f, palette.muted, false);
                tvSub.setText(opt.subtitle);
                tvSub.setPadding(0, Ui.dp(activity, 2), 0, 0);
                texts.addView(tvSub);
            }

            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginEnd(Ui.dp(activity, 12));
            row.addView(texts, tlp);

            TextView check = Ui.text(activity, palette, 0, 17f, accentInk, true);
            check.setText(selected ? "\u2713" : "");
            check.setMinWidth(Ui.dp(activity, 22));
            check.setGravity(Gravity.CENTER);
            row.addView(check);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    safeDismiss(dlg);
                    if (onChoice != null) onChoice.onSelect(idx);
                }
            });

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.dp(activity, 2);
            list.addView(row, rlp);
        }

        scroll.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int maxH = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.62f);
        // Ограничиваем высоту только при длинных списках, короткие занимают WRAP_CONTENT
        if (options.length > 7) slp.height = maxH;
        sheet.addView(scroll, slp);

        AppFont.applyAll(sheet);
        showBottomDialog(activity, palette, dlg, sheet);
        return dlg;
    }

    /** Упрощённая перегрузка без подзаголовков опций. */
    public static Dialog choice(Activity activity, Palette palette, String title, String subtitle,
                                String[] labels, int selectedIndex, OnChoice onChoice) {
        Option[] opts = new Option[labels.length];
        for (int i = 0; i < labels.length; i++) opts[i] = new Option(labels[i], null);
        return choice(activity, palette, title, subtitle, opts, selectedIndex, onChoice);
    }

    /**
     * Компактное узкое плавающее меню (для карты: выбор слоя / скорости) —
     * карточка 232dp со скруглением 20dp со всех сторон и деликатной гранью,
     * всплывающая аккуратно над нижней панелью управления (не на всю ширину экрана).
     */
    public static Dialog choice(Activity activity, Palette palette, String title, String subtitle,
                                String[] labels, int selectedIndex, int bottomOffsetPx,
                                final OnChoice onChoice) {
        if (activity == null || activity.isFinishing() || labels == null) return null;
        final Dialog dlg = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int fill = (palette.surface & 0x00FFFFFF) | 0xF5000000;
        int border = (palette.text & 0x00FFFFFF) | 0x16000000;
        card.setBackground(Ui.round(fill, 20f, border, activity));
        card.setElevation(Ui.dp(activity, 12));
        int padH = Ui.dp(activity, 10);
        int padV = Ui.dp(activity, 10);
        card.setPadding(padH, padV, padH, padV);

        if (title != null && title.length() > 0) {
            TextView tvTitle = Ui.text(activity, palette, 0, 15.5f, palette.text, true);
            tvTitle.setText(title);
            tvTitle.setTypeface(AppFont.typeface(activity), Typeface.BOLD);
            tvTitle.setPadding(Ui.dp(activity, 8), Ui.dp(activity, 2), Ui.dp(activity, 8),
                    subtitle != null && subtitle.length() > 0 ? Ui.dp(activity, 2) : Ui.dp(activity, 6));
            card.addView(tvTitle);
        }
        if (subtitle != null && subtitle.length() > 0) {
            TextView tvSub = Ui.text(activity, palette, 0, 12f, palette.muted, false);
            tvSub.setText(subtitle);
            tvSub.setPadding(Ui.dp(activity, 8), 0, Ui.dp(activity, 8), Ui.dp(activity, 6));
            card.addView(tvSub);
        }

        int ripple = (palette.accent & 0x00FFFFFF) | 0x2A000000;
        int accentInk = palette.accentOn(palette.surface);
        int selectedFill = (palette.accent & 0x00FFFFFF) | 0x1A000000;

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            final boolean selected = (i == selectedIndex);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(activity, 44));
            row.setPadding(Ui.dp(activity, 10), Ui.dp(activity, 8), Ui.dp(activity, 10), Ui.dp(activity, 8));
            row.setBackground(Ui.rippleBg(ripple, selected ? selectedFill : 0x00000000, 12f, activity));
            row.setClickable(true);
            row.setFocusable(true);

            TextView tv = Ui.text(activity, palette, 0, 15f, selected ? accentInk : palette.text, selected);
            tv.setText(labels[i]);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginEnd(Ui.dp(activity, 8));
            row.addView(tv, tlp);

            TextView check = Ui.text(activity, palette, 0, 15f, accentInk, true);
            check.setText(selected ? "\u2713" : "");
            check.setMinWidth(Ui.dp(activity, 20));
            check.setGravity(Gravity.CENTER);
            row.addView(check);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    safeDismiss(dlg);
                    if (onChoice != null) onChoice.onSelect(idx);
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.dp(activity, 2);
            card.addView(row, rlp);
        }

        AppFont.applyAll(card);
        showFloatingDialog(activity, palette, dlg, card, bottomOffsetPx);
        return dlg;
    }

    private static void showFloatingDialog(final Activity activity, Palette palette, final Dialog dlg,
                                           final View content, int bottomOffsetPx) {
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.widget.FrameLayout overlay = new android.widget.FrameLayout(activity);
        overlay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x00000000);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeDismiss(dlg);
            }
        });
        content.setClickable(true);
        int widthPx = Math.min(Ui.dp(activity, 232),
                activity.getResources().getDisplayMetrics().widthPixels - Ui.dp(activity, 28));
        android.widget.FrameLayout.LayoutParams flp = new android.widget.FrameLayout.LayoutParams(
                widthPx, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        flp.rightMargin = Ui.dp(activity, 14);
        flp.bottomMargin = bottomOffsetPx > 0 ? bottomOffsetPx : Ui.dp(activity, 140);
        overlay.addView(content, flp);

        dlg.setContentView(overlay);
        dlg.setCanceledOnTouchOutside(true);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                    | WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setStatusBarColor(0x00000000);
            w.setNavigationBarColor(0x00000000);
            if (Build.VERSION.SDK_INT >= 29) {
                w.setStatusBarContrastEnforced(false);
                w.setNavigationBarContrastEnforced(false);
            }
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            lp.dimAmount = 0.25f;
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    lp.setFitInsetsTypes(0);
                    w.setDecorFitsSystemWindows(false);
                } catch (Throwable ignored) {
                }
            }
            w.setAttributes(lp);
            if (palette != null) Ui.applyBarIcons(w, palette);
        }
        dlg.show();
        content.setAlpha(0f);
        content.setTranslationY(Ui.dp(activity, 14));
        content.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f))
                .start();
    }

    /** Современная нижняя шторка подтверждения (вместо системного AlertDialog). */
    public static Dialog confirm(Activity activity, Palette palette, String title, String message,
                                 String cancelLabel, String confirmLabel, final Runnable onConfirm) {
        if (activity == null || activity.isFinishing()) return null;
        final Dialog dlg = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout sheet = createSheetContainer(activity, palette);

        addHeader(activity, palette, sheet, title, message);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setPadding(0, Ui.dp(activity, 14), 0, Ui.dp(activity, 4));

        TextView btnCancel = Buttons.make(activity, palette, ButtonSpec.Role.TONAL, cancelLabel,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        safeDismiss(dlg);
                    }
                });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginEnd(Ui.dp(activity, 10));
        actions.addView(btnCancel, clp);

        TextView btnOk = Buttons.make(activity, palette, ButtonSpec.Role.PRIMARY, confirmLabel,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        safeDismiss(dlg);
                        if (onConfirm != null) onConfirm.run();
                    }
                });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        actions.addView(btnOk, olp);

        sheet.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AppFont.applyAll(sheet);
        showBottomDialog(activity, palette, dlg, sheet);
        return dlg;
    }

    /** Контейнер шторки с верхним скруглением 24dp и ручкой сверху. */
    private static LinearLayout createSheetContainer(Context c, Palette p) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        float r = Ui.dp(c, 24);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(p.surface);
        bg.setCornerRadii(new float[]{r, r, r, r, 0f, 0f, 0f, 0f});
        box.setBackground(bg);
        int padH = Ui.dp(c, 16);
        box.setPadding(padH, Ui.dp(c, 10), padH, Ui.dp(c, 20));
        Ui.applyInsets(box, Ui.EDGE_BOTTOM);

        // Центральная ручка (drag handle pill 36x4dp), как в Minis Launcher / Minis News
        View handle = new View(c);
        int handleColor = (p.muted & 0x00FFFFFF) | 0x66000000;
        handle.setBackground(Ui.round(handleColor, 99f, c));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Ui.dp(c, 14);
        box.addView(handle, hlp);
        return box;
    }

    private static void addHeader(Context c, Palette p, LinearLayout sheet, String title, String subtitle) {
        if (title != null && title.length() > 0) {
            TextView tvTitle = Ui.text(c, p, 0, 19f, p.text, true);
            tvTitle.setText(title);
            tvTitle.setTypeface(AppFont.typeface(c), Typeface.BOLD);
            tvTitle.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6),
                    subtitle != null && subtitle.length() > 0 ? Ui.dp(c, 4) : Ui.dp(c, 10));
            sheet.addView(tvTitle);
        }
        if (subtitle != null && subtitle.length() > 0) {
            TextView tvSub = Ui.text(c, p, 0, 13.5f, p.muted, false);
            tvSub.setText(subtitle);
            tvSub.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), Ui.dp(c, 10));
            sheet.addView(tvSub);
        }
    }

    private static void showBottomDialog(final Activity activity, Palette palette, final Dialog dlg, final View content) {
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        // Полноэкранный контейнер-обёртка: фон шторки доходит до самого нижнего края экрана
        // (без щели над жестовой полосой), а тап по затемнённой области сверху закрывает шторку.
        android.widget.FrameLayout overlay = new android.widget.FrameLayout(activity);
        overlay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x00000000);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeDismiss(dlg);
            }
        });
        content.setClickable(true);
        android.widget.FrameLayout.LayoutParams slp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        overlay.addView(content, slp);

        dlg.setContentView(overlay);
        dlg.setCanceledOnTouchOutside(true);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                    | WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setStatusBarColor(0x00000000);
            w.setNavigationBarColor(0x00000000);
            if (Build.VERSION.SDK_INT >= 29) {
                w.setStatusBarContrastEnforced(false);
                w.setNavigationBarContrastEnforced(false);
            }
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            lp.dimAmount = 0.48f;
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    lp.setFitInsetsTypes(0);
                    w.setDecorFitsSystemWindows(false);
                } catch (Throwable ignored) {
                }
            }
            w.setAttributes(lp);
            if (palette != null) Ui.applyBarIcons(w, palette);
        }
        dlg.show();
        // Плавный выезд шторки снизу вверх от самого края экрана
        content.setTranslationY(Ui.dp(activity, 240));
        content.animate()
                .translationY(0f)
                .setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f))
                .start();
    }

    private static void safeDismiss(Dialog dlg) {
        if (dlg == null) return;
        try {
            dlg.dismiss();
        } catch (RuntimeException ignored) {
        }
    }
}
