package com.minis.weather.notify;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;

import com.minis.weather.data.Store;
import com.minis.weather.widget.WeatherWidget;

/**
 * Планировщик фоновых обновлений на JobScheduler (setPeriodic + setPersisted).
 * Задача переживает перезагрузку и обновление приложения, поэтому отдельный
 * BootReceiver больше не нужен. Требуется сеть любого типа (NETWORK_TYPE_ANY).
 */
public final class Schedule {

    /** Идентификатор задачи в JobScheduler. */
    public static final int JOB_ID = 4201;
    /** Минимальный период периодической задачи JobScheduler. */
    public static final long MIN_PERIOD_MS = 15L * 60L * 1000L;

    private Schedule() {
    }

    public static boolean needed(Context ctx) {
        Store st = new Store(ctx);
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, WeatherWidget.class));
        return (ids != null && ids.length > 0) || st.rainEnabled();
    }

    /** Период задачи в миллисекундах: из настроек, но не чаще 15 минут (лимит JobScheduler). */
    public static long periodMs(int refreshMinutes) {
        long ms = refreshMinutes * 60L * 1000L;
        return ms < MIN_PERIOD_MS ? MIN_PERIOD_MS : ms;
    }

    public static void sync(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!needed(ctx)) {
            js.cancel(JOB_ID);
            return;
        }
        Store st = new Store(ctx);
        // Когда включены уведомления об осадках — проверяем каждые 15 минут (минимум
        // JobScheduler), иначе при интервале 30–60 мин + Doze часовое окно проскакивает мимо.
        long wantPeriod = st.rainEnabled() ? MIN_PERIOD_MS : periodMs(st.refreshMinutes());
        JobInfo existing = js.getPendingJob(JOB_ID);
        if (existing != null && existing.isPersisted()
                && existing.getIntervalMillis() == wantPeriod) {
            // Задача уже стоит с тем же периодом — не сбрасываем таймер cancel+schedule.
            return;
        }
        js.cancel(JOB_ID);
        JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(ctx, RefreshJob.class))
                .setPeriodic(wantPeriod)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build();
        try {
            js.schedule(ji);
        } catch (RuntimeException e) {
            // лимит задач исчерпан или JobScheduler недоступен — обновление остаётся ручным
        }
    }
}
