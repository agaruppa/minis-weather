package com.minis.weather.ui;

import com.minis.weather.data.Models;

import java.text.SimpleDateFormat;
import java.util.ArrayList;

/**
 * 1.0.12: подпись дня и срез почасовых точек — чистая Java (без платформенных классов), поэтому
 * проверяется настоящими ассертами в SelfTest (секция 31). Одна и та же подпись в списке
 * 10 дней и в шапке экрана подробностей дня.
 */
public final class DayLabels {

    private DayLabels() {
    }

    /**
     * Подпись дня: index 0 → today, 1 → tomorrow, иначе — отформатированная дата
     * (out.format(in.parse(dateIso))). При ошибке разбора возвращается сама дата.
     */
    public static String label(int index, String dateIso, String today, String tomorrow,
                               SimpleDateFormat in, SimpleDateFormat out) {
        if (index == 0) return today;
        if (index == 1) return tomorrow;
        if (dateIso == null || in == null || out == null) return dateIso == null ? "" : dateIso;
        try {
            String d = dateIso.length() > 10 ? dateIso.substring(0, 10) : dateIso;
            return out.format(in.parse(d));
        } catch (Exception e) {
            return dateIso;
        }
    }

    /**
     * Почасовые точки одного дня: все HourPoint, у которых timeIso начинается с dateIso.
     * timezone=auto → время локальное для города, префикс совпадает с dateIso.
     * Пустой массив, если данных за этот день нет (никаких null).
     */
    public static Models.HourPoint[] hoursOfDay(Models.HourPoint[] all, String dateIso) {
        if (all == null || dateIso == null || dateIso.length() == 0) return new Models.HourPoint[0];
        String d = dateIso.length() > 10 ? dateIso.substring(0, 10) : dateIso;
        ArrayList<Models.HourPoint> out = new ArrayList<Models.HourPoint>();
        for (int i = 0; i < all.length; i++) {
            Models.HourPoint h = all[i];
            if (h != null && h.timeIso != null && h.timeIso.startsWith(d)) out.add(h);
        }
        return out.toArray(new Models.HourPoint[out.size()]);
    }
}
