package com.minis.weather;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.data.Store;
import com.minis.weather.notify.RainNotifier;
import com.minis.weather.notify.Schedule;
import com.minis.weather.roof.RoofWindow;
import com.minis.weather.theme.AlertColors;
import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.FontRules;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.theme.ThemeRules;
import com.minis.weather.ui.ButtonSpec;
import com.minis.weather.ui.Buttons;
import com.minis.weather.ui.M3Slider;
import com.minis.weather.ui.M3Switch;
import com.minis.weather.ui.MinisBottomSheet;
import com.minis.weather.ui.Radii;
import com.minis.weather.ui.Ui;
import com.minis.weather.widget.WidgetIcon;
import com.minis.weather.radar.RadarFilter;
import com.minis.weather.widget.WidgetIconDraw;
import com.minis.weather.widget.WidgetRender;
import com.minis.weather.widget.WidgetUpdater;

/**
 * Настройки в едином стиле Minis Launcher и Minis News:
 * 2-уровневая навигация — главный список категорий с круглыми иконками 40dp
 * и воздушные экраны разделов с нижними шторками выбора (MinisBottomSheet).
 */
public class SettingsActivity extends Activity {

    public static final String EXTRA_WIDGET = "widget";
    public static final String EXTRA_ROOF = "roof";
    private static final String STATE_CATEGORY = "cur_category";

    private static final int CAT_MENU = 0;
    private static final int CAT_HOME = 1;
    private static final int CAT_WIDGET = 2;
    private static final int CAT_MAP = 3;
    private static final int CAT_ROOF = 4;
    private static final int CAT_THEME = 5;
    private static final int CAT_NETWORK = 6;
    private static final int CAT_ABOUT = 7;
    private static final int CAT_NOTIFY = 8;

    private Store store;
    private Palette palette;
    private LinearLayout root;
    private ScrollView scroll;
    private TextView headerTitle;
    /** Текущий открытый раздел (0 = главное меню категорий). */
    private int curCategory = CAT_MENU;

    /** Контейнер живого превью виджета (FrameLayout из activity_settings.xml). */
    private FrameLayout previewBox;
    /** Строка виджета внутри превью — как R.id.line в widget_weather.xml. */
    private LinearLayout previewRow;
    private TextView previewLine;
    private ImageView previewCond;
    private TextView previewAlert;
    private FrameLayout previewIconBox;
    /** Контейнер текущего раздела настроек. */
    private LinearLayout curCard;
    /** Строка с рябью без своей заливки — фон даёт экран. */
    private static final int ROW_FILL_NONE = 0;

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(AppFont.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        palette = ThemeManager.resolve(this, store);
        Ui.applyWindowTheme(this, palette);
        setContentView(R.layout.activity_settings);
        Ui.applyWindow(this, palette);
        Ui.tint(findViewById(android.R.id.content), palette);

        View header = findViewById(R.id.settingsHeader);
        if (header != null) Ui.applyInsets(header, Ui.EDGE_TOP);
        scroll = findViewById(R.id.scroll);
        Ui.applyInsets(scroll, Ui.EDGE_BOTTOM);

        headerTitle = findViewById(R.id.settingsTitle);
        if (headerTitle != null) {
            headerTitle.setTextSize(22f);
            headerTitle.setTypeface(AppFont.typeface(this), Typeface.BOLD);
        }

        View backBtn = findViewById(R.id.backButton);
        Ui.styleBackButton(backBtn, palette);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                navigateBack();
            }
        });

        root = findViewById(R.id.sections);
        if (root == null) root = new LinearLayout(this);
        previewBox = findViewById(R.id.previewBox);

        if (b != null) {
            curCategory = b.getInt(STATE_CATEGORY, CAT_MENU);
        } else if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_WIDGET, false)) {
            curCategory = CAT_WIDGET;
        } else if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_ROOF, false)) {
            curCategory = CAT_ROOF;
        }
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.applyFullscreen(this, store.fullscreen());
        // Обновляем подписи (например, после возврата из выбора города или системных настроек уведомлений)
        if (curCategory == CAT_MENU || curCategory == CAT_HOME || curCategory == CAT_NOTIFY) {
            build();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && store != null) {
            Ui.applyFullscreen(this, store.fullscreen());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_CATEGORY, curCategory);
    }

    @Override
    public void onBackPressed() {
        navigateBack();
    }

    private void navigateBack() {
        if (curCategory != CAT_MENU) {
            openCategory(CAT_MENU);
        } else {
            finish();
        }
    }

    private void openCategory(int cat) {
        curCategory = cat;
        build();
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0";
        }
    }

    private void build() {
        detachPreviewCard();
        root.removeAllViews();
        curCard = null;
        if (curCategory == CAT_MENU) {
            if (headerTitle != null) headerTitle.setText(R.string.settings_title);
            buildCategoryMenu();
        } else {
            if (headerTitle != null) headerTitle.setText(categoryTitleRes(curCategory));
            curCard = root;
            if (curCategory == CAT_HOME) {
                buildUnits();
                buildCities();
            } else if (curCategory == CAT_WIDGET) {
                movePreviewIntoWidgetSection();
                buildWidget();
                refreshPreview();
            } else if (curCategory == CAT_MAP) {
                buildRadar();
            } else if (curCategory == CAT_ROOF) {
                buildRoof();
            } else if (curCategory == CAT_NOTIFY) {
                buildRain();
            } else if (curCategory == CAT_THEME) {
                buildTheme();
            } else if (curCategory == CAT_NETWORK) {
                buildRefresh();
                addSectionDivider(root, R.string.diag_title);
                buildDiagnostics();
            } else if (curCategory == CAT_ABOUT) {
                buildAbout();
            }
        }
        AppFont.applyAll(root);
    }

    private int categoryTitleRes(int cat) {
        if (cat == CAT_HOME) return R.string.sec_home;
        if (cat == CAT_WIDGET) return R.string.sec_widget;
        if (cat == CAT_MAP) return R.string.sec_map;
        if (cat == CAT_ROOF) return R.string.sec_roof;
        if (cat == CAT_NOTIFY) return R.string.sec_notify;
        if (cat == CAT_THEME) return R.string.sec_theme;
        if (cat == CAT_NETWORK) return R.string.sec_network;
        if (cat == CAT_ABOUT) return R.string.sec_about;
        return R.string.settings_title;
    }

    /** Уровень 1: меню категорий в стиле Minis Launcher / Minis News (круги 40dp, иконки 20dp, шеврон). */
    private void buildCategoryMenu() {
        Models.City active = store.activeCity();
        String homeSub = unitsLabel(store.units()) + (active != null ? " · " + active.name : "");
        addCategoryRow(R.drawable.ic_sec_home, R.string.sec_home, homeSub, CAT_HOME);
        addCategoryRow(R.drawable.ic_sec_widget, R.string.sec_widget, getString(R.string.cat_widget_sub), CAT_WIDGET);
        addCategoryRow(R.drawable.ic_sec_map, R.string.sec_map, getString(R.string.cat_map_sub), CAT_MAP);
        addCategoryRow(R.drawable.ic_sec_roof, R.string.sec_roof, getString(R.string.cat_roof_sub), CAT_ROOF);
        String notifySub;
        if (store.rainEnabled()) {
            notifySub = RainNotifier.canNotify(this)
                    ? getString(R.string.cat_notify_on_fmt, Fmt.precip(store.rainThreshold(), store.units()))
                    : getString(R.string.rain_grant);
        } else {
            notifySub = getString(R.string.cat_notify_sub);
        }
        addCategoryRow(R.drawable.ic_sec_notify, R.string.sec_notify, notifySub, CAT_NOTIFY);
        addCategoryRow(R.drawable.ic_sec_theme, R.string.sec_theme, getString(R.string.cat_theme_sub), CAT_THEME);
        addCategoryRow(R.drawable.ic_sec_network, R.string.sec_network,
                getString(R.string.refresh_fmt, store.refreshMinutes()) + " · " + getString(R.string.diag_title),
                CAT_NETWORK);
        addCategoryRow(R.drawable.ic_sec_about, R.string.sec_about,
                getString(R.string.cat_about_sub, version()), CAT_ABOUT);
    }

    private void addCategoryRow(int iconRes, int titleRes, String subtitle, final int targetCat) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 68));
        row.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12));
        int rippleInk = (palette.accent & 0x00FFFFFF) | 0x24000000;
        row.setBackground(Ui.rippleBg(rippleInk, ROW_FILL_NONE, 14f, this));
        row.setClickable(true);
        row.setFocusable(true);

        // Круглый контейнер 40dp с иконкой 20dp — 1-в-1 как SettingsCategoryRow в Minis Launcher
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.circleBadge(palette.surfaceVariant));
        ImageView ic = new ImageView(this);
        ic.setImageResource(iconRes);
        ic.setColorFilter(palette.text, PorterDuff.Mode.SRC_IN);
        int iconPx = Ui.dp(this, 20);
        badge.addView(ic, new FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER));
        int badgePx = Ui.dp(this, 40);
        row.addView(badge, Ui.lpMargins(badgePx, badgePx, 0, 0, Ui.dp(this, 16), 0));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, palette, titleRes, 16f, palette.text, false);
        t.setTypeface(AppFont.typeface(this), Typeface.BOLD);
        texts.addView(t);
        if (subtitle != null && subtitle.length() > 0) {
            TextView sub = Ui.text(this, palette, 0, 14f, palette.muted, false);
            sub.setText(subtitle);
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setPadding(0, Ui.dp(this, 2), 0, 0);
            texts.addView(sub);
        }
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginEnd(Ui.dp(this, 12));
        row.addView(texts, tlp);

        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setColorFilter((palette.muted & 0x00FFFFFF) | 0x99000000, PorterDuff.Mode.SRC_IN);
        int chevPx = Ui.dp(this, 20);
        row.addView(chev, new LinearLayout.LayoutParams(chevPx, chevPx));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCategory(targetCat);
            }
        });
        root.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Воздушный заголовок подраздела (как SectionHeader в Minis Launcher / Minis News). */
    private void addSectionDivider(LinearLayout parent, int titleRes) {
        TextView h = Ui.text(this, palette, titleRes, 13f, palette.muted, true);
        h.setPadding(Ui.dp(this, 4), Ui.dp(this, 18), Ui.dp(this, 4), Ui.dp(this, 6));
        parent.addView(h);
    }

    // ------------------------------------------------------------ helpers

    /**
     * 1.0.17: строка настроек «заголовок + подпись-значение» с ПРЯМЫМИ ссылками на TextView.
     * Раньше подпись искали через getChildAt(1) и кастовали в TextView — в 1.0.16 это уронило
     * приложение (ClassCastException: FrameLayout cannot be cast to TextView) на слайдере
     * интервала обновления. Теперь ни индексов, ни кастов.
     */
    private static final class Row {
        LinearLayout view;
        TextView title;
        TextView subtitle;
        ImageView icon;
        /** Правый столбец строки — РОВНО один контрол (Switch / значение / шеврон). */
        LinearLayout control;
    }

    private static final String TAG_ROW_SUBTITLE = "row_subtitle";
    private static final String TAG_ROW_CONTROL = "row_control";

    private Row rowHolder(String title, String subtitle) {
        return rowHolder(0, title, subtitle);
    }

    /**
     * Воздушная строка раздела настроек (как SettingsToggle / SettingsAction в Minis Launcher):
     * заголовок 16sp → подзаголовок 14sp (maxLines 2) → справа один контрол (Switch / значение / шеврон).
     */
    private Row rowHolder(int iconRes, String title, String subtitle) {
        Row h = new Row();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        int padV = Ui.dp(this, 12);
        l.setPadding(Ui.dp(this, 4), padV, Ui.dp(this, 4), padV);
        l.setMinimumHeight(Ui.dp(this, TOUCH_DP));

        if (iconRes != 0) {
            ImageView ic = new ImageView(this);
            ic.setImageResource(iconRes);
            ic.setColorFilter(palette.muted, PorterDuff.Mode.SRC_IN);
            int side = Ui.dimPx(this, R.dimen.row_icon);
            l.addView(ic, Ui.lpMargins(side, side, 0, 0, Ui.dimPx(this, R.dimen.row_icon_gap), 0));
            h.icon = ic;
        }

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, palette, 0, 16f, palette.text, false);
        Ui.setTextPx(t, this, R.dimen.row_title_sp);
        t.setText(title);
        texts.addView(t);
        h.title = t;
        if (subtitle != null) {
            TextView sub = Ui.text(this, palette, 0, 14f, palette.muted, false);
            Ui.setTextPx(sub, this, R.dimen.row_subtitle_sp);
            sub.setText(subtitle);
            sub.setTag(TAG_ROW_SUBTITLE);
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setPadding(0, Ui.dp(this, 2), 0, 0);
            texts.addView(sub);
            h.subtitle = sub;
        }
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginEnd(Ui.dp(this, 12));
        l.addView(texts, tlp);

        LinearLayout ctrl = new LinearLayout(this);
        ctrl.setOrientation(LinearLayout.HORIZONTAL);
        ctrl.setGravity(Gravity.CENTER_VERTICAL);
        ctrl.setTag(TAG_ROW_CONTROL);
        h.control = ctrl;
        l.addView(ctrl, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        h.view = l;
        return h;
    }

    private void setControl(Row h, View v) {
        if (h == null || h.control == null || v == null) return;
        h.control.removeAllViews();
        h.control.addView(v);
    }

    private TextView controlValue(Row h) {
        TextView v = Ui.text(this, palette, 0, 14f, palette.muted, false);
        Ui.setTextPx(v, this, R.dimen.row_value_sp);
        v.setTag("row_value");
        setControl(h, v);
        return v;
    }

    private View controlChevron(Row h) {
        ImageView v = new ImageView(this);
        v.setImageResource(R.drawable.ic_chevron_right);
        v.setColorFilter((palette.muted & 0x00FFFFFF) | 0x99000000, PorterDuff.Mode.SRC_IN);
        v.setTag("row_chevron");
        v.setContentDescription(getString(R.string.row_open_cd));
        int sz = Ui.dp(this, 20);
        v.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        setControl(h, v);
        return v;
    }

    private void rowRipple(Row h, View.OnClickListener l) {
        h.view.setClickable(true);
        h.view.setFocusable(true);
        int rippleInk = (palette.accent & 0x00FFFFFF) | 0x26000000;
        h.view.setBackground(Ui.rippleBg(rippleInk, ROW_FILL_NONE, Radii.SMALL_DP, this));
        h.view.setOnClickListener(l);
    }

    private LinearLayout row(String title, String subtitle) {
        return rowHolder(title, subtitle).view;
    }

    private TextView rowSubtitle(View row) {
        if (row == null) return null;
        View v = row.findViewWithTag(TAG_ROW_SUBTITLE);
        return v instanceof TextView ? (TextView) v : null;
    }

    private void setRowSubtitle(View row, CharSequence text) {
        TextView sub = rowSubtitle(row);
        if (sub != null) sub.setText(text);
    }

    private void detachPreviewCard() {
        View pv = findViewById(R.id.previewCard);
        if (pv != null) {
            pv.setVisibility(View.GONE);
            if (pv.getParent() == root) root.removeView(pv);
        }
    }

    private void movePreviewIntoWidgetSection() {
        View pv = findViewById(R.id.previewCard);
        if (pv == null || curCard == null) return;
        if (pv.getParent() instanceof ViewGroup) ((ViewGroup) pv.getParent()).removeView(pv);
        View t = findViewById(R.id.previewTitle);
        if (t != null) t.setVisibility(View.GONE);
        pv.setVisibility(View.VISIBLE);
        pv.setTag("");
        pv.setBackground(Ui.round(palette.surface, 16f, this));
        int pad = Ui.dp(this, 14);
        pv.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 4);
        lp.bottomMargin = Ui.dp(this, 12);
        curCard.addView(pv, 0, lp);
    }

    private LinearLayout sectionCard() {
        return curCard != null ? curCard : root;
    }

    private void addSwitchRow(LinearLayout parent, String title, String subtitle,
                              boolean checked, final M3Switch.Listener l) {
        addSwitchRow(parent, 0, title, subtitle, checked, l);
    }

    private void addSwitchRow(LinearLayout parent, int iconRes, String title, String subtitle,
                              boolean checked, final M3Switch.Listener l) {
        Row h = rowHolder(iconRes, title, subtitle);
        final M3Switch sw = new M3Switch(this, palette);
        sw.setChecked(checked, false);
        sw.setListener(l);
        sw.setClickable(false);
        sw.setFocusable(false);
        setControl(h, sw);
        rowRipple(h, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle(true);
            }
        });
        parent.addView(h.view);
    }

    /** Кликабельная строка выбора: открывает нижнюю шторку MinisBottomSheet. */
    private Row addChoiceRow(LinearLayout parent, String title, String currentValue,
                             View.OnClickListener onClick) {
        Row h = rowHolder(0, title, currentValue);
        controlChevron(h);
        rowRipple(h, onClick);
        parent.addView(h.view);
        return h;
    }

    // ------------------------------------------------------------ разделы

    private String unitsLabel(String u) {
        return Fmt.IMPERIAL.equals(u) ? getString(R.string.unit_imperial) : getString(R.string.unit_metric);
    }

    private void buildUnits() {
        LinearLayout c = sectionCard();
        final Row unitsRow = addChoiceRow(c, getString(R.string.units_title), unitsLabel(store.units()), null);
        rowRipple(unitsRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MinisBottomSheet.Option[] opts = new MinisBottomSheet.Option[]{
                        new MinisBottomSheet.Option(getString(R.string.unit_metric), "°C, км/ч, мм, кПа, км, см"),
                        new MinisBottomSheet.Option(getString(R.string.unit_imperial), "°F, mph, in, inHg, mi")
                };
                int sel = Fmt.IMPERIAL.equals(store.units()) ? 1 : 0;
                MinisBottomSheet.choice(SettingsActivity.this, palette,
                        getString(R.string.units_title), null, opts, sel,
                        new MinisBottomSheet.OnChoice() {
                            @Override
                            public void onSelect(int index) {
                                String next = index == 1 ? Fmt.IMPERIAL : Fmt.METRIC;
                                store.setUnits(next);
                                setRowSubtitle(unitsRow.view, unitsLabel(next));
                                applyWidgetChange();
                            }
                        });
            }
        });
    }

    private void buildCities() {
        LinearLayout c = sectionCard();
        Models.City active = store.activeCity();
        String sub = store.cities().size() + " / 5" + (active != null ? " · " + active.name : "");
        Row city = addChoiceRow(c, getString(R.string.sec_city), sub,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(SettingsActivity.this, CityPickerActivity.class));
                    }
                });
    }

    private String themeModeLabel(String mode) {
        if ("custom".equals(mode)) return getString(R.string.theme_custom);
        if ("preset".equals(mode) || Palette.isPreset(mode)) return getString(R.string.theme_preset);
        return getString(R.string.theme_auto);
    }

    private String presetLabel(String id) {
        if ("graphite".equals(id)) return getString(R.string.theme_graphite);
        if ("midnight".equals(id)) return getString(R.string.theme_midnight);
        if ("oled".equals(id)) return getString(R.string.theme_oled);
        if ("warm".equals(id)) return getString(R.string.theme_warm);
        if ("cool".equals(id)) return getString(R.string.theme_cool);
        if ("dynamic".equals(id)) return getString(R.string.theme_dynamic);
        return getString(R.string.theme_minis);
    }

    private String polarityLabel(String night) {
        if ("system".equals(night)) return getString(R.string.theme_night_system);
        if ("light".equals(night)) return getString(R.string.theme_night_light);
        if ("dark".equals(night)) return getString(R.string.theme_night_dark);
        return getString(R.string.theme_night_launcher);
    }

    private void buildTheme() {
        LinearLayout c = sectionCard();

        // Полноэкранный режим — как в Minis News
        addSwitchRow(c, getString(R.string.fullscreen_title), getString(R.string.fullscreen_sub),
                store.fullscreen(), new M3Switch.Listener() {
                    @Override
                    public void onCheckedChanged(boolean checked) {
                        store.setFullscreen(checked);
                        Ui.applyFullscreen(SettingsActivity.this, checked);
                        applyAndRecreate();
                    }
                });

        addSectionDivider(c, R.string.theme_title);

        final String mode = store.themeMode();
        final int modeIdx = "custom".equals(mode) ? 2
                : ("preset".equals(mode) || Palette.isPreset(mode)) ? 1 : 0;

        addChoiceRow(c, getString(R.string.theme_mode_title), themeModeLabel(mode),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String[] ids = new String[]{"auto", "preset", "custom"};
                        MinisBottomSheet.Option[] opts = new MinisBottomSheet.Option[]{
                                new MinisBottomSheet.Option(getString(R.string.theme_auto),
                                        getString(R.string.theme_auto_hint)),
                                new MinisBottomSheet.Option(getString(R.string.theme_preset),
                                        presetLabel(store.themePreset())),
                                new MinisBottomSheet.Option(getString(R.string.theme_custom),
                                        Fmt.hex(store.customBg()) + " / " + Fmt.hex(store.customAccent()))
                        };
                        MinisBottomSheet.choice(SettingsActivity.this, palette,
                                getString(R.string.theme_mode_title), null, opts, modeIdx,
                                new MinisBottomSheet.OnChoice() {
                                    @Override
                                    public void onSelect(int index) {
                                        store.setThemeMode(ids[index]);
                                        applyAndRecreate();
                                    }
                                });
                    }
                });

        if (modeIdx == 1) {
            final String[] presetIds = new String[]{"minis", "graphite", "midnight", "oled", "warm", "cool", "dynamic"};
            final String[] presetNames = new String[]{
                    getString(R.string.theme_minis), getString(R.string.theme_graphite),
                    getString(R.string.theme_midnight), getString(R.string.theme_oled),
                    getString(R.string.theme_warm), getString(R.string.theme_cool),
                    getString(R.string.theme_dynamic)};
            int curPreset = 0;
            for (int i = 0; i < presetIds.length; i++) {
                if (presetIds[i].equals(store.themePreset())) curPreset = i;
            }
            final int curP = curPreset;
            addChoiceRow(c, getString(R.string.theme_preset), presetLabel(store.themePreset()),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            MinisBottomSheet.choice(SettingsActivity.this, palette,
                                    getString(R.string.theme_preset), null, presetNames, curP,
                                    new MinisBottomSheet.OnChoice() {
                                        @Override
                                        public void onSelect(int index) {
                                            store.setThemePreset(presetIds[index]);
                                            store.setThemeMode("preset");
                                            applyAndRecreate();
                                        }
                                    });
                        }
                    });
        }

        if (modeIdx == 2) {
            LinearLayout customCard = Ui.card(this, palette);
            customCard.addView(Ui.text(this, palette, R.string.theme_bg, 13f, palette.muted, false));
            final EditText bgEdit = new EditText(this);
            bgEdit.setText(Fmt.hex(store.customBg()));
            bgEdit.setTextColor(palette.text);
            bgEdit.setHintTextColor(palette.muted);
            bgEdit.setBackground(Ui.round(palette.surfaceVariant, Radii.SMALL_DP, this));
            bgEdit.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            customCard.addView(bgEdit, Ui.lpMargins(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 4), 0, Ui.dp(this, 10)));

            customCard.addView(Ui.text(this, palette, R.string.theme_accent, 13f, palette.muted, false));
            final EditText accEdit = new EditText(this);
            accEdit.setText(Fmt.hex(store.customAccent()));
            accEdit.setTextColor(palette.text);
            accEdit.setHintTextColor(palette.muted);
            accEdit.setBackground(Ui.round(palette.surfaceVariant, Radii.SMALL_DP, this));
            accEdit.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            customCard.addView(accEdit, Ui.lpMargins(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 4), 0, Ui.dp(this, 12)));

            TextView apply = Buttons.make(this, palette, ButtonSpec.Role.PRIMARY, R.string.theme_apply,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            int bg = Palette.parseHex(bgEdit.getText().toString(), store.customBg());
                            int ac = Palette.parseHex(accEdit.getText().toString(), store.customAccent());
                            store.prefs().edit()
                                    .putInt(Store.K_CUSTOM_BG, bg)
                                    .putInt(Store.K_CUSTOM_ACCENT, ac)
                                    .apply();
                            store.setThemeMode("custom");
                            applyAndRecreate();
                        }
                    });
            customCard.addView(apply, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            c.addView(customCard, Ui.lpMargins(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 6), 0, Ui.dp(this, 8)));
        }

        // Полярность — единый чистый выбор в шторке (Лончер / Система / Светлая / Тёмная)
        final String curNight = store.themeNight();
        addChoiceRow(c, getString(R.string.theme_night_title), polarityLabel(curNight),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String[] ids = new String[]{"launcher", "system", "light", "dark"};
                        String[] labels = new String[]{
                                getString(R.string.theme_night_launcher),
                                getString(R.string.theme_night_system),
                                getString(R.string.theme_night_light),
                                getString(R.string.theme_night_dark)
                        };
                        int sel = 0;
                        for (int i = 0; i < ids.length; i++) {
                            if (ids[i].equals(curNight)) sel = i;
                        }
                        MinisBottomSheet.choice(SettingsActivity.this, palette,
                                getString(R.string.theme_night_title),
                                getString(R.string.theme_night_hint),
                                labels, sel,
                                new MinisBottomSheet.OnChoice() {
                                    @Override
                                    public void onSelect(int index) {
                                        store.setThemeNight(ids[index]);
                                        applyAndRecreate();
                                    }
                                });
                    }
                });

        addSectionDivider(c, R.string.app_font_section);

        int curFontScale = store.appFontScale();
        Row fontRow = rowHolder(0, getString(R.string.app_font_size_title),
                getString(R.string.app_font_size_hint));
        final TextView fontValue = controlValue(fontRow);
        fontValue.setText(getString(R.string.app_font_size_value, curFontScale));
        c.addView(fontRow.view);

        final android.util.DisplayMetrics appDm =
                getApplicationContext().getResources().getDisplayMetrics();
        final TextView fontSample = Ui.text(this, palette, R.string.app_font_sample, 15f, palette.text, false);
        fontSample.setBackground(Ui.round(palette.surface, 14f, this));
        int fsPadH = Ui.dp(this, 14);
        int fsPadV = Ui.dp(this, 10);
        fontSample.setPadding(fsPadH, fsPadV, fsPadH, fsPadV);
        fontSample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                        15f * FontRules.scaleFactor(curFontScale), appDm));
        c.addView(fontSample, Ui.lpMargins(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 4), 0, Ui.dp(this, 4)));

        final M3Slider fontSlider = new M3Slider(this, palette);
        fontSlider.setRange(FontRules.SCALE_MIN, FontRules.SCALE_MAX, FontRules.SCALE_STEP);
        fontSlider.setValue(curFontScale);
        fontSlider.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int value) {
                fontValue.setText(getString(R.string.app_font_size_value, value));
                fontSample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                        android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                                15f * FontRules.scaleFactor(value), appDm));
            }

            @Override
            public void onValueSettled(int value) {
                if (value != store.appFontScale()) {
                    store.setAppFontScale(value);
                    recreate();
                }
            }
        });
        addSlider(c, fontSlider);

        addSectionDivider(c, R.string.btn_radius_title);

        Row radiusRow = rowHolder(0, getString(R.string.btn_radius_title), getString(R.string.btn_radius_hint));
        final TextView radiusValue = controlValue(radiusRow);
        radiusValue.setText(getString(R.string.btn_radius_value, Radii.buttonDp()));
        c.addView(radiusRow.view);

        final LinearLayout sampleRow = new LinearLayout(this);
        sampleRow.setOrientation(LinearLayout.HORIZONTAL);
        sampleRow.setGravity(Gravity.CENTER_VERTICAL);
        sampleRow.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        final TextView btnSample = Buttons.make(this, palette, ButtonSpec.Role.PRIMARY, R.string.btn_sample, null);
        final TextView btnSampleTonal = Buttons.make(this, palette, ButtonSpec.Role.TONAL, R.string.btn_sample, null);
        sampleRow.addView(btnSample, Ui.lpMargins(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, Ui.dp(this, 8), 0));
        sampleRow.addView(btnSampleTonal, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        c.addView(sampleRow);

        final M3Slider radiusSlider = new M3Slider(this, palette);
        radiusSlider.setMin(0);
        radiusSlider.setMax(24);
        radiusSlider.setStep(4);
        radiusSlider.setValue(Radii.buttonDp());
        radiusSlider.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int value) {
                radiusValue.setText(getString(R.string.btn_radius_value, value));
                Radii.setButtonDp(value);
                Buttons.apply(btnSample, palette, ButtonSpec.Role.PRIMARY);
                Buttons.apply(btnSampleTonal, palette, ButtonSpec.Role.TONAL);
            }

            @Override
            public void onValueSettled(int value) {
                store.setButtonRadius(value);
                Radii.setButtonDp(value);
                applyAndRecreate();
            }
        });
        addSlider(c, radiusSlider);
    }

    private void applyAndRecreate() {
        ThemeManager.invalidatePalette();
        applyWidgetChange();
        recreate();
    }

    private void buildRefresh() {
        LinearLayout c = sectionCard();
        final LinearLayout label = row(getString(R.string.refresh_title),
                getString(R.string.refresh_fmt, store.refreshMinutes()));
        c.addView(label);
        M3Slider s = new M3Slider(this, palette);
        s.setRange(15, 180, 15);
        s.setValue(store.refreshMinutes());
        s.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int value) {
                // 1.0.17: было приведение label.getChildAt(1) к TextView — ClassCastException на 1.0.16
                setRowSubtitle(label, getString(R.string.refresh_fmt, value));
            }

            @Override
            public void onValueSettled(int value) {
                store.setInt(Store.K_REFRESH_MIN, value);
                BG.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Schedule.sync(SettingsActivity.this);
                        } catch (RuntimeException ignored) {
                        }
                    }
                });
            }
        });
        addSlider(c, s);
    }

    private void buildRadar() {
        LinearLayout c = sectionCard();
        addSwitchRow(c, getString(R.string.radar_coverage_title), getString(R.string.radar_coverage_sub),
                store.radarCoverage(), new M3Switch.Listener() {
                    @Override
                    public void onCheckedChanged(boolean checked) {
                        store.setRadarCoverage(checked);
                    }
                });
        // 1.0.24: порог интенсивности — скрыть слабые отражения (вирга, шум у радара)
        final Row minRow = addChoiceRow(c, getString(R.string.radar_min_title),
                radarMinLabel(store.radarMinLevel()), null);
        rowRipple(minRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final MinisBottomSheet.Option[] opts = new MinisBottomSheet.Option[RadarFilter.MAX_LEVEL + 1];
                for (int i = 0; i <= RadarFilter.MAX_LEVEL; i++) {
                    opts[i] = new MinisBottomSheet.Option(radarMinName(i),
                            i == RadarFilter.OFF ? getString(R.string.radar_min_off_sub) : RadarFilter.bothLabel(i));
                }
                MinisBottomSheet.choice(SettingsActivity.this, palette,
                        getString(R.string.radar_min_title), getString(R.string.radar_min_sub),
                        opts, store.radarMinLevel(),
                        new MinisBottomSheet.OnChoice() {
                            @Override
                            public void onSelect(int index) {
                                store.setRadarMinLevel(index);
                                setRowSubtitle(minRow.view, radarMinLabel(store.radarMinLevel()));
                            }
                        });
            }
        });
    }

    private String radarMinName(int level) {
        switch (RadarFilter.normalize(level)) {
            case 1: return getString(R.string.radar_min_weak);
            case 2: return getString(R.string.radar_min_light);
            case 3: return getString(R.string.radar_min_moderate);
            default: return getString(R.string.radar_min_off);
        }
    }

    private String radarMinLabel(int level) {
        if (RadarFilter.normalize(level) == RadarFilter.OFF) return radarMinName(level);
        return radarMinName(level) + " (" + RadarFilter.bothLabel(level) + ")";
    }

    private void openNotificationSettings() {
        try {
            Intent i;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                i = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
            }
            startActivity(i);
        } catch (RuntimeException ignored) {
        }
    }

    private String rainTestSubtitle() {
        if (!RainNotifier.canNotify(this)) return getString(R.string.rain_grant);
        long last = store.prefs().getLong(Store.K_RAIN_LAST_CHECK, 0L);
        if (last <= 0L) return getString(R.string.rain_test_sub);
        String st = store.get(Store.K_RAIN_LAST_STATUS, "");
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault());
        return getString(R.string.rain_last_check_fmt, df.format(new java.util.Date(last)),
                st.length() > 0 ? st : "ok");
    }

    private void buildRain() {
        LinearLayout c = sectionCard();
        final Row rainRow = rowHolder(0, getString(R.string.rain_title),
                RainNotifier.canNotify(this) ? getString(R.string.rain_hint) : getString(R.string.rain_grant));
        final M3Switch sw = new M3Switch(this, palette);
        sw.setChecked(store.rainEnabled(), false);
        sw.setClickable(false);
        sw.setFocusable(false);
        sw.setListener(new M3Switch.Listener() {
            @Override
            public void onCheckedChanged(boolean checked) {
                if (checked && !RainNotifier.canNotify(SettingsActivity.this)) {
                    if (Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 77);
                    } else {
                        openNotificationSettings();
                    }
                }
                store.setBool(Store.K_RAIN_ON, checked);
                Schedule.sync(SettingsActivity.this);
                setRowSubtitle(rainRow.view, getString(
                        RainNotifier.canNotify(SettingsActivity.this) ? R.string.rain_hint : R.string.rain_grant));
                if (checked && RainNotifier.canNotify(SettingsActivity.this)) {
                    BG.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                RainNotifier.check(getApplicationContext(), store, store.activeCity(), true);
                            } catch (RuntimeException ignored) {
                            }
                        }
                    });
                }
            }
        });
        setControl(rainRow, sw);
        rowRipple(rainRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle(true);
            }
        });
        c.addView(rainRow.view);

        Row thrRow = rowHolder(0, getString(R.string.rain_threshold), null);
        final TextView thrVal = controlValue(thrRow);
        thrVal.setText(Fmt.precip(store.rainThreshold(), store.units()));
        c.addView(thrRow.view);
        M3Slider s = new M3Slider(this, palette);
        s.setRange(1, 20, 1);
        s.setValue((int) Math.round(store.rainThreshold() * 10));
        s.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int value) {
                thrVal.setText(Fmt.precip(value / 10.0, store.units()));
            }

            @Override
            public void onValueSettled(int value) {
                store.setRainThresholdTenths(value);
            }
        });
        addSlider(c, s);

        final Row testRow = addChoiceRow(c, getString(R.string.rain_test_title),
                rainTestSubtitle(), null);
        rowRipple(testRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!RainNotifier.canNotify(SettingsActivity.this)) {
                    openNotificationSettings();
                    return;
                }
                final boolean sent = RainNotifier.sendTest(SettingsActivity.this);
                setRowSubtitle(testRow.view, getString(sent ? R.string.rain_test_sent : R.string.rain_grant));
                BG.execute(new Runnable() {
                    @Override
                    public void run() {
                        final Models.City city = store.activeCity();
                        double maxMm = -1;
                        try {
                            Models.MinutelyRain m = Fetchers.minutely(store, city, true);
                            if (m != null && m.precipMm != null) {
                                maxMm = 0;
                                int lim = Math.min(m.precipMm.length, 5);
                                for (int i = 0; i < lim; i++) {
                                    if (m.precipMm[i] > maxMm) maxMm = m.precipMm[i];
                                }
                            }
                            if (store.rainEnabled()) {
                                RainNotifier.check(getApplicationContext(), store, city, false);
                            }
                        } catch (RuntimeException ignored) {
                        }
                        final double maxF = maxMm;
                        uiHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing() || isDestroyed()) return;
                                if (maxF >= 0) {
                                    setRowSubtitle(testRow.view, getString(R.string.rain_test_result_fmt,
                                            Fmt.precip(maxF, store.units()),
                                            Fmt.precip(store.rainThreshold(), store.units())));
                                }
                            }
                        });
                    }
                });
            }
        });
    }

    private interface IntSink {
        void set(int v);
    }

    private static final int TOUCH_DP = 48;
    private static final java.util.concurrent.Executor BG = App.pool();
    private static final long APPLY_DEBOUNCE_MS = WidgetUpdater.DEBOUNCE_MS;

    private final android.os.Handler uiHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingPreview;
    private volatile int previewGen;

    private void applyWidgetChange() {
        WidgetUpdater.schedule(this);
        if (pendingPreview != null) uiHandler.removeCallbacks(pendingPreview);
        pendingPreview = new Runnable() {
            @Override
            public void run() {
                pendingPreview = null;
                refreshPreview();
            }
        };
        uiHandler.postDelayed(pendingPreview, APPLY_DEBOUNCE_MS);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (pendingPreview != null) uiHandler.removeCallbacks(pendingPreview);
        pendingPreview = null;
    }

    private void addSlider(LinearLayout c, M3Slider s) {
        c.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                Ui.dp(this, TOUCH_DP)));
    }

    private void addSliderRow(LinearLayout c, final int titleRes, final int fmtRes, int min, int max,
                              int step, int value, final IntSink sink) {
        Row h = rowHolder(0, getString(titleRes), null);
        final TextView val = controlValue(h);
        val.setText(getString(fmtRes, value));
        c.addView(h.view);
        M3Slider s = new M3Slider(this, palette);
        s.setRange(min, max, step);
        s.setValue(value);
        s.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int v) {
                // только подпись: prefs, виджет и превью — на onValueSettled, не на каждый шаг
                val.setText(getString(fmtRes, v));
            }

            @Override
            public void onValueSettled(int v) {
                sink.set(v);
            }
        });
        addSlider(c, s);
    }

    private void addTempRangeSliders(LinearLayout c, int minTitleRes, int maxTitleRes,
                                     int initMin, int initMax,
                                     final IntSink minSink, final IntSink maxSink) {
        final String units = store.units();
        final int clampedMin = Math.min(initMin, initMax);
        final int clampedMax = Math.max(initMin, initMax);

        Row minRow = rowHolder(0, getString(minTitleRes), null);
        final TextView minVal = controlValue(minRow);
        minVal.setText(Fmt.tempFull(clampedMin, units));
        c.addView(minRow.view);
        final M3Slider minSlider = new M3Slider(this, palette);
        minSlider.setRange(RoofWindow.TEMP_MIN_C, RoofWindow.TEMP_MAX_C, 1);
        minSlider.setValue(clampedMin);
        addSlider(c, minSlider);

        Row maxRow = rowHolder(0, getString(maxTitleRes), null);
        final TextView maxVal = controlValue(maxRow);
        maxVal.setText(Fmt.tempFull(clampedMax, units));
        c.addView(maxRow.view);
        final M3Slider maxSlider = new M3Slider(this, palette);
        maxSlider.setRange(RoofWindow.TEMP_HIGH_MIN_C, RoofWindow.TEMP_HIGH_MAX_C, 1);
        maxSlider.setValue(clampedMax);
        addSlider(c, maxSlider);

        minSlider.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int v) {
                minVal.setText(Fmt.tempFull(v, units));
                if (v > maxSlider.getValue()) {
                    maxSlider.setValue(v);
                    maxVal.setText(Fmt.tempFull(v, units));
                }
            }

            @Override
            public void onValueSettled(int v) {
                minSink.set(v);
                if (v > maxSlider.getValue()) {
                    maxSlider.setValue(v);
                    maxVal.setText(Fmt.tempFull(v, units));
                }
                maxSink.set(maxSlider.getValue());
            }
        });

        maxSlider.setListener(new M3Slider.Listener() {
            @Override
            public void onValueChanged(int v) {
                maxVal.setText(Fmt.tempFull(v, units));
                if (v < minSlider.getValue()) {
                    minSlider.setValue(v);
                    minVal.setText(Fmt.tempFull(v, units));
                }
            }

            @Override
            public void onValueSettled(int v) {
                maxSink.set(v);
                if (v < minSlider.getValue()) {
                    minSlider.setValue(v);
                    minVal.setText(Fmt.tempFull(v, units));
                }
                minSink.set(minSlider.getValue());
            }
        });
    }

    private void buildRoof() {
        LinearLayout c = sectionCard();
        addSliderRow(c, R.string.roof_gust_title, R.string.roof_gust_value,
                RoofWindow.GUST_MIN_KMH, RoofWindow.GUST_MAX_KMH, 5,
                store.roofGustKmh(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofGustKmh(v);
                    }
                });
        addSliderRow(c, R.string.roof_precip_title, R.string.roof_precip_value, 0, 100, 10,
                store.roofPrecipPct(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofPrecipPct(v);
                    }
                });
        addTempRangeSliders(c, R.string.roof_temp_min_title, R.string.roof_temp_max_title,
                store.roofTempMinC(), store.roofTempMaxC(),
                new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofTempMinC(v);
                    }
                },
                new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofTempMaxC(v);
                    }
                });
        addTempRangeSliders(c, R.string.roof_feels_min_title, R.string.roof_feels_max_title,
                store.roofFeelsMinC(), store.roofFeelsMaxC(),
                new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofFeelsMinC(v);
                    }
                },
                new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofFeelsMaxC(v);
                    }
                });
        addSliderRow(c, R.string.roof_work_start_title, R.string.roof_hour_value,
                RoofWindow.WORK_START_MIN_H, RoofWindow.WORK_START_MAX_H, 1,
                store.roofWorkStartHour(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofWorkStartHour(v);
                    }
                });
        addSliderRow(c, R.string.roof_work_end_title, R.string.roof_hour_value,
                RoofWindow.WORK_END_MIN_H, RoofWindow.WORK_END_MAX_H, 1,
                store.roofWorkEndHour(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setRoofWorkEndHour(v);
                    }
                });
        TextView hint = Ui.text(this, palette, R.string.roof_hint, 13f, palette.muted, false);
        hint.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 4));
        c.addView(hint);
    }

    private void buildWidget() {
        LinearLayout c = sectionCard();
        c.setTag("widget_section");
        c.setClipChildren(false);
        c.setClipToPadding(false);

        buildPreview(c);

        TextView edgeHint = Ui.text(this, palette, R.string.widget_hint_edge, 13f, palette.muted, false);
        edgeHint.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), Ui.dp(this, 8));
        c.addView(edgeHint);

        addSectionDivider(c, R.string.sec_fields);

        final boolean[] on = store.widgetFields();
        for (int i = 0; i < WidgetRender.FIELDS.length; i++) {
            final String f = WidgetRender.FIELDS[i];
            String title = getString(fieldTitleRes(f));
            addSwitchRow(c, title, null, on[i], new M3Switch.Listener() {
                @Override
                public void onCheckedChanged(boolean checked) {
                    store.setBool("w_" + f, checked);
                    applyWidgetChange();
                }
            });
        }

        addSectionDivider(c, R.string.sec_theme);

        // Шрифт берётся из Minis Launcher автоматически
        Row fontRow = rowHolder(0, getString(R.string.widget_font), getString(R.string.widget_font_auto));
        c.addView(fontRow.view);

        // Выравнивание — через нижнюю шторку MinisBottomSheet
        final String[] alignNames = new String[]{
                getString(R.string.align_left),
                getString(R.string.align_center),
                getString(R.string.align_right)};
        final String[] alignIds = new String[]{"left", "center", "right"};
        String alignCur = store.get("w_align", "left");
        String alignNow = "center".equals(alignCur) ? alignNames[1]
                : "right".equals(alignCur) ? alignNames[2] : alignNames[0];
        final Row alignRow = addChoiceRow(c, getString(R.string.widget_align), alignNow, null);
        rowRipple(alignRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String cur = store.get("w_align", "left");
                int sel = "center".equals(cur) ? 1 : "right".equals(cur) ? 2 : 0;
                MinisBottomSheet.choice(SettingsActivity.this, palette,
                        getString(R.string.widget_align), null, alignNames, sel,
                        new MinisBottomSheet.OnChoice() {
                            @Override
                            public void onSelect(int index) {
                                store.set("w_align", alignIds[index]);
                                setRowSubtitle(alignRow.view, alignNames[index]);
                                applyWidgetChange();
                            }
                        });
            }
        });

        addSliderRow(c, R.string.wtext_size_title, R.string.size_fmt, 11, 22, 1,
                store.getInt("w_size", 15), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setInt("w_size", v);
                        applyWidgetChange();
                    }
                });

        addSliderRow(c, R.string.wtext_pad_title, R.string.shift_fmt, -8, 24, 2,
                store.getInt("w_shift", 0), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setInt("w_shift", v);
                        applyWidgetChange();
                    }
                });

        addSliderRow(c, R.string.wicon_size_title, R.string.wicon_size_fmt,
                WidgetIcon.SIZE_MIN, WidgetIcon.SIZE_MAX, 5, store.widgetIconSize(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setWidgetIconSize(v);
                        applyWidgetChange();
                    }
                });
        addSliderRow(c, R.string.wicon_out_x_title, R.string.wicon_out_fmt,
                WidgetIcon.OUTX_MIN, WidgetIcon.OUTX_MAX, 4, store.widgetIconOutX(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setWidgetIconOutX(v);
                        applyWidgetChange();
                    }
                });
        addSliderRow(c, R.string.wicon_out_y_title, R.string.wicon_out_fmt,
                WidgetIcon.OUTY_MIN, WidgetIcon.OUTY_MAX, 4, store.widgetIconOutY(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setWidgetIconOutY(v);
                        applyWidgetChange();
                    }
                });
        addSliderRow(c, R.string.wicon_alpha_title, R.string.wicon_alpha_fmt,
                WidgetIcon.ALPHA_MIN, WidgetIcon.ALPHA_MAX, 5, store.widgetIconAlpha(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setWidgetIconAlpha(v);
                        applyWidgetChange();
                    }
                });
        addSliderRow(c, R.string.wtext_shift_title, R.string.wicon_out_fmt,
                WidgetIcon.TEXT_MIN, WidgetIcon.TEXT_MAX, WidgetIcon.TEXT_STEP,
                store.widgetTextShift(), new IntSink() {
                    @Override
                    public void set(int v) {
                        store.setWidgetTextShift(v);
                        applyWidgetChange();
                    }
                });
    }

    private void buildPreview(LinearLayout card) {
        if (previewBox == null) {
            previewBox = new FrameLayout(this);
            previewBox.setBackground(Ui.round(palette.surfaceVariant, 16f, this));
            int pad = Ui.dp(this, 8);
            previewBox.setPadding(pad, pad, pad, pad);
            card.addView(previewBox, Ui.lpMargins(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 8), 0, 0));
        }
        previewBox.removeAllViews();
        previewBox.setBackground(Ui.round(palette.surfaceVariant, 16f, this));

        previewRow = new LinearLayout(this);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.TOP);

        previewBox.setClipChildren(false);
        previewBox.setClipToPadding(false);
        previewRow.setClipChildren(false);

        previewIconBox = new FrameLayout(this);
        previewIconBox.setClipChildren(false);
        previewIconBox.setVisibility(View.GONE);
        previewCond = new ImageView(this);
        previewCond.setScaleType(ImageView.ScaleType.FIT_CENTER);
        previewCond.setVisibility(View.GONE);
        previewIconBox.addView(previewCond, new FrameLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44), Gravity.CENTER));

        previewAlert = Ui.text(this, palette, 0, 10f, palette.text, false);
        previewAlert.setGravity(Gravity.BOTTOM | Gravity.START);
        previewAlert.setIncludeFontPadding(false);
        previewAlert.setPadding(0, 0, 0, 0);
        previewAlert.setMinWidth(0);
        previewAlert.setMinHeight(0);
        previewAlert.setVisibility(View.GONE);
        previewIconBox.addView(previewAlert, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START));
        previewRow.addView(previewIconBox, iconLp());

        previewLine = Ui.text(this, palette, 0, 15f, palette.text, false);
        previewLine.setMaxLines(2);
        previewLine.setEllipsize(TextUtils.TruncateAt.END);
        previewLine.setLineSpacing(Ui.dp(this, 1), 1f);
        previewRow.addView(previewLine, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View gear = new View(this);
        previewRow.addView(gear, new LinearLayout.LayoutParams(
                Ui.dp(this, 24), ViewGroup.LayoutParams.MATCH_PARENT));

        previewBox.addView(previewRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        applyPreviewStyle();
    }

    private LinearLayout.LayoutParams iconLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44));
        lp.setMarginEnd(Ui.dp(this, 6));
        return lp;
    }

    private void applyPreviewStyle() {
        if (previewRow == null || previewLine == null) return;
        int shift = store.getInt("w_shift", 0);
        previewRow.setPadding(Ui.dp(this, 10 + shift), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 4));
        float iconScale = WidgetIcon.scale(store.widgetIconSize());
        float iconAlpha = WidgetIcon.alpha(store.widgetIconAlpha());
        float iconOutX = Ui.dp(this, WidgetIcon.clampOutX(store.widgetIconOutX()));
        float iconOutY = Ui.dp(this, WidgetIcon.clampOutY(store.widgetIconOutY()));
        if (previewIconBox != null) {
            previewIconBox.setLayoutParams(iconLp());
        }
        if (previewCond != null) {
            previewCond.setScaleX(iconScale);
            previewCond.setScaleY(iconScale);
            previewCond.setAlpha(iconAlpha);
            previewCond.setTranslationX(-iconOutX);
            previewCond.setTranslationY(-iconOutY);
        }
        android.util.DisplayMetrics widgetDm =
                getApplicationContext().getResources().getDisplayMetrics();
        if (previewAlert != null) {
            previewAlert.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                    android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                            10f * iconScale, widgetDm));
            previewAlert.setTranslationX(-iconOutX);
            previewAlert.setTranslationY(-iconOutY);
        }
        int textShift = WidgetIcon.clampText(store.widgetTextShift());
        if (textShift > 0) {
            previewLine.setPadding(Ui.dp(this, textShift), 0, 0, 0);
            previewLine.setTranslationX(0);
        } else {
            previewLine.setPadding(0, 0, 0, 0);
            previewLine.setTranslationX(Ui.dp(this, textShift));
        }
        previewLine.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                        store.getInt("w_size", 15), widgetDm));
        String align = store.get("w_align", "left");
        int g = "center".equals(align) ? Gravity.CENTER_HORIZONTAL
                : "right".equals(align) ? Gravity.END : Gravity.START;
        previewLine.setGravity(g | Gravity.TOP);
        previewLine.setTypeface(AppFont.typeface(this));
    }

    private int fieldTitleRes(String f) {
        if ("temp".equals(f)) return R.string.field_temp;
        if ("feels".equals(f)) return R.string.field_feels;
        if ("cond".equals(f)) return R.string.field_cond;
        if ("hilo".equals(f)) return R.string.field_hilo;
        if ("wind".equals(f)) return R.string.field_wind;
        if ("precip".equals(f)) return R.string.field_precip;
        if ("humidity".equals(f)) return R.string.field_humidity;
        if ("aqhi".equals(f)) return R.string.field_aqhi;
        return R.string.field_alerts;
    }

    private void buildDiagnostics() {
        LinearLayout c = sectionCard();

        final Row cacheRow = addChoiceRow(c, getString(R.string.diag_cache_title),
                getString(R.string.diag_cache_sub), null);
        rowRipple(cacheRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BG.execute(new Runnable() {
                    @Override
                    public void run() {
                        final int n = store.cachePurgeOld(0);
                        uiHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing() || isDestroyed()) return;
                                setRowSubtitle(cacheRow.view, getString(R.string.diag_cache_done, n));
                            }
                        });
                    }
                });
            }
        });

        final Row geoRow = addChoiceRow(c, getString(R.string.diag_geomet_title),
                getString(R.string.diag_geomet_sub), null);
        rowRipple(geoRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setRowSubtitle(geoRow.view, getString(R.string.diag_geomet_run));
                BG.execute(new Runnable() {
                    @Override
                    public void run() {
                        int frames = 0;
                        int fc = 0;
                        boolean fromCaps = false;
                        boolean ok = false;
                        try {
                            Fetchers.GeometRadar r = Fetchers.geometRadar(store, true);
                            frames = r.times == null ? 0 : r.times.length;
                            fc = (r.forecastRain == null ? 0 : r.forecastRain.length)
                                    + (r.forecastSnow == null ? 0 : r.forecastSnow.length);
                            fromCaps = r.fromCaps;
                            ok = frames > 0;
                        } catch (RuntimeException e) {
                            ok = false;
                        }
                        final int framesF = frames;
                        final int fcF = fc;
                        final boolean capsF = fromCaps;
                        final boolean okF = ok;
                        uiHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing() || isDestroyed()) return;
                                setRowSubtitle(geoRow.view, okF
                                        ? getString(R.string.diag_geomet_ok, framesF, fcF,
                                        capsF ? "Dimension ok" : "no Dimension")
                                        : getString(R.string.diag_geomet_fail));
                            }
                        });
                    }
                });
            }
        });

        final Row resetRow = addChoiceRow(c, getString(R.string.diag_reset_title),
                getString(R.string.diag_reset_sub), null);
        rowRipple(resetRow, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmReset(resetRow);
            }
        });
    }

    /** Подтверждение сброса в современной нижней шторке (без системного AlertDialog). */
    private void confirmReset(final Row resetRow) {
        MinisBottomSheet.confirm(this, palette,
                getString(R.string.diag_reset_title),
                getString(R.string.diag_reset_confirm),
                getString(R.string.cancel),
                getString(R.string.diag_reset_ok),
                new Runnable() {
                    @Override
                    public void run() {
                        resetSections();
                        setRowSubtitle(resetRow.view, getString(R.string.diag_reset_done));
                    }
                });
    }

    private void resetSections() {
        android.content.SharedPreferences.Editor e = store.prefs().edit();
        e.remove(Store.K_THEME_MODE).remove(Store.K_THEME_PRESET).remove(Store.K_THEME_NIGHT)
                .remove(Store.K_CUSTOM_BG).remove(Store.K_CUSTOM_ACCENT)
                .remove(Store.K_BTN_RADIUS).remove(Store.K_FULLSCREEN).remove(Store.K_APP_FONT_SCALE)
                .remove(Store.K_REFRESH_MIN)
                .remove(Store.K_RADAR_COVERAGE).remove(Store.K_RADAR_SPEED)
                .remove(Store.K_ROOF_GUST).remove(Store.K_ROOF_PRECIP)
                .remove(Store.K_ROOF_TEMP_MIN).remove(Store.K_ROOF_TEMP_MAX)
                .remove(Store.K_ROOF_FEELS_MIN).remove(Store.K_ROOF_FEELS_MAX)
                .remove(Store.K_ROOF_START_H).remove(Store.K_ROOF_END_H)
                .remove(Store.K_RAIN_ON).remove(Store.K_RAIN_THRESHOLD)
                .remove(Store.K_WICON_SIZE).remove(Store.K_WICON_OUT)
                .remove(Store.K_WICON_OUT_X).remove(Store.K_WICON_OUT_Y)
                .remove(Store.K_WICON_ALPHA).remove(Store.K_WTEXT_SHIFT)
                .remove("w_size").remove("w_shift").remove("w_align");
        for (int i = 0; i < WidgetRender.FIELDS.length; i++) e.remove("w_" + WidgetRender.FIELDS[i]);
        e.apply();
        applyWidgetChange();
        recreate();
    }

    private void buildAbout() {
        LinearLayout c = sectionCard();
        LinearLayout info = Ui.card(this, palette);
        TextView ver = Ui.text(this, palette, 0, 17f, palette.text, true);
        ver.setText(getString(R.string.app_name) + " · " + getString(R.string.about_version, version()));
        info.addView(ver);
        TextView desc = Ui.text(this, palette, R.string.about_text, 14f, palette.muted, false);
        desc.setPadding(0, Ui.dp(this, 6), 0, 0);
        info.addView(desc);
        TextView dev = Ui.text(this, palette, R.string.about_dev, 14f, palette.text, true);
        dev.setPadding(0, Ui.dp(this, 10), 0, 0);
        info.addView(dev);
        TextView lic = Ui.text(this, palette, R.string.about_license, 13f, palette.muted, false);
        lic.setPadding(0, Ui.dp(this, 4), 0, 0);
        info.addView(lic);
        c.addView(info, Ui.lpMargins(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 4), 0, Ui.dp(this, 8)));

        addSourceLink(c, R.string.about_repo_github, "https://github.com/agaruppa/minis-weather");
        addSourceLink(c, R.string.about_repo_fdroid, "https://agaruppa.github.io/fdroid/");

        addSectionDivider(c, R.string.about_sources_title);
        TextView note = Ui.text(this, palette, R.string.about_sources_note, 13.5f, palette.muted, false);
        note.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), Ui.dp(this, 8));
        c.addView(note);

        addSourceLink(c, R.string.about_src_eccc, "https://eccc-msc.github.io/open-data/msc-data/readme_en/");
        addSourceLink(c, R.string.about_src_openmeteo, "https://open-meteo.com/");
        addSourceLink(c, R.string.about_src_rainviewer, "https://www.rainviewer.com/");
        addSourceLink(c, R.string.about_src_osm, "https://www.openstreetmap.org/copyright");
        addSourceLink(c, R.string.about_src_leaflet, "https://leafletjs.com/");
    }

    private void addSourceLink(LinearLayout parent, int resId, final String url) {
        TextView tv = Ui.text(this, palette, resId, 14f, palette.text, false);
        Ui.setTextPx(tv, this, R.dimen.row_subtitle_sp);
        tv.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10));
        tv.setMinHeight(Ui.dp(this, Ui.TOUCH_DP));
        tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        int side = Ui.dp(this, 20);
        Drawable ic = getResources().getDrawable(R.drawable.ic_row_link, getTheme()).mutate();
        ic.setColorFilter(palette.muted, PorterDuff.Mode.SRC_IN);
        ic.setBounds(0, 0, side, side);
        tv.setCompoundDrawables(ic, null, null, null);
        tv.setCompoundDrawablePadding(Ui.dp(this, 12));
        int rippleInk = (palette.accent & 0x00FFFFFF) | 0x26000000;
        tv.setBackground(Ui.rippleBg(rippleInk, ROW_FILL_NONE, Radii.SMALL_DP, this));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            }
        });
        parent.addView(tv);
    }

    private static final class PreviewData {
        String text;
        android.graphics.Bitmap icon;
        int sev;
        boolean showAlert;
    }

    private void refreshPreview() {
        if (previewBox == null || previewLine == null) return;
        final int gen = ++previewGen;
        final Models.City city = store.activeCity();
        final boolean[] fields = store.widgetFields();
        final int iconSize = store.widgetIconSize();
        final android.content.Context appCtx = getApplicationContext();
        final float density = getResources().getDisplayMetrics().density;
        BG.execute(new Runnable() {
            @Override
            public void run() {
                Models.Forecast f = Fetchers.forecastCached(store, city);
                Models.Alerts a = Fetchers.alertsCached(store, city);
                Models.Aqhi aq = Fetchers.aqhiCached(store, city);
                final PreviewData data = new PreviewData();
                String text = WidgetRender.build(f, aq, a, store.units(), fields, new WidgetRender.Labels() {
                    @Override
                    public String get(int resId) {
                        return appCtx.getString(resId);
                    }
                });
                data.text = text;
                if (fields.length > 2 && fields[2] && f != null && f.now != null) {
                    data.icon = WidgetIconDraw.render(appCtx, f.now.weatherCode, f.now.isDay,
                            WidgetIconDraw.pxFor(44, density, WidgetIcon.scale(iconSize)));
                }
                data.sev = com.minis.weather.data.Parse.severity(a);
                data.showAlert = fields.length > 8 && fields[8] && data.sev > 0;
                uiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != previewGen || isFinishing() || isDestroyed()) return;
                        applyPreview(data);
                    }
                });
            }
        });
    }

    private void applyPreview(PreviewData data) {
        if (data == null || previewLine == null) return;
        previewLine.setText(data.text);
        applyPreviewStyle();
        if (previewCond != null) {
            if (data.icon != null) {
                previewCond.setImageBitmap(data.icon);
                previewCond.setVisibility(View.VISIBLE);
            } else {
                previewCond.setVisibility(View.GONE);
            }
        }
        int sev = data.sev;
        if (previewAlert != null) {
            if (data.showAlert) {
                previewAlert.setText("\u25B2");
                previewAlert.setTextColor(AlertColors.forSeverity(sev));
                previewAlert.setVisibility(View.VISIBLE);
            } else {
                previewAlert.setVisibility(View.GONE);
            }
        }
        if (previewIconBox != null) {
            boolean anyCond = previewCond != null && previewCond.getVisibility() == View.VISIBLE;
            boolean anyAlert = previewAlert != null && previewAlert.getVisibility() == View.VISIBLE;
            previewIconBox.setVisibility(anyCond || anyAlert ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == 77) {
            Schedule.sync(this);
            if (RainNotifier.canNotify(this) && store.rainEnabled()) {
                BG.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            RainNotifier.check(getApplicationContext(), store, store.activeCity(), true);
                        } catch (RuntimeException ignored) {
                        }
                    }
                });
            }
            recreate();
        }
    }

    @Override
    protected void onDestroy() {
        previewGen++;
        if (pendingPreview != null) uiHandler.removeCallbacks(pendingPreview);
        pendingPreview = null;
        uiHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
