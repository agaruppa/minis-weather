package com.minis.weather;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.minis.weather.App;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Models;
import com.minis.weather.data.Store;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.ui.Radii;
import com.minis.weather.ui.ButtonSpec;
import com.minis.weather.ui.Buttons;
import com.minis.weather.ui.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Поиск и добавление городов: до 5 + текущее местоположение (DESIGN.md 6.3). */
public class CityPickerActivity extends Activity {

    private static final int MAX_CITIES = 5;

    private Store store;
    private Palette palette;
    private LinearLayout content;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pending;

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(com.minis.weather.theme.AppFont.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        palette = ThemeManager.resolve(this, store);
        // 1.0.10: полярность окна — из палитры ДО отрисовки (в теме нет статических цветов)
        Ui.applyWindowTheme(this, palette);
        setContentView(R.layout.activity_city);
        Ui.applyWindow(this, palette);
        // 1.0.21 (ревизия №3): шапка — EDGE_TOP, список — EDGE_BOTTOM (образец MapActivity)
        Ui.applyInsets(findViewById(R.id.cityHeader), Ui.EDGE_TOP);
        Ui.applyInsets(findViewById(R.id.cityScroll), Ui.EDGE_BOTTOM);
        // 1.0.9: разметка без статических цветов — красим экран палитрой
        Ui.tint(findViewById(android.R.id.content), palette);
        content = findViewById(R.id.cityContent);
        TextView title = findViewById(R.id.cityTitle);
        if (title != null) {
            title.setTextSize(22f);
            title.setTypeface(com.minis.weather.theme.AppFont.typeface(this), android.graphics.Typeface.BOLD);
        }
        View back = findViewById(R.id.cityBack);
        Ui.styleBackButton(back, palette);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        final EditText search = findViewById(R.id.citySearch);
        search.setTextColor(palette.text);
        search.setHintTextColor(palette.muted);
        search.setBackground(Ui.round(palette.surfaceVariant, 16f, this));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b2, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                final String q = s.toString().trim();
                if (pending != null) handler.removeCallbacks(pending);
                if (q.length() < 2) {
                    showList(null);
                    return;
                }
                pending = new Runnable() {
                    @Override
                    public void run() {
                        App.pool().execute(new Runnable() {
                            @Override
                            public void run() {
                                final Models.City[] res = Fetchers.search(store, q,
                                        Locale.getDefault().getLanguage());
                                App.runUi(CityPickerActivity.this, new Runnable() {
                                    @Override
                                    public void run() {
                                        showList(res);
                                    }
                                });
                            }
                        });
                    }
                };
                handler.postDelayed(pending, 350);
            }
        });
        showList(null);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && store != null) Ui.applyFullscreen(this, store.fullscreen());
    }

    private void showList(Models.City[] found) {
        content.removeAllViews();

        // текущее местоположение
        LinearLayout cur = Ui.card(this, palette);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(this, palette, R.string.city_current, 16f, palette.text, true);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        // 1.0.20: галочка у активного (текущее местоположение), тап по строке — активировать
        TextView curCheck = Ui.text(this, palette, 0, 18f, palette.accentOn(palette.surface), true);
        curCheck.setText(store.isActiveCurrent() ? "\u2713" : "");
        curCheck.setMinWidth(Ui.dp(this, 24));
        curCheck.setGravity(Gravity.CENTER);
        row.addView(curCheck);
        final com.minis.weather.ui.M3Switch sw = new com.minis.weather.ui.M3Switch(this, palette);
        sw.setChecked(store.useLocation(), false);
        sw.setListener(new com.minis.weather.ui.M3Switch.Listener() {
            @Override
            public void onCheckedChanged(boolean checked) {
                store.setUseLocation(checked);
                if (checked) {
                    com.minis.weather.location.Locator.locate(CityPickerActivity.this, store);
                }
            }
        });
        row.addView(sw);
        row.setClickable(true);
        row.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 1.0.20: тап по строке делает текущее местоположение активным
                store.setUseLocation(true);
                com.minis.weather.location.Locator.locate(CityPickerActivity.this, store);
                showList(null);
            }
        });
        cur.addView(row);
        content.addView(cur);
        content.addView(Ui.spacer(this, 8));

        if (found != null) {
            content.addView(Ui.sectionTitle(this, palette, R.string.city_search_hint));
            if (found.length == 0) {
                TextView none = Ui.text(this, palette, R.string.city_search_empty, 14f, palette.muted, false);
                content.addView(none);
            }
            for (int i = 0; i < found.length; i++) {
                final Models.City c = found[i];
                TextView t = Ui.text(this, palette, 0, 15f, palette.text, false);
                t.setText(c.displayName() + (c.country.length() > 0 ? " (" + c.country + ")" : "") + "   +");
                t.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
                // 1.0.13: радиус кнопки — из настройки «Скругление кнопок», зона 48dp
                Ui.touch(t, palette, palette.surface, com.minis.weather.ui.Radii.buttonDp());
                t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        addCity(c);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, Ui.dp(this, 6));
                content.addView(t, lp);
            }
            content.addView(Ui.spacer(this, 8));
        }

        // сохранённые города
        content.addView(Ui.sectionTitle(this, palette, R.string.city_add));
        List<Models.City> list = store.cities();
        if (list.isEmpty()) {
            content.addView(Ui.text(this, palette, R.string.city_none, 14f, palette.muted, false));
        }
        for (int i = 0; i < list.size(); i++) {
            final Models.City c = list.get(i);
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            final boolean active = store.isActiveCity(c);
            r.setBackground(Ui.round(palette.surface, com.minis.weather.ui.Radii.SMALL_DP, this));
            r.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            r.setMinimumHeight(Ui.dp(this, Ui.TOUCH_DP));
            // 1.0.20: галочка у активного города (решение владельца)
            TextView check = Ui.text(this, palette, 0, 18f, palette.accentOn(palette.surface), true);
            check.setText(active ? "\u2713" : "");
            check.setMinWidth(Ui.dp(this, 24));
            check.setGravity(Gravity.CENTER);
            r.addView(check);
            TextView n = Ui.text(this, palette, 0, 15f, palette.text, active);
            n.setText(c.displayName());
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = Ui.dp(this, 6);
            r.addView(n, nlp);
            // 1.0.20: «Удалить» — иконка корзины (без текста), зона нажатия 48×48
            android.widget.ImageView del = new android.widget.ImageView(this);
            del.setImageResource(R.drawable.ic_trash);
            del.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            del.setColorFilter(palette.muted);
            del.setContentDescription(getString(R.string.city_remove));
            del.setBackground(Ui.rippleBg((palette.text & 0x00FFFFFF) | 0x33000000,
                    palette.surface, com.minis.weather.ui.Radii.buttonDp(), this));
            del.setMinimumHeight(Ui.dp(this, Ui.TOUCH_DP));
            del.setMinimumWidth(Ui.dp(this, Ui.TOUCH_DP));
            del.setClickable(true);
            del.setFocusable(true);
            // 1.0.20: тап по строке (кроме корзины) делает город активным
            r.setClickable(true);
            r.setFocusable(true);
            r.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    store.setActiveCity(c);
                    showList(null);
                }
            });
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<Models.City> l = store.cities();
                    for (int k = 0; k < l.size(); k++) {
                        if (l.get(k).id == c.id) {
                            l.remove(k);
                            break;
                        }
                    }
                    store.setCities(l);
                    // кэш удалённого города больше не нужен — освобождаем место
                    store.cacheRemoveCity(c.key());
                    showList(null);
                }
            });
            r.addView(del);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, Ui.dp(this, 6));
            content.addView(r, lp);
        }
        if (list.size() >= MAX_CITIES) {
            TextView lim = Ui.text(this, palette, R.string.city_limit, 13f, palette.muted, false);
            lim.setPadding(0, Ui.dp(this, 6), 0, 0);
            content.addView(lim);
        }
    }

    private void addCity(Models.City c) {
        List<Models.City> list = new ArrayList<Models.City>(store.cities());
        for (Models.City e : list) {
            if (e.id == c.id) {
                showList(null);
                return;
            }
        }
        if (list.size() >= MAX_CITIES) {
            android.widget.Toast.makeText(this, R.string.city_limit, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        list.add(c);
        store.setCities(list);
        if (store.useLocation()) store.setUseLocation(false);
        showList(null);
    }
}
