package com.minis.weather.ui;

/**
 * Геометрия строки 10-дневного списка: день | иконка | % осадков | min | полоса | max.
 *
 * Чистая Java (без android): ширина колонок считается из ИЗМЕРЕННЫХ ширин текстов,
 * поэтому «Tomorrow» и «81%» не наезжают на иконку ни при каком шрифте (в т.ч. кастомном
 * из лончера) и на узком экране 360dp. Проверяется автономными тестами.
 *
 * Приоритет колонок (владелец, 1.0.6): подпись дня — главная. Её колонка ВСЕГДА вмещает
 * самую длинную подпись текущего языка целиком (dayW ≥ dayNeedW, без обрезки). Не хватает
 * места — ужимаются второстепенные колонки (иконка, зазоры, %, min, max) и полоса.
 *
 * Инварианты (все размеры в px):
 *   dayNeedW ≤ dayW                          (подпись дня влезает целиком)
 *   iconX    = dayX + dayW + gap             (iconX — ЛЕВАЯ кромка бокса иконки;
 *                                             центр иконки = iconX + iconSize/2)
 *   probRight= iconX + iconSize + gap + probW (процент правее иконки, колонка = измеренной ширине)
 *   minRight = probRight + gap + minW
 *   barLeft  = minRight + gap                (полоса правее min)
 *   barRight = maxRight - maxW - gap         (полоса левее max; при нехватке места схлопывается)
 *   maxRight = width - pad
 */
public final class DailyLayout {

    public static final float PAD_DP = 4f;
    public static final float GAP_DAY_ICON_DP = 3f;
    public static final float GAP_ICON_PROB_DP = 4f;
    public static final float GAP_PROB_MIN_DP = 5f;
    public static final float GAP_MIN_BAR_DP = 6f;
    public static final float GAP_BAR_MAX_DP = 6f;
    public static final float ICON_DP = 24f;
    /** Минимальная колонка дня (историческая нижняя граница; подпись она не урезает). */
    public static final float MIN_DAY_DP = 34f;
    /** Минимальная ширина полосы температур. */
    public static final float MIN_BAR_DP = 12f;
    /** Максимальная колонка дня (эталон 62dp); подпись длиннее — колонка растёт под неё. */
    public static final float MAX_DAY_DP = 92f;
    /** Колонка дня не шире этой доли строки — но не в ущерб самой подписи. */
    public static final float MAX_DAY_FRACTION = 0.42f;
    /** Зазор между подписью и правой кромкой её колонки (воздух до иконки). */
    public static final float DAY_SLACK_DP = 3f;
    /** Нижний предел ужимания второстепенных колонок. */
    public static final float MIN_SECONDARY_SCALE = 0.5f;

    private static final float GAPS_DP = GAP_DAY_ICON_DP + GAP_ICON_PROB_DP + GAP_PROB_MIN_DP
            + GAP_MIN_BAR_DP + GAP_BAR_MAX_DP;

    /** Результат раскладки. */
    public static final class Box {
        public float width, pad, scale;
        public float dayX, dayW;
        public float iconX, iconSize;
        public float probRight, probW;
        public float minRight, minW;
        public float barLeft, barRight;
        public float maxRight, maxW;
    }

    private DailyLayout() {
    }

    /**
     * @param width   ширина строки, px
     * @param dp      размер 1dp в px
     * @param dayNeedW измеренная ширина самой длинной подписи дня, px
     * @param probNeedW измеренная ширина «100%» (0, если проценты не показываются), px
     * @param minNeedW измеренная ширина самой длинной min-температуры, px
     * @param maxNeedW измеренная ширина самой длинной max-температуры, px
     */
    public static Box compute(float width, float dp,
                              float dayNeedW, float probNeedW, float minNeedW, float maxNeedW) {
        Box b = new Box();
        b.width = width;
        b.pad = PAD_DP * dp;
        b.scale = 1f;
        float icon = ICON_DP * dp;
        float gaps = GAPS_DP * dp;
        float minBar = MIN_BAR_DP * dp;
        float dayNeed = Math.max(0f, dayNeedW);
        float maxDay = Math.min(MAX_DAY_DP * dp, width * MAX_DAY_FRACTION);

        // ПОДПИСЬ ДНЯ — ПРИОРИТЕТ: колонка всегда вмещает самую длинную подпись целиком
        // (+ небольшой зазор до иконки). Верхний предел (92dp / 42% строки) применяется
        // только к «воздуху» сверх подписи и никогда не урезает саму подпись.
        float day = dayNeed + DAY_SLACK_DP * dp;
        if (day > maxDay) day = Math.max(dayNeed, maxDay);

        // Второстепенное (иконка, зазоры, %/мин/макс) ужимается, если места не хватает.
        float need = icon + probNeedW + minNeedW + maxNeedW + gaps;
        float room = width - b.pad * 2 - day - minBar;
        float s = 1f;
        if (need > room && need > 0f) {
            s = room / need;
            if (s < MIN_SECONDARY_SCALE) {
                // совсем тесно: отдаём под второстепенное и полосу (она схлопнется сама)
                minBar = 0f;
                room = width - b.pad * 2 - day;
                s = room / need;
                if (s < MIN_SECONDARY_SCALE) s = MIN_SECONDARY_SCALE;
            }
            if (s > 1f) s = 1f;
        }
        b.scale = s;
        icon *= s;
        gaps *= s;
        probNeedW *= s;
        minNeedW *= s;
        maxNeedW *= s;
        minBar *= s;

        b.dayW = day;
        b.iconSize = icon;
        b.probW = Math.max(0f, probNeedW);
        b.minW = Math.max(0f, minNeedW);
        b.maxW = Math.max(0f, maxNeedW);

        b.dayX = b.pad;
        b.iconX = b.dayX + b.dayW + GAP_DAY_ICON_DP * dp * b.scale;
        b.probRight = b.iconX + b.iconSize + GAP_ICON_PROB_DP * dp * b.scale + b.probW;
        b.minRight = b.probRight + GAP_PROB_MIN_DP * dp * b.scale + b.minW;
        b.maxRight = width - b.pad;
        b.barLeft = b.minRight + GAP_MIN_BAR_DP * dp * b.scale;
        b.barRight = b.maxRight - b.maxW - GAP_BAR_MAX_DP * dp * b.scale;
        if (b.barRight < b.barLeft) b.barRight = b.barLeft;
        return b;
    }

    /**
     * Подобрать размер шрифта под колонку: если текст шире maxW — уменьшаем кегль
     * (не ниже minRatio от базового), а остаток всё равно обрежет вызывающий ellipsize.
     * Возвращает размер, который нужно поставить в Paint.
     */
    public static float fitTextSize(float baseSize, float textW, float maxW, float minRatio) {
        if (textW <= maxW || textW <= 0f || maxW <= 0f) return baseSize;
        float k = maxW / textW;
        if (k < minRatio) k = minRatio;
        if (k > 1f) k = 1f;
        return baseSize * k;
    }
}
