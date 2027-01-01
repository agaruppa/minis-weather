package com.minis.weather.notify;

import com.minis.weather.data.Models.MinutelyRain;
import com.minis.weather.data.Parse;
import com.minis.weather.data.Wmo;

/**
 * Правило уведомления «скоро дождь» по minutely_15 (DESIGN.md 4.9).
 * Чистая логика — проверяется табличным тестом в tools/SelfTest.java.
 *
 * Уведомляем, если в ближайшие 60 минут есть 15-минутка с осадками >= порога.
 * Анти-спам: одно уведомление на событие; событие считается завершённым, когда
 * в окне больше нет осадков выше порога (тогда флаг сбрасывается).
 */
public final class RainAlert {

    /** Сколько 15-минуток вперёд смотрим (60 минут). */
    public static final int HORIZON_SLOTS = 4;

    /** Жёсткий минимум между уведомлениями — 3 часа (N7). */
    public static final long MIN_GAP_MS = 3L * 60 * 60 * 1000;

    /** Прошло ли достаточно времени с прошлого уведомления. */
    public static boolean gapOk(long lastNotifyAt, long now) {
        if (lastNotifyAt <= 0L) return true;
        return now - lastNotifyAt >= MIN_GAP_MS;
    }

    /** Сейчас сухо? Первая 15-минутка minutely_15 — текущая. */
    public static boolean dryNow(MinutelyRain m, double thresholdMm) {
        if (m == null || m.precipMm == null || m.precipMm.length == 0) return true;
        return m.precipMm[0] <= thresholdMm;
    }

    /**
     * Сейчас сухо с учётом реального времени {@code now}: проверяем слот,
     * покрывающий {@code now}, а не всегда нулевой элемент (который в кэше
     * мог уже истечь 15+ минут назад).
     */
    public static boolean dryNowAt(MinutelyRain m, double thresholdMm, long now, int utcOffsetSec) {
        if (m == null || m.precipMm == null || m.precipMm.length == 0) return true;
        if (m.timeIso == null || m.timeIso.length == 0) return m.precipMm[0] <= thresholdMm;
        long off = utcOffsetSec * 1000L;
        for (int i = 0; i < m.timeIso.length; i++) {
            long slotStart = Parse.parseIso(m.timeIso[i]) - off;
            long slotEnd = slotStart + 15 * 60 * 1000L;
            if (now >= slotStart && now < slotEnd) {
                return i >= m.precipMm.length || m.precipMm[i] <= thresholdMm;
            }
        }
        return m.precipMm[0] <= thresholdMm;
    }

    public static final class Decision {
        public int slot = -1;          // индекс сработавшей 15-минутки, -1 = не уведомляем
        public double precipMm;        // осадки в этой 15-минутке
        public boolean snow;           // снег вместо дождя
        public String timeIso = "";    // время начала
        public boolean notify;         // слать ли уведомление
        public boolean resetEvent;     // событие закончилось — снять анти-спам
    }

    private RainAlert() {
    }

    /**
     * @param m           разобранный minutely_15
     * @param thresholdMm порог осадков за 15 минут, мм
     * @param eventActive уже уведомляли об этом событии
     * @param now         текущее время, epoch millis
     * @param utcOffsetSec смещение зоны города (время в minutely_15 — местное, без зоны)
     */
    public static Decision decide(MinutelyRain m, double thresholdMm, boolean eventActive,
                                  long now, int utcOffsetSec) {
        Decision d = new Decision();
        if (m == null || m.timeIso == null || m.timeIso.length == 0) {
            d.resetEvent = eventActive;
            return d;
        }
        long off = utcOffsetSec * 1000L;
        int found = -1;
        for (int i = 0; i < m.timeIso.length; i++) {
            long slotStart = Parse.parseIso(m.timeIso[i]) - off;
            long slotEnd = slotStart + 15 * 60 * 1000L;
            if (slotEnd <= now) continue;                 // уже прошло
            if (slotStart > now + HORIZON_SLOTS * 15 * 60 * 1000L) break;  // дальше часа
            double p = i < m.precipMm.length ? m.precipMm[i] : 0;
            if (p >= thresholdMm) {
                found = i;
                break;
            }
        }
        if (found < 0) {
            d.resetEvent = eventActive;
            return d;
        }
        d.slot = found;
        d.precipMm = m.precipMm[found];
        d.timeIso = m.timeIso[found];
        d.snow = found < m.code.length && Wmo.isSnow(m.code[found]);
        // N7: уведомляем, только если прямо сейчас сухо — иначе осадки уже идут
        d.notify = !eventActive && dryNowAt(m, thresholdMm, now, utcOffsetSec);
        return d;
    }

    /** Ключ события — время его начала; по нему видно, то же это событие или новое. */
    public static String eventKey(Decision d) {
        return d == null || d.slot < 0 ? "" : d.timeIso;
    }
}
