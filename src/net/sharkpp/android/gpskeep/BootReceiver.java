package net.sharkpp.android.gpskeep;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts capture after reboot / app update, if it was left on. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        Policy.Config cfg = Store.loadConfig(context);
        if (!cfg.autostart || !Store.wasRunning(context) || !Store.setupDone(context)) return;
        if (!Perms.fineLocation(context) && !Perms.coarseLocation(context)) return;
        try { GpsService.start(context); } catch (Exception ignored) {}
    }
}
