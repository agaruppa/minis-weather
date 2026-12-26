package com.minis.weather.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Минимальный JSON-парсер без зависимостей от Android: так разбор ответов API
 * можно проверять юнит-тестом на обычной JVM (tools/SelfTest.java).
 * Числа — Double, объекты — LinkedHashMap, массивы — ArrayList.
 */
public final class Json {

    private final String s;
    private int i;

    private Json(String s) {
        this.s = s;
        this.i = 0;
    }

    public static Object parse(String text) {
        if (text == null) return null;
        Json p = new Json(text);
        p.ws();
        if (p.i >= p.s.length()) return null;
        Object v = p.value();
        return v;
    }

    // ------------------------------------------------------------ helpers

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> arr(Object o) {
        return o instanceof List ? (List<Object>) o : null;
    }

    /** Доступ по цепочке ключей: get(root, "current", "temperature_2m"). */
    public static Object get(Object root, String... path) {
        Object cur = root;
        for (String k : path) {
            Map<String, Object> m = obj(cur);
            if (m == null) return null;
            cur = m.get(k);
        }
        return cur;
    }

    public static Map<String, Object> mapAt(Object root, String... path) {
        return obj(get(root, path));
    }

    public static String str(Map<String, Object> m, String k, String def) {
        if (m == null) return def;
        Object v = m.get(k);
        return v instanceof String ? (String) v : def;
    }

    public static String str(Object o, String def) {
        return o instanceof String ? (String) o : def;
    }

    public static double num(Map<String, Object> m, String k, double def) {
        if (m == null) return def;
        return num(m.get(k), def);
    }

    public static double num(Object o, double def) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        if (o instanceof String) {
            try {
                return Double.parseDouble((String) o);
            } catch (NumberFormatException e) {
                return def;
            }
        }
        return def;
    }

    public static int inum(Map<String, Object> m, String k, int def) {
        double d = num(m, k, Double.NaN);
        return Double.isNaN(d) ? def : (int) Math.round(d);
    }

    public static long lnum(Map<String, Object> m, String k, long def) {
        double d = num(m, k, Double.NaN);
        return Double.isNaN(d) ? def : (long) Math.round(d);
    }

    public static boolean bool(Map<String, Object> m, String k, boolean def) {
        if (m == null) return def;
        Object v = m.get(k);
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        if (v instanceof Number) return ((Number) v).doubleValue() != 0;
        if (v instanceof String) return "true".equalsIgnoreCase((String) v) || "1".equals(v);
        return def;
    }

    // ------------------------------------------------------------ parser

    private void ws() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++;
            else break;
        }
    }

    private Object value() {
        ws();
        if (i >= s.length()) return null;
        char c = s.charAt(i);
        switch (c) {
            case '{':
                return object();
            case '[':
                return array();
            case '"':
                return string();
            case 't':
                i += 4;
                return Boolean.TRUE;
            case 'f':
                i += 5;
                return Boolean.FALSE;
            case 'n':
                i += 4;
                return null;
            default:
                return number();
        }
    }

    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        i++; // {
        ws();
        if (i < s.length() && s.charAt(i) == '}') {
            i++;
            return m;
        }
        while (i < s.length()) {
            ws();
            if (i >= s.length() || s.charAt(i) != '"') break;
            String k = string();
            ws();
            if (i < s.length() && s.charAt(i) == ':') i++;
            Object v = value();
            m.put(k, v);
            ws();
            if (i < s.length() && s.charAt(i) == ',') {
                i++;
                continue;
            }
            if (i < s.length() && s.charAt(i) == '}') {
                i++;
                break;
            }
            break;
        }
        return m;
    }

    private List<Object> array() {
        List<Object> l = new ArrayList<Object>();
        i++; // [
        ws();
        if (i < s.length() && s.charAt(i) == ']') {
            i++;
            return l;
        }
        while (i < s.length()) {
            Object v = value();
            l.add(v);
            ws();
            if (i < s.length() && s.charAt(i) == ',') {
                i++;
                continue;
            }
            if (i < s.length() && s.charAt(i) == ']') {
                i++;
                break;
            }
            break;
        }
        return l;
    }

    private String string() {
        StringBuilder b = new StringBuilder();
        i++; // "
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') break;
            if (c == '\\' && i < s.length()) {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'u':
                        if (i + 4 <= s.length()) {
                            try {
                                b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            } catch (NumberFormatException ex) {
                                b.append('?');
                            }
                            i += 4;
                        }
                        break;
                    default: b.append(e); break;
                }
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private Double number() {
        int start = i;
        while (i < s.length()) {
            char c = s.charAt(i);
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') i++;
            else break;
        }
        if (start == i) {
            i++;
            return Double.valueOf(Double.NaN);
        }
        try {
            return Double.valueOf(s.substring(start, i));
        } catch (NumberFormatException e) {
            return Double.valueOf(Double.NaN);
        }
    }
}
