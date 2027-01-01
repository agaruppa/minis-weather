package com.minis.weather.radar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 1.0.15: кадры радара GeoMet — чистый Java, без android.*.
 *
 * <p>Источник времён — {@code <Dimension name="time" units="ISO8601" default="…">}
 * слоя из GetCapabilities (GeoMet отдаёт {@code start/end/PT6M}: окно 3 часа, шаг 6 минут,
 * 31 кадр; {@code default} — последний доступный кадр).
 *
 * <p>Правила:
 * <ul>
 *   <li>«Последний кадр» = атрибут {@code default} (а не начало окна).</li>
 *   <li>Кадры в будущем отбрасываются.</li>
 *   <li>Если самый свежий кадр Dimension старше {@link #MAX_LAG_MS} (радар обновляется
 *       каждые 6 минут), Dimension считается протухшим и не используется: берём сетку
 *       от текущего времени UTC с шагом 6 минут. Это вторая линия защиты от «08:24 при
 *       текущем 12:19» — даже если в кэш пробрался старый документ.</li>
 *   <li>Dimension не распарсился — та же сетка от now.</li>
 * </ul>
 */
public final class RadarFrames {

    /** Шаг кадров радара GeoMet (PT6M). */
    public static final long STEP_MS = 6L * 60L * 1000L;

    /** Полное окно GeoMet — 3 часа (31 кадр). */
    public static final int MAX_WINDOW_FRAMES = 31;

    /** Кадров в анимации приложения: последний час (12 × 6 мин). */
    public static final int MAX_FRAMES = 12;

    /**
     * Насколько самый свежий кадр Dimension может отставать от now, чтобы считать
     * Dimension живым. Радар публикуется каждые 6 минут; час — пять пропущенных циклов.
     */
    public static final long MAX_LAG_MS = 60L * 60L * 1000L;

    private RadarFrames() {
    }

    /** Разобранный {@code <Dimension name="time">}. */
    public static final class Dimension {
        /** Все времена окна по возрастанию, epoch millis. */
        public long[] times = new long[0];
        /** Атрибут default (последний доступный кадр); 0 — атрибута нет. */
        public long defaultTime;
        /** Шаг сетки из периода (PT6M); 0 — не указан. */
        public long stepMs;
    }

    // ------------------------------------------------------------ ISO-8601

    private static long daysFromCivil(int y, int m, int d) {
        y -= m <= 2 ? 1 : 0;
        int era = (y >= 0 ? y : y - 399) / 400;
        int yoe = y - era * 400;
        int doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return (long) era * 146097L + doe - 719468L;
    }

    /** ISO-8601 (с Z / смещением или без) → epoch millis; 0 при ошибке. */
    public static long parseIso(String iso) {
        if (iso == null || iso.length() < 10) return 0;
        try {
            int y = Integer.parseInt(iso.substring(0, 4));
            int mo = Integer.parseInt(iso.substring(5, 7));
            int d = Integer.parseInt(iso.substring(8, 10));
            int h = 0, mi = 0, sec = 0;
            if (iso.length() >= 16) {
                h = Integer.parseInt(iso.substring(11, 13));
                mi = Integer.parseInt(iso.substring(14, 16));
            }
            if (iso.length() >= 19) sec = Integer.parseInt(iso.substring(17, 19));
            long ms = (daysFromCivil(y, mo, d) * 86400L + h * 3600L + mi * 60L + sec) * 1000L;
            if (iso.endsWith("Z")) return ms;
            if (iso.length() >= 25 && (iso.charAt(19) == '+' || iso.charAt(19) == '-')) {
                int sign = iso.charAt(19) == '+' ? 1 : -1;
                int oh = Integer.parseInt(iso.substring(20, 22));
                int om = Integer.parseInt(iso.substring(23, 25));
                return ms - sign * (oh * 3600L + om * 60L) * 1000L;
            }
            return ms;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** epoch millis → "2026-12-25T13:42:00Z" (UTC, как ждёт WMS TIME). */
    public static String isoUtc(long ms) {
        long sec = ms / 1000L;
        long days = sec / 86400L;
        int rem = (int) (sec % 86400L);
        if (rem < 0) {
            rem += 86400;
            days -= 1;
        }
        long z = days + 719468L;
        long era = (z >= 0 ? z : z - 146096L) / 146097L;
        long doe = z - era * 146097L;
        long yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365L;
        long y = yoe + era * 400L;
        long doy = doe - (365L * yoe + yoe / 4 - yoe / 100);
        long mp = (5L * doy + 2) / 153L;
        int d = (int) (doy - (153L * mp + 2) / 5 + 1);
        int m = (int) (mp < 10 ? mp + 3 : mp - 9);
        if (m <= 2) y += 1;
        return String.format(java.util.Locale.US, "%04d-%02d-%02dT%02d:%02d:%02dZ",
                (int) y, m, d, rem / 3600, (rem / 60) % 60, rem % 60);
    }

    /** "PT6M" / "PT1H" / "PT30S" → миллисекунды; 0 при ошибке. */
    public static long parsePeriodMs(String p) {
        if (p == null) return 0;
        String s = p.trim().toUpperCase(java.util.Locale.US);
        if (!s.startsWith("PT") || s.length() < 3) return 0;
        long ms = 0, num = 0;
        boolean has = false;
        for (int i = 2; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                num = num * 10 + (c - '0');
                has = true;
                continue;
            }
            if (!has) return 0;
            if (c == 'H') ms += num * 3600L * 1000L;
            else if (c == 'M') ms += num * 60L * 1000L;
            else if (c == 'S') ms += num * 1000L;
            else return 0;
            num = 0;
            has = false;
        }
        return has ? 0 : ms;
    }

    // ------------------------------------------------------------ Dimension

    /** Атрибут из открывающего тега &lt;Dimension ...&gt; (например default="…Z"). */
    private static String attr(String tag, String name) {
        String key = name + "=\"";
        int at = tag.indexOf(key);
        if (at < 0) return null;
        int from = at + key.length();
        int to = tag.indexOf('"', from);
        if (to < 0) return null;
        return tag.substring(from, to);
    }

    /**
     * {@code <Dimension name="time">} указанного слоя из документа GetCapabilities.
     * Понимает диапазон "start/end/period" (так отдаёт GeoMet) и список "t1,t2,…".
     * Возвращает null, если Dimension для слоя не найден или пуст.
     */
    public static Dimension parseDimension(String xml, String layerName) {
        if (xml == null || layerName == null || layerName.length() == 0) return null;
        int at = xml.indexOf("<Name>" + layerName + "</Name>");
        if (at < 0) return null;
        int layerEnd = xml.indexOf("</Layer>", at);
        int limit = layerEnd > at ? layerEnd : xml.length();
        int search = at;
        int dim = -1, gt = -1;
        String tag = null;
        while (search < limit) {
            int cand = xml.indexOf("<Dimension", search);
            if (cand < 0 || cand >= limit) return null;
            int candGt = xml.indexOf('>', cand);
            if (candGt < 0 || candGt >= limit) return null;
            String candTag = xml.substring(cand, candGt);
            if (candTag.indexOf("name=\"time\"") >= 0) {
                dim = cand;
                gt = candGt;
                tag = candTag;
                break;
            }
            search = candGt + 1;
        }
        if (dim < 0 || gt < 0 || tag == null) return null;
        if (xml.charAt(gt - 1) == '/') return null;
        int close = xml.indexOf("</Dimension>", gt);
        if (close < 0) return null;
        String body = xml.substring(gt + 1, close).trim();
        if (body.length() == 0) return null;

        List<Long> out = new ArrayList<Long>();
        long step = 0;
        if (body.indexOf('/') > 0) {
            String[] parts = body.split("/");
            if (parts.length < 2) return null;
            long start = parseIso(parts[0].trim());
            long end = parseIso(parts[1].trim());
            step = parts.length > 2 ? parsePeriodMs(parts[2].trim()) : 0;
            if (step <= 0) step = STEP_MS;
            if (start <= 0 || end <= 0 || end < start) return null;
            int guard = 0;
            for (long t = start; t <= end && guard < 100000; t += step) {
                out.add(Long.valueOf(t));
                guard++;
            }
        } else {
            String[] parts = body.split(",");
            for (int i = 0; i < parts.length; i++) {
                long t = parseIso(parts[i].trim());
                if (t > 0) out.add(Long.valueOf(t));
            }
        }
        if (out.isEmpty()) return null;
        Collections.sort(out);

        Dimension d = new Dimension();
        d.times = new long[out.size()];
        for (int i = 0; i < out.size(); i++) d.times[i] = out.get(i).longValue();
        d.stepMs = step;
        String def = attr(tag, "default");
        if (def != null) d.defaultTime = parseIso(def.trim());
        if (d.defaultTime <= 0) d.defaultTime = d.times[d.times.length - 1];
        return d;
    }

    /** Последний доступный кадр (default), не позже now; -1 — если такого нет. */
    public static long lastFrame(Dimension d, long nowMs) {
        if (d == null || d.times == null || d.times.length == 0) return -1;
        if (d.defaultTime > 0 && d.defaultTime <= nowMs) return d.defaultTime;
        long best = -1;
        for (int i = 0; i < d.times.length; i++) {
            if (d.times[i] <= nowMs && d.times[i] > best) best = d.times[i];
        }
        return best;
    }

    /** Dimension живой: самый свежий кадр не старше MAX_LAG_MS от now. */
    public static boolean isLive(Dimension d, long nowMs) {
        long last = lastFrame(d, nowMs);
        return last > 0 && (nowMs - last) <= MAX_LAG_MS;
    }

    /** Кадры из Dimension: без будущих, последние maxFrames, последний = default. */
    public static long[] fromDimension(Dimension d, long nowMs, int maxFrames) {
        if (d == null || d.times == null || d.times.length == 0) return new long[0];
        long last = lastFrame(d, nowMs);
        if (last <= 0) return new long[0];
        List<Long> keep = new ArrayList<Long>();
        for (int i = 0; i < d.times.length; i++) {
            long t = d.times[i];
            if (t <= nowMs && t <= last) keep.add(Long.valueOf(t));
        }
        if (keep.isEmpty()) return new long[0];
        // default — авторитетный последний кадр: если сетка его не содержала, добавляем
        if (keep.get(keep.size() - 1).longValue() != last) keep.add(Long.valueOf(last));
        int n = keep.size();
        int from = (maxFrames > 0 && n > maxFrames) ? n - maxFrames : 0;
        long[] res = new long[n - from];
        for (int i = from; i < n; i++) res[i - from] = keep.get(i).longValue();
        return res;
    }

    /** Fallback-сетка от текущего времени UTC: последние maxFrames с шагом stepMs. */
    public static long[] gridFromNow(long nowMs, int maxFrames, long stepMs) {
        if (maxFrames <= 0) return new long[0];
        long step = stepMs > 0 ? stepMs : STEP_MS;
        long last = nowMs - (nowMs % step);
        long[] out = new long[maxFrames];
        for (int i = 0; i < maxFrames; i++) out[i] = last - (long) (maxFrames - 1 - i) * step;
        return out;
    }

    /**
     * Кадры радара для анимации: из Dimension, если он есть и живой; иначе —
     * сетка от now с шагом 6 минут.
     */
    public static long[] frames(String capsXml, String layerName, long nowMs, int maxFrames) {
        Dimension d = parseDimension(capsXml, layerName);
        if (d != null && isLive(d, nowMs)) {
            long[] t = fromDimension(d, nowMs, maxFrames);
            if (t.length > 0) return t;
        }
        return gridFromNow(nowMs, maxFrames, STEP_MS);
    }

    /** Кадры из уже разобранного Dimension с проверкой свежести. */
    public static long[] frames(Dimension d, long nowMs, int maxFrames) {
        if (d != null && isLive(d, nowMs)) {
            long[] t = fromDimension(d, nowMs, maxFrames);
            if (t.length > 0) return t;
        }
        return gridFromNow(nowMs, maxFrames, STEP_MS);
    }

    // ------------------------------------------------- прогноз (экстраполяция)

    /** Кадров прогноза максимум: горизонт экстраполяции GeoMet +72 минуты (13 × 6 мин). */
    public static final int MAX_FC_FRAMES = 13;

    /**
     * Кадры прогноза (слой экстраполяции) — строго ПОСЛЕ последнего наблюдённого кадра,
     * по возрастанию, не больше maxFrames.
     *
     * <p>У слоя экстраполяции своё {@code Dimension name="time"} (окно +72 минуты, шаг
     * 6 минут, {@code default} = первый, текущий кадр) и есть второй Dimension
     * {@code reference_time} — он игнорируется, берётся только {@code name="time"}.
     * Кадр, совпадающий с последним наблюдённым, отбрасывается (стык не дублируется).
     *
     * <p>Если Dimension не распарсился или все его кадры в прошлом — сетка от
     * последнего наблюдённого кадра с шагом 6 минут.
     */
    public static long[] forecastFrames(String capsXml, String layerName,
                                        long lastObservedMs, long nowMs, int maxFrames) {
        return forecastFrames(parseDimension(capsXml, layerName), lastObservedMs, nowMs, maxFrames);
    }

    /** То же по уже разобранному Dimension. */
    public static long[] forecastFrames(Dimension d, long lastObservedMs, long nowMs, int maxFrames) {
        int limit = maxFrames > 0 ? maxFrames : MAX_FC_FRAMES;
        long step = STEP_MS;
        if (d != null && d.stepMs > 0) step = d.stepMs;
        List<Long> keep = new ArrayList<Long>();
        if (d != null && d.times != null) {
            for (int i = 0; i < d.times.length; i++) {
                long t = d.times[i];
                if (t > lastObservedMs) keep.add(Long.valueOf(t));
            }
            Collections.sort(keep);
            for (int i = keep.size() - 1; i > 0; i--) {
                if (keep.get(i).longValue() == keep.get(i - 1).longValue()) keep.remove(i);
            }
        }
        // пусто или всё в прошлом (Dimension протух) → сетка от последнего наблюдённого
        boolean usable = !keep.isEmpty() && keep.get(keep.size() - 1).longValue() > nowMs;
        if (!usable) {
            keep.clear();
            // от последнего наблюдённого, но не из прошлого: если и наблюдение отстало,
            // сетка прогноза строится от текущего времени
            long nowFloor = nowMs - (nowMs % step);
            long base = lastObservedMs > nowFloor ? lastObservedMs : nowFloor;
            for (int i = 1; i <= limit; i++) keep.add(Long.valueOf(base + i * step));
        }
        if (keep.size() > limit) keep = keep.subList(0, limit);
        long[] res = new long[keep.size()];
        for (int i = 0; i < res.length; i++) res[i] = keep.get(i).longValue();
        return res;
    }

    /**
     * Время для слоя, у которого нет будущих кадров (контур покрытия): атрибут
     * {@code default} Dimension, если он не старше суток, иначе now с округлением
     * вниз до 6 минут. Нужен, чтобы контур не перезапрашивался на каждый кадр прогноза.
     */
    public static long defaultFrameTime(String capsXml, String layerName, long nowMs) {
        Dimension d = parseDimension(capsXml, layerName);
        long step = (d != null && d.stepMs > 0) ? d.stepMs : STEP_MS;
        long def = d != null ? d.defaultTime : 0;
        if (def > 0 && Math.abs(nowMs - def) <= 24L * 3600L * 1000L) return def;
        return nowMs - (nowMs % step);
    }

    /**
     * 1.0.16: текущий кадр слоя карты (один кадр, без анимации) — последний кадр
     * Dimension не позже now. Если Dimension нет/протух (кэш GetCapabilities старше
     * окна) — now, округлённое вниз до шага слоя: сервер сам отдаст ближайший кадр
     * (nearestValue=0 у GeoMet означает, что TIME обязан попасть в сетку, поэтому
     * округляем именно к сетке слоя).
     *
     * @param defaultStepMs шаг сетки слоя (MapLayers.defaultStepMs): 1 ч у HRDPS,
     *                      10 мин у молний; &lt;= 0 → 6 минут (шаг радара)
     */
    public static long currentFrame(String capsXml, String layerName, long nowMs, long defaultStepMs) {
        Dimension d = parseDimension(capsXml, layerName);
        long step = (d != null && d.stepMs > 0) ? d.stepMs : defaultStepMs;
        if (step <= 0) step = STEP_MS;
        long t = lastFrame(d, nowMs);
        // Кадр из кэша годится, только если он не старше шести шагов сетки
        // (HRDPS: 6 часов, молнии: 1 час, радар: 36 минут) — иначе кэш устарел.
        if (t > 0 && (nowMs - t) <= 6L * step) return t;
        return nowMs - (nowMs % step);
    }

    /** Список кадров строго по возрастанию (дублей нет). */
    public static boolean sortedAsc(long[] times) {
        if (times == null) return false;
        for (int i = 1; i < times.length; i++) {
            if (times[i] <= times[i - 1]) return false;
        }
        return times.length > 0;
    }

    /**
     * Фактический шаг списка кадров (мс); 0 — если кадров меньше двух или шаг
     * неоднородный (тогда возвращается -1).
     */
    public static long stepMs(long[] times) {
        if (times == null || times.length < 2) return 0;
        long step = times[1] - times[0];
        for (int i = 2; i < times.length; i++) {
            if (times[i] - times[i - 1] != step) return -1;
        }
        return step;
    }
}
