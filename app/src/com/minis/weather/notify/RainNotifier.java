package com.minis.weather.notify;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import com.minis.weather.MainActivity;
import com.minis.weather.R;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Models;
import com.minis.weather.data.Parse;
import com.minis.weather.data.Store;

/** Уведомление «скоро дождь» по minutely_15 (DESIGN.md 4.7). */
public final class RainNotifier {

    public static final String CHANNEL = "rain";
    private static final int NOTIF_ID = 7301;

    private RainNotifier() {
    }

    public static void createChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, ctx.getString(R.string.rain_channel),
                NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription(ctx.getString(R.string.rain_hint));
        nm.createNotificationChannel(ch);
    }

    public static boolean canNotify(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33
                && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    /** Проверка и, если нужно, показ уведомления. Возвращает true, если уведомление показано. */
    public static boolean check(Context ctx, Store store, Models.City city) {
        return check(ctx, store, city, false);
    }

    /**
     * Проверка прогноза minutely_15 и показ уведомления при необходимости.
     * Сохраняет время и краткий итог последней проверки в Store (для диагностики в настройках).
     */
    public static boolean check(Context ctx, Store store, Models.City city, boolean force) {
        if (!store.rainEnabled() || city == null) return false;
        long now = System.currentTimeMillis();
        Models.MinutelyRain m = Fetchers.minutely(store, city, force);
        if (m == null || m.timeIso.length == 0) {
            noteCheck(store, now, "net");
            return false;
        }
        String eventKey = store.get(Store.K_RAIN_EVENT, "");
        boolean active = eventKey.length() > 0;
        double thr = store.rainThreshold();
        RainAlert.Decision d = RainAlert.decide(m, thr, active, now, m.utcOffsetSec);
        if (d.resetEvent) store.set(Store.K_RAIN_EVENT, "");
        if (d.slot < 0) {
            noteCheck(store, now, "dry");
            return false;
        }
        if (!d.notify) {
            noteCheck(store, now, active ? "active" : "wet");
            return false;
        }
        // N7: не чаще одного раза в 3 часа, даже если это новое событие
        long lastNotify = store.prefs().getLong(Store.K_RAIN_LAST_NOTIFY, 0L);
        if (!RainAlert.gapOk(lastNotify, now)) {
            noteCheck(store, now, "gap");
            return false;
        }
        if (!canNotify(ctx)) {
            noteCheck(store, now, "perm");
            return false;
        }

        String when = Parse.hm(d.timeIso);
        String amount = com.minis.weather.data.Fmt.precip(d.precipMm, store.units());
        int title = d.snow ? R.string.notif_snow_title : R.string.notif_rain_title;
        int text = d.snow ? R.string.notif_snow_text : R.string.notif_rain_text;

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            noteCheck(store, now, "nm");
            return false;
        }
        createChannel(ctx);
        Notification n = buildNotification(ctx, ctx.getString(title), ctx.getString(text, when, amount));
        nm.notify(NOTIF_ID, n);
        store.set(Store.K_RAIN_EVENT, RainAlert.eventKey(d));
        store.prefs().edit().putLong(Store.K_RAIN_LAST_NOTIFY, now).apply();
        noteCheck(store, now, "sent:" + when);
        return true;
    }

    /** Отправить тестовое уведомление (кнопка в настройках) — проверяет права, канал и показ. */
    public static boolean sendTest(Context ctx) {
        if (!canNotify(ctx)) return false;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;
        createChannel(ctx);
        Notification n = buildNotification(ctx,
                ctx.getString(R.string.rain_test_notif_title),
                ctx.getString(R.string.rain_test_notif_text));
        nm.notify(NOTIF_ID + 1, n);
        return true;
    }

    private static Notification buildNotification(Context ctx, String title, String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL)
                : new Notification.Builder(ctx);
        b.setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true);
        Intent open = new Intent(ctx, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        b.setContentIntent(PendingIntent.getActivity(ctx, 0, open, flags));
        return b.build();
    }

    private static void noteCheck(Store store, long now, String status) {
        try {
            store.prefs().edit()
                    .putLong(Store.K_RAIN_LAST_CHECK, now)
                    .putString(Store.K_RAIN_LAST_STATUS, status)
                    .apply();
        } catch (RuntimeException ignored) {
        }
    }
}
