package net.sharkpp.android.gpskeep;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.PowerManager;

/** Permission / device-state checks shared by setup, dashboard and service. */
public final class Perms {
    public static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";

    private Perms() {}

    public static boolean granted(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean fineLocation(Context c) {
        return granted(c, Manifest.permission.ACCESS_FINE_LOCATION);
    }

    public static boolean coarseLocation(Context c) {
        return granted(c, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    public static boolean backgroundLocation(Context c) {
        return Build.VERSION.SDK_INT < 29
                || granted(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION);
    }

    public static boolean notifications(Context c) {
        return Build.VERSION.SDK_INT < 33 || granted(c, POST_NOTIFICATIONS);
    }

    public static boolean locationServicesOn(Context c) {
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        if (Build.VERSION.SDK_INT >= 28) return lm.isLocationEnabled();
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    public static boolean gpsProviderOn(Context c) {
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        return lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    public static boolean ignoringBatteryOptimizations(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }
}
