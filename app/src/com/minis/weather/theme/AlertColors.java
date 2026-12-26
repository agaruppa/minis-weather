package com.minis.weather.theme;

import java.util.Locale;

/**
 * Палитра важности предупреждений (DESIGN.md 4.5, 4.8): одна и та же для баннера
 * в приложении, значка в виджете и превью в настройках.
 *
 * Чистая Java (без android) — проверяется автономными тестами.
 */
public final class AlertColors {

    /** warning и выше — красный. */
    public static final int WARNING = 0xFFE53935;
    /** watch — оранжевый. */
    public static final int WATCH = 0xFFFB8C00;
    /** statement / info — жёлтый. */
    public static final int STATEMENT = 0xFFFDD835;
    /** предупреждений нет. */
    public static final int NONE = 0xFFFFFFFF;

    private AlertColors() {
    }

    /** Цвет по типу предупреждения (строка ECCC: warning / watch / statement / ...). */
    public static int forType(String type) {
        String t = type == null ? "" : type.toLowerCase(Locale.US);
        if (t.contains("warning")) return WARNING;
        if (t.contains("watch")) return WATCH;
        return STATEMENT;
    }

    /** Цвет по степени важности: 3 — warning, 2 — watch, 1 — statement, 0 — нет. */
    public static int forSeverity(int sev) {
        if (sev >= 3) return WARNING;
        if (sev == 2) return WATCH;
        if (sev == 1) return STATEMENT;
        return NONE;
    }
}
