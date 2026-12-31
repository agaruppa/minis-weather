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
    /** Дефолт «Температура от / до, °C». */
    public static final int DEFAULT_TEMP_MIN_C = -10;
    public static final int DEFAULT_TEMP_MAX_C = 35;
    /** Дефолт «Ощущается от / до, °C». */
    public static final int DEFAULT_FEELS_MIN_C = -15;
    public static final int DEFAULT_FEELS_MAX_C = 38;
    /** Границы нижних порогов температуры и «Ощущается», °C. */
    public static final int TEMP_MIN_C = -40, TEMP_MAX_C = 30;
    /** Границы верхних порогов температуры и «Ощущается», °C. */
    public static final int TEMP_HIGH_MIN_C = 10, TEMP_HIGH_MAX_C = 55;
    /** Пороги, отключающие фильтрацию по температуре в перегрузках без температурных лимитов. */
    public static final double NO_TEMP_LIMIT = -1000.0;
    public static final double NO_TEMP_HIGH_LIMIT = 1000.0;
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
    public static final int REASON_TEMP = 5;
    public static final int REASON_FEELS = 6;
    public static final int REASON_MULTI = 7;

    private RoofWindow() {
    }

    /** Результат проверки текущего часа: почему сейчас можно или нельзя работать. */
    public static final class NowStatus {
        public final int reason;
        public final double gustKmh;
        public final int precipPct;
        public final double tempC;
        public final double feelsC;
        public final boolean gustBad;
        public final boolean precipBad;
        public final boolean tempBad;
        public final boolean feelsBad;
        public final boolean tempLowBad;
        public final boolean tempHighBad;
        public final boolean feelsLowBad;
        public final boolean feelsHighBad;

        NowStatus(int reason, double gustKmh, int precipPct, double tempC, double feelsC,
                  boolean gustBad, boolean precipBad,
                  boolean tempLowBad, boolean tempHighBad,
                  boolean feelsLowBad, boolean feelsHighBad) {
            this.reason = reason;
            this.gustKmh = gustKmh;
            this.precipPct = precipPct;
            this.tempC = tempC;
            this.feelsC = feelsC;
            this.gustBad = gustBad;
            this.precipBad = precipBad;
            this.tempLowBad = tempLowBad;
            this.tempHighBad = tempHighBad;
            this.feelsLowBad = feelsLowBad;
            this.feelsHighBad = feelsHighBad;
            this.tempBad = tempLowBad || tempHighBad;
            this.feelsBad = feelsLowBad || feelsHighBad;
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

    /** Ощущаемая температура для порога: если в старом кэше её нет, берём фактическую. */
    public static double feelsOf(Models.HourPoint h) {
        if (h == null) return Double.NaN;
        return Double.isNaN(h.feelsC) ? h.tempC : h.feelsC;
    }

    /** Годится ли час: порывы не выше порога и вероятность осадков не выше порога. */
    public static boolean good(Models.HourPoint h, double gustMaxKmh, int precipMaxPct) {
        if (h == null) return false;
        return gustOf(h) <= gustMaxKmh && h.probPrecip <= precipMaxPct;
    }

    /** Годится ли час с учётом нижних порогов температуры и «ощущается как». */
    public static boolean good(Models.HourPoint h, double gustMaxKmh, int precipMaxPct,
                               double tempMinC, double feelsMinC) {
        return good(h, gustMaxKmh, precipMaxPct, tempMinC, NO_TEMP_HIGH_LIMIT,
                feelsMinC, NO_TEMP_HIGH_LIMIT);
    }

    /** Годится ли час с учётом порывов, осадков, диапазонов температуры и «ощущается как». */
    public static boolean good(Models.HourPoint h, double gustMaxKmh, int precipMaxPct,
                               double tempMinC, double tempMaxC,
                               double feelsMinC, double feelsMaxC) {
        if (!good(h, gustMaxKmh, precipMaxPct)) return false;
        if (!Double.isNaN(h.tempC) && (h.tempC < tempMinC || h.tempC > tempMaxC)) return false;
        double feels = feelsOf(h);
        if (!Double.isNaN(feels) && (feels < feelsMinC || feels > feelsMaxC)) return false;
        return true;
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

    /** Проверка текущего часа (без температурных порогов — для обратной совместимости). */
    public static NowStatus checkNow(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                                     double gustMaxKmh, int precipMaxPct,
                                     int workStartHour, int workEndHour) {
        return checkNow(hourly, nowMs, utcOffsetSec, gustMaxKmh, precipMaxPct,
                workStartHour, workEndHour, NO_TEMP_LIMIT, NO_TEMP_HIGH_LIMIT,
                NO_TEMP_LIMIT, NO_TEMP_HIGH_LIMIT);
    }

    /** Проверка текущего часа (только с нижними температурными порогами). */
    public static NowStatus checkNow(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                                     double gustMaxKmh, int precipMaxPct,
                                     int workStartHour, int workEndHour,
                                     double tempMinC, double feelsMinC) {
        return checkNow(hourly, nowMs, utcOffsetSec, gustMaxKmh, precipMaxPct,
                workStartHour, workEndHour, tempMinC, NO_TEMP_HIGH_LIMIT,
                feelsMinC, NO_TEMP_HIGH_LIMIT);
    }

    /** Проверка текущего часа: почему сейчас можно или нельзя работать на улице. */
    public static NowStatus checkNow(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                                     double gustMaxKmh, int precipMaxPct,
                                     int workStartHour, int workEndHour,
                                     double tempMinC, double tempMaxC,
                                     double feelsMinC, double feelsMaxC) {
        int i0 = currentIndex(hourly, nowMs, utcOffsetSec);
        if (i0 < 0) {
            return new NowStatus(REASON_OK, 0, 0, Double.NaN, Double.NaN,
                    false, false, false, false, false, false);
        }
        Models.HourPoint h = hourly[i0];
        double g = gustOf(h);
        int p = h != null ? h.probPrecip : 0;
        double t = h != null ? h.tempC : Double.NaN;
        double fl = feelsOf(h);
        int hr = h != null ? minuteOfDay(h.timeIso) / 60 : 0;
        if (!inWorkHours(hr, workStartHour, workEndHour)) {
            return new NowStatus(REASON_OUTSIDE_HOURS, g, p, t, fl,
                    false, false, false, false, false, false);
        }
        boolean gustBad = g > gustMaxKmh;
        boolean precipBad = p > precipMaxPct;
        boolean tempLowBad = !Double.isNaN(t) && t < tempMinC;
        boolean tempHighBad = !Double.isNaN(t) && t > tempMaxC;
        boolean feelsLowBad = !Double.isNaN(fl) && fl < feelsMinC;
        boolean feelsHighBad = !Double.isNaN(fl) && fl > feelsMaxC;
        boolean tempBad = tempLowBad || tempHighBad;
        boolean feelsBad = feelsLowBad || feelsHighBad;
        int badCount = (gustBad ? 1 : 0) + (precipBad ? 1 : 0) + (tempBad ? 1 : 0) + (feelsBad ? 1 : 0);
        int reason;
        if (badCount == 0) {
            reason = REASON_OK;
        } else if (badCount == 1) {
            reason = gustBad ? REASON_GUST
                    : (precipBad ? REASON_PRECIP : (tempBad ? REASON_TEMP : REASON_FEELS));
        } else if (badCount == 2 && gustBad && precipBad) {
            reason = REASON_BOTH;
        } else {
            reason = REASON_MULTI;
        }
        return new NowStatus(reason, g, p, t, fl, gustBad, precipBad,
                tempLowBad, tempHighBad, feelsLowBad, feelsHighBad);
    }

    /**
     * Первое непрерывное окно в ближайшие 24 часа, начиная с текущего часа (без ограничения часов и температуры).
     * Возвращает KIND_NONE, если ни один час не подходит.
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct) {
        return find(hourly, nowMs, utcOffsetSec, gustMaxKmh, precipMaxPct, 0, 24,
                NO_TEMP_LIMIT, NO_TEMP_HIGH_LIMIT, NO_TEMP_LIMIT, NO_TEMP_HIGH_LIMIT);
    }

    /**
     * Первое непрерывное окно в ближайшие 24 часа в пределах рабочих часов (без ограничения температуры).
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct,
                              int workStartHour, int workEndHour) {
        return find(hourly, nowMs, utcOffsetSec, gustMaxKmh, precipMaxPct,
                workStartHour, workEndHour, NO_TEMP_LIMIT, NO_TEMP_HIGH_LIMIT,
                NO_TEMP_LIMIT, NO_TEMP_HIGH_LIMIT);
    }

    /**
     * Первое непрерывное окно в ближайшие 24 часа в пределах рабочих часов с нижними порогами температуры.
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct,
                              int workStartHour, int workEndHour,
                              double tempMinC, double feelsMinC) {
        return find(hourly, nowMs, utcOffsetSec, gustMaxKmh, precipMaxPct,
                workStartHour, workEndHour, tempMinC, NO_TEMP_HIGH_LIMIT,
                feelsMinC, NO_TEMP_HIGH_LIMIT);
    }

    /**
     * Первое непрерывное окно в ближайшие 24 часа в пределах рабочих часов [workStartHour, workEndHour)
     * с учётом порывов, вероятности осадков, диапазонов температуры и «ощущается как».
     * Если окно найдено в рабочие часы, его конец не обрезается ровно на 24-м часе, а доходит до конца
     * непрерывного отрезка в тот же рабочий день.
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct,
                              int workStartHour, int workEndHour,
                              double tempMinC, double tempMaxC,
                              double feelsMinC, double feelsMaxC) {
        int i0 = currentIndex(hourly, nowMs, utcOffsetSec);
        if (i0 < 0) return new Window(KIND_NONE, 0, 0, -1, -1);
        boolean allDay = (workStartHour == workEndHour) || (workStartHour <= 0 && workEndHour >= 24);
        int lastStart = Math.min(hourly.length - 1, i0 + HORIZON_HOURS - 1);
        int runStart = -1, runEnd = -1;
        for (int i = i0; i <= lastStart; i++) {
            int hr = hourly[i] != null ? minuteOfDay(hourly[i].timeIso) / 60 : 0;
            if (inWorkHours(hr, workStartHour, workEndHour)
                    && good(hourly[i], gustMaxKmh, precipMaxPct, tempMinC, tempMaxC, feelsMinC, feelsMaxC)) {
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
            if (inWorkHours(hr, workStartHour, workEndHour)
                    && good(h, gustMaxKmh, precipMaxPct, tempMinC, tempMaxC, feelsMinC, feelsMaxC)) {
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
