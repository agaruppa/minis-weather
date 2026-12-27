package com.minis.weather;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.minis.weather.App;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Models;
import com.minis.weather.data.Store;
import com.minis.weather.theme.Palette;
import com.minis.weather.theme.ThemeManager;
import com.minis.weather.ui.Ui;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Полный текст предупреждений ECCC (DESIGN.md 6.2). */
public class AlertActivity extends Activity {

    private Store store;
    private Palette palette;
    private LinearLayout content;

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
        setContentView(R.layout.activity_alert);
        Ui.applyWindow(this, palette);
        // 1.0.21 (ревизия №3): шапка — EDGE_TOP, текст — EDGE_BOTTOM (образец MapActivity)
        Ui.applyInsets(findViewById(R.id.alertHeader), Ui.EDGE_TOP);
        Ui.applyInsets(findViewById(R.id.alertScroll), Ui.EDGE_BOTTOM);
        // 1.0.9: разметка без статических цветов — красим экран палитрой
        Ui.tint(findViewById(android.R.id.content), palette);
        content = findViewById(R.id.alertContent);
        TextView headerTitle = findViewById(R.id.alertTitle);
        if (headerTitle != null) {
            headerTitle.setTextSize(22f);
            headerTitle.setTypeface(com.minis.weather.theme.AppFont.typeface(this), android.graphics.Typeface.BOLD);
        }
        View closeBtn = findViewById(R.id.alertClose);
        Ui.styleBackButton(closeBtn, palette);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        final Models.City city = store.activeCity();
        if (city != null && city.current) {
            double[] ll = store.lastLocation();
            if (ll != null) {
                city.lat = ll[0];
                city.lon = ll[1];
            }
        }
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                final Models.Alerts a = city == null ? null : Fetchers.alerts(store, city, false);
                App.runUi(AlertActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        render(a);
                    }
                });
            }
        });
    }

    /** Тип предупреждения по-русски/по-английски (сам текст ECCC не переводим). */
    private String typeLabel(String type) {
        int k = com.minis.weather.theme.AlertLabels.key(type);
        if (k == 3) return getString(R.string.alert_type_warning);
        if (k == 2) return getString(R.string.alert_type_watch);
        if (k == 1) return getString(R.string.alert_type_statement);
        return "";
    }

    private void render(Models.Alerts a) {
        content.removeAllViews();
        if (a == null || a.items.length == 0) {
            TextView t = Ui.text(this, palette, R.string.alert_none, 16f, palette.muted, false);
            content.addView(t);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault());
        for (int i = 0; i < a.items.length; i++) {
            Models.AlertItem it = a.items[i];
            LinearLayout card = Ui.card(this, palette);
            int sev = MainActivity.severityColor(it.type);
            TextView title = Ui.text(this, palette, 0, 17f, palette.text, true);
            // заголовок: локализованный ТИП + название (текст предупреждения остаётся английским)
            title.setText("\u26A0  " + typeLabel(it.type) + " \u2014 " + it.nameEn);
            card.addView(title);

            TextView meta = Ui.text(this, palette, 0, 13f, palette.muted, false);
            meta.setText(getString(R.string.alert_type) + ": " + it.type
                    + (it.status.length() > 0 ? "  \u00B7  " + it.status : "")
                    + "\n" + getString(R.string.alert_issued) + ": "
                    + fmt.format(new Date(it.publishedAt))
                    + "\n" + getString(R.string.alert_expires) + ": "
                    + fmt.format(new Date(it.expiresAt))
                    + (it.featureName.length() > 0 ? "\n" + getString(R.string.alert_zone) + ": " + it.featureName : ""));
            meta.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            card.addView(meta);

            View bar = new View(this);
            bar.setBackgroundColor(sev);
            card.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 3)));

            TextView body = Ui.text(this, palette, 0, 15f, palette.text, false);
            body.setText(it.textEn);
            body.setLineSpacing(Ui.dp(this, 2), 1f);
            body.setPadding(0, Ui.dp(this, 8), 0, 0);
            card.addView(body);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, Ui.dp(this, 12));
            content.addView(card, lp);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && store != null) Ui.applyFullscreen(this, store.fullscreen());
    }
}
