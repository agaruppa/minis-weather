package com.minis.weather.ui;

import com.minis.weather.data.Store;

/**
 * 1.0.13: единственный источник радиусов скругления. «Магических» чисел в экранах больше нет:
 * кнопки берут радиус отсюда (настройка «Скругление кнопок»), карточки — {@link #CARD_DP},
 * мелкие плашки/поля — {@link #SMALL_DP}.
 *
 * Значение кнопок — статическое (у приложения один процесс): его выставляет
 * {@link #sync(Store)} на старте (App.onCreate) и слайдер настроек через {@link #setButtonDp(int)}.
 */
public final class Radii {

    private Radii() {
    }

    /** Радиус карточек (было 20/14 в разных местах — свели к одному токену). */
    public static final int CARD_DP = 24;
    /** Радиус мелких плашек, полей ввода, строк (было 12). */
    public static final int SMALL_DP = 12;
    /** Пределы настройки «Скругление кнопок» и шаг слайдера. */
    public static final int MIN_DP = 0, MAX_DP = 24, STEP_DP = 4, DEFAULT_DP = 24;

    private static int buttonDp = DEFAULT_DP;

    /** Приводит значение к сетке шага и обрезает по пределам (чистая функция). */
    public static int clamp(int v) {
        if (v <= MIN_DP) return MIN_DP;
        if (v >= MAX_DP) return MAX_DP;
        int snapped = Math.round(v / (float) STEP_DP) * STEP_DP;
        if (snapped < MIN_DP) snapped = MIN_DP;
        if (snapped > MAX_DP) snapped = MAX_DP;
        return snapped;
    }

    /** Текущий радиус кнопок (dp). */
    public static int buttonDp() {
        return buttonDp;
    }

    /** Установить радиус кнопок (dp), с приведением к сетке; возвращает принятое значение. */
    public static int setButtonDp(int v) {
        buttonDp = clamp(v);
        return buttonDp;
    }

    /** Прочитать настройку из prefs и применить (вызывается в App.onCreate). */
    public static void sync(Store store) {
        buttonDp = store == null ? DEFAULT_DP : clamp(store.buttonRadius());
    }
}
