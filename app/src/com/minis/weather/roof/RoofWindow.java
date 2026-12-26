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

    public static final int KIND_NONE = 0;
    public static final int KIND_NOW = 1;
    public static final int KIND_TODAY = 2;
    public static final int KIND_TOMORROW = 3;

    private RoofWindow() {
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

    /**
     * Первое непрерывное окно в ближайшие 24 часа, начиная с текущего часа.
     * Возвращает KIND_NONE, если ни один час не подходит.
     */
    public static Window find(Models.HourPoint[] hourly, long nowMs, int utcOffsetSec,
                              double gustMaxKmh, int precipMaxPct) {
        if (hourly == null || hourly.length == 0) return new Window(KIND_NONE, 0, 0, -1, -1);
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
        if (!found) i0 = 0;
        int last = Math.min(hourly.length - 1, i0 + HORIZON_HOURS - 1);
        int runStart = -1, runEnd = -1;
        for (int i = i0; i <= last; i++) {
            if (good(hourly[i], gustMaxKmh, precipMaxPct)) {
                if (runStart < 0) runStart = i;
                runEnd = i;
            } else if (runStart >= 0) {
                break;
            }
        }
        if (runStart < 0) return new Window(KIND_NONE, 0, 0, -1, -1);
        String todayIso = hourly[i0].timeIso;
        String startIso = hourly[runStart].timeIso;
        int days = dayDiff(todayIso, startIso);
        int startMin = days * 1440 + minuteOfDay(startIso);
        int endMin = startMin + (runEnd - runStart + 1) * 60;
        int kind = runStart == i0 ? KIND_NOW : (days <= 0 ? KIND_TODAY : KIND_TOMORROW);
        return new Window(kind, startMin, endMin, runStart, runEnd);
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
