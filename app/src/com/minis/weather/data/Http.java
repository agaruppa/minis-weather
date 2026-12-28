package com.minis.weather.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;

/** Простой HTTP-клиент: свой User-Agent, gzip, таймауты, только GET. */
public final class Http {

    /**
     * 1.0.15: осмысленный User-Agent (политика GeoMet: без него сервер вправе
     * ограничить доступ). Этим же UA представляется WebView на карте.
     * 1.0.17: версия в UA поднята до текущей (1.0.15 → 1.0.17).
     * 1.0.21: версия в UA поднята до текущей (1.0.20 → 1.0.21).
     */
    public static final String UA = "MinisWeather/1.0.27 (Android; com.minis.weather; radar-map)";
    private static final int CONNECT_MS = 8000;
    private static final int READ_MS = 12000;
    /** Верхний потолок тела ответа (защита от OOM при аномальном ответе сервера). */
    private static final int MAX_BYTES = 16 * 1024 * 1024;

    private Http() {
    }

    public static String get(String url) {
        Res r = getRes(url);
        return r == null ? null : r.body;
    }

    public static byte[] getBytes(String url) {
        Res r = getRes(url);
        return r == null ? null : r.bytes;
    }

    /** Ответ: тело + max-age из Cache-Control (1.0.15: нужно для TTL кэша радара). */
    public static final class Res {
        public String body;
        public byte[] bytes;
        /** Cache-Control: max-age=N, секунды; -1 — заголовка нет или не разобрался. */
        public int maxAgeSec = -1;
    }

    /** "max-age=360" из Cache-Control → 360; иначе -1. */
    public static int maxAgeOf(String cacheControl) {
        if (cacheControl == null) return -1;
        String s = cacheControl.toLowerCase(java.util.Locale.US);
        int at = s.indexOf("max-age=");
        if (at < 0) return -1;
        int i = at + 8;
        while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '"')) i++;
        int from = i;
        while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') i++;
        if (i == from) return -1;
        try {
            long v = Long.parseLong(s.substring(from, i));
            if (v < 0) return -1;
            return v > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    public static Res getRes(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(CONNECT_MS);
            c.setReadTimeout(READ_MS);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            c.setRequestProperty("Accept-Encoding", "gzip");
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            Res res = new Res();
            res.maxAgeSec = maxAgeOf(c.getHeaderField("Cache-Control"));
            InputStream in = null;
            try {
                in = c.getInputStream();
                String enc = c.getContentEncoding();
                if (enc != null && enc.toLowerCase(java.util.Locale.US).contains("gzip")) {
                    in = new GZIPInputStream(in);
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                int total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) return null;
                    bos.write(buf, 0, n);
                }
                res.bytes = bos.toByteArray();
                res.body = new String(res.bytes, "UTF-8");
                return res;
            } finally {
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
