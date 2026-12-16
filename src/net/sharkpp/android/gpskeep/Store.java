package net.sharkpp.android.gpskeep;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Settings and run-state in SharedPreferences.
 * Locations are deliberately NOT saved anywhere: the last fix lives only
 * in memory ({@link State}) while the process runs.
 */
public final class Store {
    private static final String PREF = "gpskeep";

    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static Policy.Config loadConfig(Context c) {
        SharedPreferences p = prefs(c);
        Policy.Config cfg = new Policy.Config();
        cfg.radiusM = p.getFloat("radiusM", (float) cfg.radiusM);
        cfg.baseIntervalSec = p.getInt("baseIntervalSec", cfg.baseIntervalSec);
        cfg.maxIntervalSec = p.getInt("maxIntervalSec", cfg.maxIntervalSec);
        cfg.factor = p.getFloat("factor", (float) cfg.factor);
        cfg.timeoutSec = p.getInt("timeoutSec", cfg.timeoutSec);
        cfg.networkAssist = p.getBoolean("networkAssist", cfg.networkAssist);
        cfg.motionWake = p.getBoolean("motionWake", cfg.motionWake);
        cfg.showCoordsInNotification = p.getBoolean("showCoords", cfg.showCoordsInNotification);
        cfg.autostart = p.getBoolean("autostart", cfg.autostart);
        return cfg;
    }

    public static void saveConfig(Context c, Policy.Config cfg) {
        prefs(c).edit()
                .putFloat("radiusM", (float) cfg.radiusM)
                .putInt("baseIntervalSec", cfg.baseIntervalSec)
                .putInt("maxIntervalSec", cfg.maxIntervalSec)
                .putFloat("factor", (float) cfg.factor)
                .putInt("timeoutSec", cfg.timeoutSec)
                .putBoolean("networkAssist", cfg.networkAssist)
                .putBoolean("motionWake", cfg.motionWake)
                .putBoolean("showCoords", cfg.showCoordsInNotification)
                .putBoolean("autostart", cfg.autostart)
                .apply();
    }

    public static boolean setupDone(Context c) { return prefs(c).getBoolean("setupDone", false); }
    public static void setSetupDone(Context c, boolean v) {
        prefs(c).edit().putBoolean("setupDone", v).apply();
    }

    /** Whether the user left tracking on. The watchdog only revives it then. */
    public static boolean wasRunning(Context c) { return prefs(c).getBoolean("wasRunning", false); }
    public static void setWasRunning(Context c, boolean v) {
        prefs(c).edit().putBoolean("wasRunning", v).apply();
    }

    // Restart bookkeeping (no location data): lets the dashboard show that
    // the watchdog actually revived the service, and when.
    public static void noteServiceStart(Context c) {
        SharedPreferences p = prefs(c);
        p.edit()
                .putInt("serviceStarts", p.getInt("serviceStarts", 0) + 1)
                .putLong("lastServiceStartMs", System.currentTimeMillis())
                .apply();
    }

    public static int serviceStarts(Context c) {
        return prefs(c).getInt("serviceStarts", 0);
    }

    public static long lastServiceStartMs(Context c) {
        return prefs(c).getLong("lastServiceStartMs", 0);
    }

    /** Developer mode, enabled by double-tapping the icon on バージョン情報. */
    public static boolean devMode(Context c) { return prefs(c).getBoolean("devMode", false); }
    public static void setDevMode(Context c, boolean v) {
        prefs(c).edit().putBoolean("devMode", v).apply();
    }

    /** In-memory-only fix value. */
    public static final class Fix {
        public double lat, lon, accuracyM, altitudeM, speedMps, bearingDeg;
        public long timeMs;
        public String provider = "";
        public boolean staying;
        public int intervalAfterSec;
        public double distanceFromAnchorM = -1;
    }
}
