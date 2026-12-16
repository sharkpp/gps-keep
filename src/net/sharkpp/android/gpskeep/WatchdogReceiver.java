package net.sharkpp.android.gpskeep;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Alarm entry point. If the user left capture on, make sure the service
 * is alive and doing the right thing; the watchdog chain re-arms itself
 * here too, so it survives the service process being killed.
 */
public class WatchdogReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Store.wasRunning(context)) return;
        String action = intent != null ? intent.getAction() : null;
        // Keep the chain going no matter what happens below.
        Alarms.scheduleWatchdog(context);
        // A location foreground service cannot start without the
        // permission; wait for the next watchdog tick instead of crashing.
        if (!Perms.fineLocation(context) && !Perms.coarseLocation(context)) return;
        Intent svc = new Intent(context, GpsService.class);
        if (Alarms.ACTION_NEXT.equals(action)) {
            svc.setAction(GpsService.ACTION_TICK);
            svc.putExtra(Alarms.EXTRA_GEN, intent.getIntExtra(Alarms.EXTRA_GEN, -1));
        } else {
            svc.setAction(GpsService.ACTION_WATCHDOG);
        }
        try {
            context.startForegroundService(svc);
        } catch (Exception e) {
            try { context.startService(svc); } catch (Exception ignored) {}
        }
    }
}
