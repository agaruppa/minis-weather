package com.minis.weather.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import com.minis.weather.data.Wmo;

/**
 * 1.0.19: иконка состояния виджета — растровый набор владельца (res/drawable-*\/cond_*.png,
 * 12 значков, см. tools/make_cond_icons.py). Раньше здесь рисовался векторный глиф
 * векторный глиф из res/drawable (в 1.0.19 удалены), выкрашенный в цвет темы; теперь значок
 * ЦВЕТНОЙ и НЕ тонируется — палитра
 * лончера к нему не применяется (в виджете он кладётся готовым Bitmap в ImageView).
 *
 * Размер битмапа = ровно пиксели экрана: слот dp × density × масштаб иконки (pxFor), поэтому
 * в ImageView он ложится 1:1, без мыла от растяжения. Источник — PNG 256 px в
 * drawable-xxxhdpi (64 dp), на плотности 2.75× это ~176 px против ~139 px слота: запас
 * на увеличение масштаба до 150 % есть, вниз масштабируется с фильтрацией.
 *
 * Выступ/прозрачность/сдвиг текста остались в WidgetIcon и WeatherWidget — здесь только
 * картинка.
 */
public final class WidgetIconDraw {

    /**
     * 1.0.20: предел стороны битмапа, px: 768 (было 512). При 250 % на xxxhdpi
     * (density 3.5) слот 44dp × 2.5 = 110dp ≈ 385 px, на плотности 4.0 — 440 px;
     * 512 уже резало верх диапазона, 768 даёт запас.
     */
    public static final int MAX_PX = 768;
    /** Меньше этого не рисуем (битмап 0×0 — Invalid). */
    public static final int MIN_PX = 16;

    private WidgetIconDraw() {
    }

    /** 1.0.19: ресурс значка состояния по коду WMO и признаку дня (ночью — clear/cloudy_night). */
    public static int iconRes(int weatherCode, boolean isDay) {
        return Wmo.condDrawable(weatherCode, isDay);
    }

    /**
     * Сторона битмапа для слота slotDp при плотности density и масштабе scale (1.00..2.50):
     * ровно столько пикселей, сколько займёт иконка на экране.
     */
    public static int pxFor(int slotDp, float density, float scale) {
        float s = scale <= 0f ? 1f : scale;
        int px = Math.round(slotDp * density * s);
        if (px < MIN_PX) px = MIN_PX;
        if (px > MAX_PX) px = MAX_PX;
        return px;
    }

    /** Квадратный битмап px × px с иконкой состояния по коду WMO (1.0.19: цветной PNG). */
    public static Bitmap render(Context ctx, int weatherCode, boolean isDay, int px) {
        return renderRes(ctx, iconRes(weatherCode, isDay), px);
    }

    /** Квадратный битмап px × px из растрового ресурса cond_*. */
    public static Bitmap renderRes(Context ctx, int resId, int px) {
        int size = px < MIN_PX ? MIN_PX : (px > MAX_PX ? MAX_PX : px);
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Drawable d = null;
        try {
            d = ctx.getResources().getDrawable(resId, null);
        } catch (RuntimeException ignored) {
        }
        if (d != null) {
            // фильтрация обязательна: 256 px источника в ~139 px слота без неё дают рваные края
            if (d instanceof BitmapDrawable) {
                ((BitmapDrawable) d).setFilterBitmap(true);
            }
            d.setBounds(0, 0, size, size);
            d.draw(c);
        }
        return bm;
    }
}
