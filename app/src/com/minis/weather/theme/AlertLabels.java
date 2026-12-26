package com.minis.weather.theme;

/**
 * Локализация ТИПА предупреждения ECCC (текст самого предупреждения остаётся английским,
 * переводится только тип в заголовке). Чистая Java — проверяется автономными тестами.
 *
 * Возвращает ключ строки: 3 — warning, 2 — watch, 1 — statement/прочее, 0 — пусто.
 */
public final class AlertLabels {

    private AlertLabels() {
    }

    public static int key(String type) {
        if (type == null || type.length() == 0) return 0;
        String t = type.toLowerCase(java.util.Locale.US);
        if (t.contains("warning")) return 3;
        if (t.contains("watch")) return 2;
        return 1;
    }
}
