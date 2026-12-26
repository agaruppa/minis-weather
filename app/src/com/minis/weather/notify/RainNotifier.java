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
        if (!store.rainEnabled() || city == null) return false;
        Models.MinutelyRain m = Fetchers.minutely(store, city, false);
        if (m == null || m.timeIso.length == 0) return false;
        long now = System.currentTimeMillis();
        String eventKey = store.get(Store.K_RAIN_EVENT, "");
        boolean active = eventKey.length() > 0;
        RainAlert.Decision d = RainAlert.decide(m, store.rainThreshold(), active, now, m.utcOffsetSec);
        if (d.resetEvent) store.set(Store.K_RAIN_EVENT, "");
        if (d.slot < 0 || !d.notify) return false;
        // N7: не чаще одного раза в 3 часа, даже если это новое событие
        long lastNotify = store.prefs().getLong(Store.K_RAIN_LAST_NOTIFY, 0L);
        if (!RainAlert.gapOk(lastNotify, now)) return false;
        if (!canNotify(ctx)) return false;

        store.set(Store.K_RAIN_EVENT, RainAlert.eventKey(d));
        store.prefs().edit().putLong(Store.K_RAIN_LAST_NOTIFY, now).apply();

        String when = Parse.hm(d.timeIso);
        String amount = com.minis.weather.data.Fmt.precip(d.precipMm, store.units());
        int title = d.snow ? R.string.notif_snow_title : R.string.notif_rain_title;
        int text = d.snow ? R.string.notif_snow_text : R.string.notif_rain_text;

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL)
                : new Notification.Builder(ctx);
        b.setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(ctx.getString(title))
                .setContentText(ctx.getString(text, when, amount))
                .setAutoCancel(true);
        Intent open = new Intent(ctx, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        b.setContentIntent(PendingIntent.getActivity(ctx, 0, open, flags));
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;
        nm.notify(NOTIF_ID, b.build());
        return true;
    }
}
