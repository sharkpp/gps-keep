package net.sharkpp.android.gpskeep;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

/**
 * Wake-up alarms, the part that keeps capture alive while the device
 * sleeps: one for the next fix, one watchdog that revives the service
 * if the process was killed. Exact when the user granted it in setup,
 * allow-while-idle otherwise (still wakes from Doze, may batch a bit).
 */
public final class Alarms {
    public static final String ACTION_NEXT = "net.sharkpp.android.gpskeep.ALARM_NEXT";
    public static final String ACTION_WATCHDOG = "net.sharkpp.android.gpskeep.ALARM_WATCHDOG";
    public static final String EXTRA_GEN = "gen";

    public static final long WATCHDOG_INTERVAL_MS = 5 * 60 * 1000L;

    private Alarms() {}

    public static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    private static PendingIntent pending(Context c, String action, int gen) {
        Intent i = new Intent(c, WatchdogReceiver.class).setAction(action);
        i.putExtra(EXTRA_GEN, gen);
        return PendingIntent.getBroadcast(c, action.hashCode(), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c, String action, int gen, long delayMs) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = SystemClock.elapsedRealtime() + Math.max(0, delayMs);
        PendingIntent pi = pending(c, action, gen);
        try {
            if (canExact(c)) {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            // Exact-alarm grant revoked between check and call.
            try { am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi); }
            catch (Exception ignored) {}
        }
    }

    public static void scheduleNextFix(Context c, int gen, long delayMs) {
        schedule(c, ACTION_NEXT, gen, delayMs);
    }

    public static void scheduleWatchdog(Context c) {
        schedule(c, ACTION_WATCHDOG, 0, WATCHDOG_INTERVAL_MS);
    }

    public static void scheduleWatchdogIn(Context c, long delayMs) {
        schedule(c, ACTION_WATCHDOG, 0, delayMs);
    }

    public static void cancelAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(pending(c, ACTION_NEXT, 0));
        am.cancel(pending(c, ACTION_WATCHDOG, 0));
    }
}
