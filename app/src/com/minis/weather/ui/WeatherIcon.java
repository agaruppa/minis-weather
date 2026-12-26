package com.minis.weather.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.SparseArray;

import com.minis.weather.data.Wmo;

/**
 * 1.0.19: значки погоды на Canvas — растровый набор владельца (res/drawable-*\/cond_*.png,
 * см. tools/make_cond_icons.py). До 1.0.19 здесь рисовались фигуры кодом (кружки, линии,
 * молния) — плоские и в цвете палитры; теперь берётся готовый ЦВЕТНОЙ PNG и рисуется
 * квадратом size × size по центру (cx, cy).
 *
 * Paint вызывающего кода больше не задаёт цвет значка (он цветной) — параметр оставлен,
 * чтобы не менять сигнатуры в DailyView / HourlyChart / DayActivity.
 *
 * Ночных вариантов здесь нет: у почасовых точек (HourPoint) и дней (DayPoint) is_day не
 * хранится, поэтому в списке дней и на графике всегда дневные значки. Ночь учитывается
 * только там, где есть WeatherNow.isDay — виджет и превью в настройках.
 */
public final class WeatherIcon {

    private static Resources res;
    private static final SparseArray<Drawable> CACHE = new SparseArray<Drawable>();

    private WeatherIcon() {
    }

    /** Вызывается из App.onCreate: без ресурсов значок не нарисовать. */
    public static void init(Context ctx) {
        if (ctx == null) return;
        res = ctx.getResources();
        CACHE.clear();
    }

    /** Дневной значок группы WMO. */
    public static void draw(Canvas c, int group, float cx, float cy, float size, Paint p) {
        draw(c, group, true, cx, cy, size, p);
    }

    /** Значок группы WMO; isDay = false даёт ночные clear/cloudy_night для ясной и малооблачной. */
    public static void draw(Canvas c, int group, boolean isDay, float cx, float cy, float size, Paint p) {
        if (c == null || res == null || size <= 0f) return;
        Drawable d = drawable(Wmo.condDrawableForGroup(group, isDay));
        if (d == null) return;
        int side = Math.max(1, Math.round(size));
        int left = Math.round(cx - side / 2f);
        int top = Math.round(cy - side / 2f);
        d.setBounds(left, top, left + side, top + side);
        // цвет значка не трогаем (он цветной), но прозрачность кисти уважаем:
        // если вызывающий код притушил paint.setAlpha(...), значок тоже бледнеет
        int alpha = p == null ? 255 : p.getAlpha();
        if (alpha <= 0) return;
        if (alpha < 255) {
            int save = c.saveLayerAlpha(left, top, left + side, top + side, alpha);
            d.draw(c);
            c.restoreToCount(save);
        } else {
            d.draw(c);
        }
    }

    /** Рисунок из кэша (по одному Drawable на группу: их 12, память копеечная). */
    private static Drawable drawable(int resId) {
        if (resId == 0 || res == null) return null;
        Drawable d = CACHE.get(resId);
        if (d != null) return d;
        try {
            d = res.getDrawable(resId, null);
        } catch (RuntimeException e) {
            d = null;
        }
        if (d == null) return null;
        // 256 px источника в 20-24 dp слота: без фильтрации края рвутся
        if (d instanceof BitmapDrawable) {
            ((BitmapDrawable) d).setFilterBitmap(true);
        }
        CACHE.put(resId, d);
        return d;
    }
}
