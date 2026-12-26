package com.minis.weather.location;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;

import com.minis.weather.data.Store;

/** Текущее местоположение: последняя известная точка от системы, иначе кэш, иначе Торонто. */
public final class Locator {

    private Locator() {
    }

    public static double[] locate(Context ctx, Store store) {
        double[] cached = store.lastLocation();
        if (cached == null) cached = new double[]{43.6532, -79.3832};
        if (ctx == null) return cached;
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
                && ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return cached;
        }
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return cached;
            Location best = null;
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
            if (best != null && (System.currentTimeMillis() - best.getTime()) < 24L * 3600 * 1000) {
                store.setLastLocation(best.getLatitude(), best.getLongitude());
                return new double[]{best.getLatitude(), best.getLongitude()};
            }
        } catch (SecurityException e) {
            return cached;
        } catch (RuntimeException e) {
            return cached;
        }
        return cached;
    }
}
