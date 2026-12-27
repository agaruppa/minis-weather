package com.minis.weather.theme;

import java.util.Locale;

/**
 * Контракт провайдера шрифта Minis Launcher и чистая логика выбора гарнитуры.
 *
 * Провайдер: content://io.github.agaruppa.minislauncher.theme/v1/font — одна строка
 * (font_id, font_name, font_hash, updated_at); v1/font/file — поток TTF.
 *
 * Чистая Java (без android) — проверяется автономными тестами.
 */
public final class FontRules {

    public static final String AUTHORITY = "io.github.agaruppa.minislauncher.theme";
    public static final String BASE = "content://" + AUTHORITY;
    public static final String PATH_FONT = "/v1/font";
    public static final String PATH_FONT_FILE = "/v1/font/file";
    public static final String URI_FONT = BASE + PATH_FONT;
    public static final String URI_FONT_FILE = BASE + PATH_FONT_FILE;

    /** font_id системного шрифта: гарнитуру не навязываем. */
    public static final String SYSTEM = "system";
    /** Имя файла кэша TTF в filesDir. */
    public static final String FILE_NAME = "launcher-font.ttf";

    public static final String COL_ID = "font_id";
    public static final String COL_NAME = "font_name";
    public static final String COL_HASH = "font_hash";

    /** Системный шрифт по умолчанию. */
    public static final int ACT_SYSTEM = 0;
    /** Взять уже сохранённый TTF из filesDir. */
    public static final int ACT_CACHED = 1;
    /** Скачать TTF из провайдера. */
    public static final int ACT_DOWNLOAD = 2;

    /** Масштаб шрифта интерфейса приложения, % (80..150, шаг 5, дефолт 100). */
    public static final int SCALE_MIN = 80;
    public static final int SCALE_MAX = 150;
    public static final int SCALE_STEP = 5;
    public static final int SCALE_DEFAULT = 100;

    private FontRules() {
    }

    /** Ограничить масштаб шрифта приложения в [80..150] с шагом 5%. */
    public static int clampScale(int pct) {
        if (pct < SCALE_MIN) return SCALE_MIN;
        if (pct > SCALE_MAX) return SCALE_MAX;
        int offset = pct - SCALE_MIN;
        int snapped = SCALE_MIN + Math.round(offset / (float) SCALE_STEP) * SCALE_STEP;
        if (snapped < SCALE_MIN) return SCALE_MIN;
        if (snapped > SCALE_MAX) return SCALE_MAX;
        return snapped;
    }

    /** Коэффициент масштабирования шрифта приложения (0.80f..1.50f). */
    public static float scaleFactor(int pct) {
        return clampScale(pct) / 100f;
    }

    public static String normHash(String h) {
        return h == null ? "" : h.trim().toLowerCase(Locale.US);
    }

    /** Системный шрифт: font_id пуст/system или нет хэша (TTF не задан). */
    public static boolean isSystem(String fontId, String fontHash) {
        if (fontId == null || fontId.trim().length() == 0) return true;
        if (SYSTEM.equalsIgnoreCase(fontId.trim())) return true;
        return normHash(fontHash).length() == 0;
    }

    /**
     * Что делать с гарнитурой: системная / взять кэш / скачать TTF.
     * cachedFileOk — в filesDir лежит пригодный TTF.
     */
    public static int decide(String fontId, String fontHash, String cachedHash, boolean cachedFileOk) {
        if (isSystem(fontId, fontHash)) return ACT_SYSTEM;
        String h = normHash(fontHash);
        if (cachedFileOk && h.equals(normHash(cachedHash))) return ACT_CACHED;
        return ACT_DOWNLOAD;
    }

    /** Откат при неудаче загрузки: последний сохранённый TTF, иначе системный. */
    public static int fallback(boolean cachedFileOk) {
        return cachedFileOk ? ACT_CACHED : ACT_SYSTEM;
    }
}
