package com.minis.weather.widget;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 1.0.17: обновление виджетов откладывается и уходит с UI-потока.
 *
 * Ползунок в настройках двигается часто, а updateAll() перерисовывает все виджеты
 * (в том числе текст в Bitmap). Раньше это вызывалось прямо из обработчика слайдера
 * на главном потоке — интерфейс подтормаживал. Теперь: 400 мс тишины после последнего
 * изменения (debounce) и одна фоновая задача на всё обновление.
 */
public final class WidgetUpdater {

    /** Пауза после последнего изменения настройки, мс. */
    public static final long DEBOUNCE_MS = 400;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService BG = Executors.newSingleThreadExecutor();
    private static volatile Context appCtx;

    private static final Runnable FIRE = new Runnable() {
        @Override
        public void run() {
            final Context c = appCtx;
            if (c == null) return;
            BG.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        WeatherWidget.updateAll(c);
                    } catch (RuntimeException ignored) {
                    }
                }
            });
        }
    };

    private WidgetUpdater() {
    }

    /** Отложить обновление всех виджетов на DEBOUNCE_MS; повторный вызов сбрасывает таймер. */
    public static void schedule(Context ctx) {
        if (ctx != null) appCtx = ctx.getApplicationContext();
        MAIN.removeCallbacks(FIRE);
        MAIN.postDelayed(FIRE, DEBOUNCE_MS);
    }
}
