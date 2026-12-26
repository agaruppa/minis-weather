package com.minis.weather.widget;

import com.minis.weather.R;
import com.minis.weather.data.Fmt;
import com.minis.weather.data.Models;
import com.minis.weather.data.Wmo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Сборка текста виджета (DESIGN.md 4.8). Чистая Java: строки приходят через
 * интерфейс Labels (в приложении — Context.getString), поэтому текст виджета
 * проверяется юнит-тестом без устройства.
 */
public final class WidgetRender {

    /** Порядок полей виджета (как в DESIGN.md 4.8). */
    public static final String[] FIELDS = {
            "temp", "feels", "cond", "hilo", "wind", "precip", "humidity", "aqhi", "alerts"};

    /** По умолчанию включены: температура, условия, макс/мин, значок предупреждения. */
    public static boolean isDefault(String field) {
        return "temp".equals(field) || "cond".equals(field) || "hilo".equals(field) || "alerts".equals(field);
    }

    public interface Labels {
        String get(int resId);
    }

    /**
     * 1.0.14: значки перед значениями осадков и влажности — владелец не понимал,
     * что за число стоит в строке («0 mm», «74%»). Один символ + пробел:
     * «☂ 0 mm», «≋ 74%».
     *
     * ПОЧЕМУ НЕ ☔ (U+2614) и не 💧 (U+1F4A7): это цветные эмодзи. На устройстве
     * владельца (Android 16, SDK 36) в /system/etc/fonts.xml текстовые шрифты идут
     * раньше NotoColorEmoji, а в NotoSansSymbols-Regular-Subsetted.ttf (обычный
     * контурный шрифт, без цветных таблиц) этих двух кодов НЕТ — значит их берёт
     * NotoColorEmoji, и они рисуются цветными, выбиваясь из текста.
     * Выбранные коды, наоборот, ЕСТЬ в NotoSansSymbols-Regular-Subsetted.ttf
     * (проверено по cmap: U+2602 advance 0.804em, U+224B advance 0.572em) —
     * это контурные глифы, они красятся цветом Paint, т.е. цветом текста (ink):
     *  - ☂ U+2602 UMBRELLA — текстовая презентация по умолчанию (Emoji_Presentation=No),
     *    к ней добавлен селектор VS15 (U+FE0E) для явного требования текстового вида;
     *    в шрифте нет UVS-таблицы (cmap format 14 пуст), поэтому VS15 — невидимый
     *    default-ignorable символ и на отрисовку не влияет;
     *  - ≋ U+224B TRIPLE TILDE — «волны/влага», обычный математический символ,
     *    эмодзи-свойств не имеет вовсе.
     * В Bitmap виджета (textBitmap) шрифт лончера может не иметь этих глифов —
     * тогда Minikin добирает их из системной цепочки (NotoSansSymbols), и цвет
     * всё равно остаётся ink: цветного глифа в цепочке для этих кодов нет.
     */
    public static final String ICON_PRECIP = "\u2602\uFE0E"; // ☂ U+2602 + VS15 — осадки, монохром
    public static final String ICON_HUMIDITY = "\u224B";     // ≋ U+224B — влажность, монохром
    /** Разделитель «значок + пробел + значение». */
    public static final String ICON_SEP = " ";

    private WidgetRender() {
    }

    private static String fmt(Labels l, int resId, Object... args) {
        String tpl = l.get(resId);
        try {
            return String.format(Locale.US, tpl, args);
        } catch (RuntimeException e) {
            return tpl;
        }
    }

    /**
     * 1.0.8: годится ли прогноз для показа. Кэш без блока current (tempC = NaN) или
     * без дневных значений — «протухший»: виджет обязан его перезапросить, иначе
     * на экране остаётся прочерк «—» (Fmt.tempFull(NaN) = "—").
     */
    public static boolean isUsable(Models.Forecast f) {
        if (f == null || f.now == null) return false;
        if (Double.isNaN(f.now.tempC)) return false;
        return true;
    }

    /**
     * 1.0.8: есть ли в готовой строке что показать. «—», «— / —», «· —» и пустая
     * строка данными не считаются — тогда виджет подставляет имя города.
     */
    public static boolean hasContent(String text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == ' ' || ch == '\u00B7' || ch == '\u2014' || ch == '\u2013' || ch == '-' || ch == '/') continue;
            return true;
        }
        return false;
    }

    /**
     * 1.0.11: пара {подложка, цвет текста} виджета. Виджет лежит на обоях лончера,
     * поэтому контраст гарантируется только тогда, когда палитра взята у лончера
     * (его bg = фон виджета, подложка 0 = прозрачный). Без снимка лончера виджет
     * рисует свою подложку цветом bg — текст виден в любой полярности и на любых обоях.
     * Цвет текста — ThemeRules.widgetInk: контраст к фону всегда >= 3.0.
     */
    public static int[] widgetColors(int bg, int text, boolean launcherOk) {
        return new int[]{
                com.minis.weather.theme.ThemeRules.widgetBg(bg, launcherOk),
                com.minis.weather.theme.ThemeRules.widgetInk(bg, text)};
    }

    public static String build(Models.Forecast f, Models.Aqhi aqhi, Models.Alerts alerts,
                               String units, boolean[] on, Labels labels) {
        if (f == null) return labels.get(R.string.loading);
        Models.WeatherNow n = f.now;
        List<String> parts = new ArrayList<String>();
        // предупреждение в тексте НЕ дублируем: его показывает только значок alertIcon (PNG)
        if (on[0]) parts.add(Fmt.tempFull(n.tempC, units));
        if (on[1]) parts.add(fmt(labels, R.string.feels_like, Fmt.temp(n.feelsC, units)));
        if (on[2]) parts.add(labels.get(Wmo.shortRes(n.weatherCode)));
        if (on[3] && f.daily != null && f.daily.length > 0) {
            parts.add(fmt(labels, R.string.hi_lo,
                    Fmt.temp(f.daily[0].tMax, units), Fmt.temp(f.daily[0].tMin, units)));
        }
        if (on[4]) parts.add(Fmt.wind(n.windKmh, units) + " " + Fmt.compass(n.windDirDeg));
        // 1.0.14: перед осадками и влажностью — условный значок в один символ
        if (on[5]) parts.add(ICON_PRECIP + ICON_SEP + Fmt.precip(n.precipMm, units));
        if (on[6]) parts.add(ICON_HUMIDITY + ICON_SEP + n.humidity + "%");
        if (on[7] && aqhi != null) parts.add("AQHI " + Fmt.num1(aqhi.value));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) b.append(" \u00B7 ");
            b.append(parts.get(i));
        }
        return b.toString();
    }
}
