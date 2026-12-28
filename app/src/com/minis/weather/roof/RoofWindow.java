package com.minis.weather.roof;

import com.minis.weather.data.Models;
import com.minis.weather.data.Parse;

import java.util.Locale;

/**
 * 1.0.16: «окно для работы на кровле» — ближайшие 24 часа почасового прогноза,
 * когда ПОРЫВЫ ветра ниже порога и осадки не мешают.
 *
 * Чистая Java (без android.*), поэтому логика проверяется юнит-тестом SelfTest.
 *
 * Данные — почасовой блок ответа Open-Meteo (см. Fetchers/Parse):
 * wind_gusts_10m (порывы, км/ч) и precipitation_probability (%).
 * Порывы запрошены в hourly с 1.0.16; если в кэше старый ответ без них,
 * Parse подставляет скорость ветра (порыв не может быть меньше средней скорости).
 */
public final class RoofWindow {

    /** Дефолт «Порывы до, км/ч». */
    public static final int DEFAULT_GUST_KMH = 30;
    /** Границы настройки «Порывы до, км/ч». */
    public static final int GUST_MIN_KMH = 5, GUST_MAX_KMH = 80;
    /** Дефолт «Осадки до, %» (вероятность осадков в час). */
    public static final int DEFAULT_PRECIP_PCT = 20;
    /** Горизонт поиска — ближайшие 24 часа почасового прогноза. */
    public static final int HORIZON_HOURS = 24;
    /** Дефолтные рабочие часы на улице (включительно с 07:00 до 19:00). */
    public static final int DEFAULT_WORK_START_H = 7;
    public static final int DEFAULT_WORK_END_H = 19;
    public static final int WORK_START_MIN_H = 0, WORK_START_MAX_H = 23;
    public static final int WORK_END_MIN_H = 1, WORK_END_MAX_H = 24;

    public static final int KIND_NONE = 0;
    public static final int KIND_NOW = 1;
    public static final int KIND_TODAY = 2;
    public static final int KIND_TOMORROW = 3;

    public static final int REASON_OK = 0;
    public static final int REASON_OUTSIDE_HOURS = 1;
    public static final int REASON_GUST = 2;
    public static final int REASON_PRECIP = 3;
    public static final int REASON_BOTH = 4;

    private RoofWindow() {
    }

    /** Результат проверки текущего часа: почему сейчас можно или нельзя работать. */
    public static final class NowStatus {
        public final int reason;
        public final double gustKmh;
        public final int precipPct;

        NowStatus(int reason, double gustKmh, int precipPct) {
            this.reason = reason;
            this.gustKmh = gustKmh;
            this.precipPct = precipPct;
        }
    }

    /** Результат поиска окна. startMin/endMin — минуты от полуночи дня начала окна. */
    public static final class Window {
        public final int kind;
        public final int startMin;
        public final int endMin;
        public final int startIdx;
        public final int endIdx;

        Window(int kind, int startMin, int endMin, int startIdx, int endIdx) {
            this.kind = kind;
            this.startMin = startMin;
            this.endMin = endMin;
            this.startIdx = startIdx;
            this.endIdx = endIdx;
        }

        public boolean ok() {
            return kind != KIND_NONE;
        }

        /** Длина окна в часах (0, если окна нет). */
        public int hours() {
            return kind == KIND_NONE ? 0 : (endMin - startMin) / 60;
        }
    }

    /** Шаблоны текста — снаружи, из ресурсов (ru/en), чтобы класс остался чистым. */
    public interface Labels {
        String now();

        String today(String from, String to);

        String tomorrow(String from, String to);

        String none();
    }

    /** Порыв для порога: если в данных порыва нет (старый кэш), берём скорость ветра. */
    public static double gustOf(Models.HourPoint h) {
        if (h == null) return Double.MAX_VALUE;
        return h.gustKmh > 0 ? h.gustKmh : h.windKmh;
    }

    /** Годится ли час: порывы не выше порога и вероятность осадков не выше порога. */
    public static boolean good(Models.HourPoint h, double gustMaxKmh, int precipMaxPct) {
        if (h == null) return false;
        return gustOf(h) <= gustMaxKmh && h.probPrecip <= precipMaxPct;
    }

    /** Попадает ли час суток (0..23) в заданный рабочий диапазон [startHour, endHour). */
    public static boolean inWorkHours(int hour, int startHour, int endHour) {
        if (startHour == endHour) return true;
        if (startHour <= 0 && endHour >= 24) return true;
        if (startHour < endHour) return hour >= startHour && hour < endHour;
        return hour >= startHour || hour < endHour;
    }

    /** Формат диапазона рабочих часов, например "07:00–19:00". */
    public static String hoursRange(int startHour, int endHour) {
        return String.format(Locale.US, "%02d:00\u2013%02d:00", startHour, endHour);
    }

    /** Индекс текущего часа в почасовом массиве. */
    public static int currentIndex(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec) {
        if (hourly == null || hourly.length == 0) return -1;
        // «сейчас» в локальном времени места: время в hourly — локальное без смещения
        long localNow = nowMs + utcOffsetSec * 1000L;
        int i0 = 0;
        boolean found = false;
        for (int i = 0; i < hourly.length; i++) {
            long t = Parse.parseIso(hourly[i].timeIso);
            if (t <= 0) continue;
            if (t <= localNow) {
                i0 = i;
                found = true;
            } else {
                break;
            }
        }
        return found ? i0 : 0;
    }

    /** Проверка текущего часа: почему сейчас можно или нельзя работать на улице. */
    public static NowStatus checkNow(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                                     double gustMaxKmh, int precipMaxPct,
                                     int workStartHour, int workEndHour) {
        int i0 = currentIndex(hourly, nowMs, utcOffsetSec);
        if (i0 < 0) return new NowStatus(REASON_OK, 0, 0);
        Models.HourPoint h = hourly[i0];
        double g = gustOf(h);
        int p = h != null ? h.probPrecip : 0;
        int hr = h != null ? minuteOfDay(h.timeIso) / 60 : 0;
        if (!inWorkHours(hr, workStartHour, workEndHour)) {
            return new NowStatus(REASON_OUTSIDE_HOURS, g, p);
        }
        boolean gustBad = g > gustMaxKmh;
        boolean precipBad = p > precipMaxPct;
        int reason = gustBad && precipBad ? REASON_BOTH
                : (gustBad ? REASON_GUST : (precipBad ? REASON_PRECIP : REASON_OK));
        return new NowStatus(reason, g, p);
    }

    /**
     * Первое непрерывное окно в ближайшие 24 часа, начиная с текущего часа (без ограничения часов).
     * Возвращает KIND_NONE, если ни один час не подходит.
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct) {
        return find(hourly, nowMs, utcOffsetSec, gustMaxKmh, precipMaxPct, 0, 24);
    }

    /**
     * Первое непрерывное окно в ближайшие 24 часа в пределах рабочих часов [workStartHour, workEndHour).
     * Если окно найдено в рабочие часы, его конец не обрезается ровно на 24-м часе, а доходит до конца
     * непрерывного отрезка в тот же рабочий день.
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct,
                              int workStartHour, int workEndHour) {
        int i0 = currentIndex(hourly, nowMs, utcOffsetSec);
        if (i0 < 0) return new Window(KIND_NONE, 0, 0, -1, -1);
        boolean allDay = (workStartHour == workEndHour) || (workStartHour <= 0 && workEndHour >= 24);
        int lastStart = Math.min(hourly.length - 1, i0 + HORIZON_HOURS - 1);
        int runStart = -1, runEnd = -1;
        for (int i = i0; i <= lastStart; i++) {
            int hr = hourly[i] != null ? minuteOfDay(hourly[i].timeIso) / 60 : 0;
            if (inWorkHours(hr, workStartHour, workEndHour) && good(hourly[i], gustMaxKmh, precipMaxPct)) {
                runStart = i;
                runEnd = i;
                break;
            }
        }
        if (runStart < 0) return new Window(KIND_NONE, 0, 0, -1, -1);
        String startIso = hourly[runStart].timeIso;
        int maxEnd = allDay ? lastStart : Math.min(hourly.length - 1, runStart + HORIZON_HOURS - 1);
        for (int i = runStart + 1; i <= maxEnd; i++) {
            Models.HourPoint h = hourly[i];
            if (h == null) break;
            int hr = minuteOfDay(h.timeIso) / 60;
            if (!allDay && workStartHour < workEndHour && dayDiff(startIso, h.timeIso) != 0) break;
            if (inWorkHours(hr, workStartHour, workEndHour) && good(h, gustMaxKmh, precipMaxPct)) {
                runEnd = i;
            } else {
                break;
            }
        }
        String todayIso = hourly[i0].timeIso;
        int days = dayDiff(todayIso, startIso);
        int startMin = days * 1440 + minuteOfDay(startIso);
        int endMin = startMin + (runEnd - runStart + 1) * 60;
        int kind = runStart == i0 ? KIND_NOW : (days <= 0 ? KIND_TODAY : KIND_TOMORROW);
        return new Window(kind, startMin, endMin, runStart, runEnd);
    }

    /** Время окончания окна ("15:00", "24:00"). */
    public static String endHm(Window w) {
        if (w == null || w.kind == KIND_NONE) return "";
        return (w.endMin % 1440) == 0 ? "24:00" : hm(w.endMin);
    }

    /** "14:00"; минуты за пределами суток сворачиваются в 00:00–23:59. */
    public static String hm(int minutesOfDay) {
        int m = ((minutesOfDay % 1440) + 1440) % 1440;
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    /** Человеческий текст плашки. */
    public static String format(Window w, Labels l) {
        if (w == null || w.kind == KIND_NONE) return l.none();
        if (w.kind == KIND_NOW) return l.now();
        String from = hm(w.startMin);
        String to = (w.endMin % 1440) == 0 ? "24:00" : hm(w.endMin);
        if (w.kind == KIND_TODAY) return l.today(from, to);
        return l.tomorrow(from, to);
    }

    /** Минуты от полуночи по локальной метке часа "YYYY-MM-DDTHH:MM". */
    static int minuteOfDay(String iso) {
        if (iso == null || iso.length() < 16) return 0;
        try {
            int h = Integer.parseInt(iso.substring(11, 13));
            int m = Integer.parseInt(iso.substring(14, 16));
            return h * 60 + m;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Разница в сутках между датами двух локальных меток. */
    static int dayDiff(String fromIso, String toIso) {
        if (fromIso == null || toIso == null || fromIso.length() < 10 || toIso.length() < 10) return 0;
        long a = Parse.parseIso(fromIso.substring(0, 10));
        long b = Parse.parseIso(toIso.substring(0, 10));
        if (a <= 0 || b <= 0) return 0;
        return (int) Math.round((b - a) / 86400000.0);
    }
}
