package com.minis.weather.widget;

/**
 * 1.0.16: геометрия крупной иконки состояния в виджете.
 * 1.0.17: выступ разделён на горизонталь (влево) и вертикаль (вверх/вниз), добавлен
 * горизонтальный сдвиг текстового блока. Чистые функции без Android — проверяются
 * SelfTest без устройства.
 */
public final class WidgetIcon {

    /**
     * 1.0.20: размер иконки, %: 100..250, дефолт 115 (владелец: «в два раза»).
     * Было 100..150 — потолок поднят до 250 %, ползунок в настройках берёт границы отсюда.
     */
    public static final int SIZE_MIN = 100, SIZE_MAX = 250, SIZE_DEFAULT = 115;
    /** 1.0.17: выступ иконки влево за край карточки, dp: 0..32, дефолт 16. */
    public static final int OUTX_MIN = 0, OUTX_MAX = 32, OUTX_DEFAULT = 16;
    /**
     * 1.0.17: смещение иконки по вертикали, dp: -16 (вниз) .. +32 (вверх), дефолт 0.
     * Плюс — иконка поднимается (выступает за верхний край), минус — опускается.
     * Дефолт 0; если у владельца остался старый ключ w_icon_out, Store читает его
     * как значение по умолчанию для вертикали (и горизонтали) — прежний вид сохраняется.
     */
    public static final int OUTY_MIN = -16, OUTY_MAX = 32, OUTY_DEFAULT = 0;
    /** Прозрачность иконки, %: 50..100, дефолт 85. */
    public static final int ALPHA_MIN = 50, ALPHA_MAX = 100, ALPHA_DEFAULT = 85;
    /** 1.0.17: сдвиг текстового блока влево/вправо, dp: -16..+32, шаг 4, дефолт 0. */
    public static final int TEXT_MIN = -16, TEXT_MAX = 32, TEXT_STEP = 4, TEXT_DEFAULT = 0;

    /** 1.0.16 (совместимость): прежний единый «Выступ» = выступ влево. */
    public static final int OUT_MIN = OUTX_MIN, OUT_MAX = OUTX_MAX, OUT_DEFAULT = OUTX_DEFAULT;

    private WidgetIcon() {
    }

    public static int clampSize(int pct) {
        return pct < SIZE_MIN ? SIZE_MIN : (pct > SIZE_MAX ? SIZE_MAX : pct);
    }

    /** 1.0.17: выступ влево, 0..32 dp. */
    public static int clampOutX(int dp) {
        return dp < OUTX_MIN ? OUTX_MIN : (dp > OUTX_MAX ? OUTX_MAX : dp);
    }

    /** 1.0.17: смещение по вертикали, -16..+32 dp (+ вверх, − вниз). */
    public static int clampOutY(int dp) {
        return dp < OUTY_MIN ? OUTY_MIN : (dp > OUTY_MAX ? OUTY_MAX : dp);
    }

    /** 1.0.16 (совместимость): старое имя выступа — теперь выступ влево. */
    public static int clampOut(int dp) {
        return clampOutX(dp);
    }

    public static int clampAlpha(int pct) {
        return pct < ALPHA_MIN ? ALPHA_MIN : (pct > ALPHA_MAX ? ALPHA_MAX : pct);
    }

    /** 1.0.17: сдвиг текста, -16..+32 dp. */
    public static int clampText(int dp) {
        return dp < TEXT_MIN ? TEXT_MIN : (dp > TEXT_MAX ? TEXT_MAX : dp);
    }

    /** 1.0.17: сдвиг текста с привязкой к шагу ползунка (4 dp) — для prefs и тестов. */
    public static int snapText(int dp) {
        int v = Math.round(clampText(dp) / (float) TEXT_STEP) * TEXT_STEP;
        return clampText(v);
    }

    /** Масштаб иконки: 1.00..2.50 (слот иконки в виджете = 44dp × scale). */
    public static float scale(int pct) {
        return clampSize(pct) / 100f;
    }

    /** Прозрачность для setAlpha: 0.50..1.00. */
    public static float alpha(int pct) {
        return clampAlpha(pct) / 100f;
    }

    /** Смещение в пикселях экрана (dp × density); для setTranslationX/Y берётся со знаком минус. */
    public static int px(int dp, float density) {
        return Math.round(dp * density);
    }

    /** 1.0.16 (совместимость): прежнее имя — выступ влево в пикселях. */
    public static int outPx(int dp, float density) {
        return px(clampOutX(dp), density);
    }
}
