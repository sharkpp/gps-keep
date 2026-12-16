package net.sharkpp.android.gpskeep;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.TriggerEvent;
import android.hardware.TriggerEventListener;
import android.hardware.SensorManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * Always-on GPS capture with an adaptive wait between fixes, built to
 * not die quietly:
 *
 * - Foreground service (location type) with a persistent status
 *   notification; START_STICKY, stopWithTask=false.
 * - Each cycle is a one-shot acquisition: register, take the first fix,
 *   unregister (GPS chip can power down), then wait {@link Policy}'s
 *   interval. Staying inside the radius stretches the wait to the cap;
 *   leaving it (or a significant-motion trigger) resets it.
 * - The next cycle is reserved with a wake-up alarm (exact when
 *   granted), not just a Handler, so Doze cannot swallow it.
 * - A watchdog alarm every 5 minutes revives the service if the process
 *   was killed, and unsticks a cycle that overran its timeout.
 * - Boot / app-update restart, task-removal restart, and every failure
 *   path retries instead of stopping. Only the user's 停止 stops it.
 * - Locations are never written to storage.
 */
public class GpsService extends Service implements LocationListener {
    public static final String ACTION_START = "net.sharkpp.android.gpskeep.START";
    public static final String ACTION_STOP = "net.sharkpp.android.gpskeep.STOP";
    public static final String ACTION_NOW = "net.sharkpp.android.gpskeep.NOW";
    public static final String ACTION_RELOAD = "net.sharkpp.android.gpskeep.RELOAD";
    public static final String ACTION_TICK = "net.sharkpp.android.gpskeep.TICK";
    public static final String ACTION_WATCHDOG = "net.sharkpp.android.gpskeep.WATCHDOG";
    public static final String ACTION_RENOTIFY = "net.sharkpp.android.gpskeep.RENOTIFY";

    private static final String CHANNEL = "gpskeep_status";
    private static final int NOTIF_ID = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Policy.Track track = new Policy.Track();
    private LocationManager lm;
    private SensorManager sm;
    private Sensor motionSensor;
    private PowerManager.WakeLock wakeLock;
    private boolean acquiring;
    private boolean assistStarted;
    private int scheduleGen;
    private GnssStatus.Callback gnssCallback;

    private final Runnable timeout = this::onTimeout;
    private final Runnable assist = this::startNetworkAssist;
    private final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            State.heartbeatElapsedMs = SystemClock.elapsedRealtime();
            checkStuck();
            if (State.running()) {
                updateNotification();
                handler.postDelayed(this, 60 * 1000L);
            }
        }
    };

    private final TriggerEventListener motionListener = new TriggerEventListener() {
        @Override public void onTrigger(TriggerEvent e) {
            // Movement while waiting: acquire now, drop the backoff.
            Policy.resetBackoff(Store.loadConfig(GpsService.this), track);
            syncState();
            if (State.mode == State.WAITING) {
                scheduleGen++; // invalidate the pending wake-up
                startAcquire();
            }
        }
    };

    public static void start(Context c) {
        Intent i = new Intent(c, GpsService.class).setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    public static void send(Context c, String action) {
        try { c.startService(new Intent(c, GpsService.class).setAction(action)); }
        catch (Exception ignored) {}
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm != null) motionSensor = sm.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gpskeep:acquire");
            wakeLock.setReferenceCounted(false);
        }
        createChannel();
        State.serviceStartedMs = System.currentTimeMillis();
        State.heartbeatElapsedMs = SystemClock.elapsedRealtime();
        Store.noteServiceStart(this);
        registerGnss();
        handler.removeCallbacks(heartbeat);
        handler.postDelayed(heartbeat, 60 * 1000L);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            // The only way capture stops: the user asked.
            Store.setWasRunning(this, false);
            Alarms.cancelAll(this);
            shutdown();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        State.heartbeatElapsedMs = SystemClock.elapsedRealtime();
        if (State.mode == State.STOPPED) State.mode = State.ACQUIRING;
        try {
            startForeground(NOTIF_ID, buildNotification(),
                    Build.VERSION.SDK_INT >= 29
                            ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0);
        } catch (Exception e) {
            // E.g. location permission revoked: stay revivable via the
            // watchdog instead of crash-looping.
            State.mode = State.ERROR;
            State.message = "開始できませんでした（位置情報の許可を確認してください）";
            updateNotification();
            Alarms.scheduleWatchdogIn(this, 60 * 1000L);
            stopSelf();
            return START_NOT_STICKY;
        }
        Store.setWasRunning(this, true);
        Alarms.scheduleWatchdog(this);

        if (ACTION_NOW.equals(action)) {
            Policy.resetBackoff(Store.loadConfig(this), track);
            scheduleGen++;
            if (!acquiring) startAcquire(); else updateNotification();
        } else if (ACTION_TICK.equals(action)) {
            int gen = intent.getIntExtra(Alarms.EXTRA_GEN, -1);
            if (!acquiring && (gen == scheduleGen || State.mode != State.WAITING)) {
                startAcquire();
            }
        } else if (ACTION_WATCHDOG.equals(action)) {
            if (!checkStuck() && !acquiring && State.mode == State.STOPPED) startAcquire();
            updateNotification();
        } else if (ACTION_RELOAD.equals(action)) {
            Policy.Config cfg = Store.loadConfig(this);
            track.currentIntervalSec = Policy.intervalFor(cfg, track.stationaryCount);
            armMotion(cfg);
            syncState();
            updateNotification();
        } else if (ACTION_RENOTIFY.equals(action)) {
            updateNotification();
        } else if (!acquiring && State.mode != State.WAITING && State.mode != State.ERROR) {
            startAcquire();
        } else {
            checkStuck();
            updateNotification();
        }
        return START_STICKY;
    }

    /** Returns true when it had to unstick something. */
    private boolean checkStuck() {
        if (!State.running()) return false;
        Policy.Config cfg = Store.loadConfig(this);
        long now = SystemClock.elapsedRealtime();
        if (acquiring && State.acquiringSinceElapsedMs > 0
                && now - State.acquiringSinceElapsedMs > (cfg.timeoutSec + 60) * 1000L) {
            // Fix callback never arrived; cut the cycle and retry.
            onTimeout();
            return true;
        }
        if ((State.mode == State.WAITING || State.mode == State.ERROR)
                && State.nextFixAtElapsedMs > 0
                && now - State.nextFixAtElapsedMs > 90 * 1000L) {
            startAcquire();
            return true;
        }
        return false;
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        // Swiping the app away must not stop capture.
        if (Store.wasRunning(this)) {
            Alarms.scheduleWatchdogIn(this, 2000);
            try { start(this); } catch (Exception ignored) {}
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override public void onDestroy() {
        boolean revive = Store.wasRunning(this) && State.mode != State.ERROR;
        shutdown();
        if (revive) Alarms.scheduleWatchdogIn(this, 5000);
        super.onDestroy();
    }

    private void shutdown() {
        handler.removeCallbacksAndMessages(null);
        stopUpdates();
        disarmMotion();
        if (lm != null && gnssCallback != null) {
            try { lm.unregisterGnssStatusCallback(gnssCallback); } catch (Exception ignored) {}
        }
        State.mode = State.STOPPED;
        State.message = "";
    }

    // ---- acquisition cycle ----

    private void startAcquire() {
        if (acquiring) return;
        Policy.Config cfg = Store.loadConfig(this);
        if (!Perms.fineLocation(this) && !Perms.coarseLocation(this)) {
            fail("位置情報の許可がありません。初期設定で許可してください", 60);
            return;
        }
        if (!Perms.locationServicesOn(this) || !Perms.gpsProviderOn(this)) {
            fail("端末の位置情報（GPS）がオフです", 60);
            return;
        }
        acquiring = true;
        assistStarted = false;
        State.mode = State.ACQUIRING;
        State.message = "";
        State.acquiringSinceElapsedMs = SystemClock.elapsedRealtime();
        State.nextFixAtElapsedMs = 0;
        if (wakeLock != null) {
            try { wakeLock.acquire((cfg.timeoutSec + 30) * 1000L); }
            catch (Exception ignored) {}
        }
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, this,
                    Looper.getMainLooper());
        } catch (Exception e) {
            stopUpdates();
            fail("GPS を開始できませんでした: " + e.getMessage(), 60);
            return;
        }
        handler.postDelayed(timeout, cfg.timeoutSec * 1000L);
        if (cfg.networkAssist) handler.postDelayed(assist, cfg.timeoutSec * 500L);
        updateNotification();
    }

    private void startNetworkAssist() {
        if (!acquiring || assistStarted) return;
        assistStarted = true;
        try {
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0, 0, this,
                    Looper.getMainLooper());
        } catch (Exception ignored) {}
    }

    private void stopUpdates() {
        acquiring = false;
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(assist);
        if (lm != null) {
            try { lm.removeUpdates(this); } catch (Exception ignored) {}
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            try { wakeLock.release(); } catch (Exception ignored) {}
        }
    }

    @Override public void onLocationChanged(Location loc) {
        if (!acquiring) return;
        stopUpdates();
        Policy.Config cfg = Store.loadConfig(this);
        double acc = loc.hasAccuracy() ? loc.getAccuracy() : -1;
        boolean staying = Policy.onFix(cfg, track, loc.getLatitude(), loc.getLongitude(), acc);
        if (staying) {
            if (State.stationarySinceMs == 0) State.stationarySinceMs = System.currentTimeMillis();
        } else {
            State.stationarySinceMs = 0;
        }
        Store.Fix f = new Store.Fix();
        f.lat = loc.getLatitude(); f.lon = loc.getLongitude();
        f.accuracyM = acc;
        f.altitudeM = loc.hasAltitude() ? loc.getAltitude() : Double.NaN;
        f.speedMps = loc.hasSpeed() ? loc.getSpeed() : -1;
        f.bearingDeg = loc.hasBearing() ? loc.getBearing() : -1;
        f.timeMs = loc.getTime() > 0 ? loc.getTime() : System.currentTimeMillis();
        f.provider = loc.getProvider() != null ? loc.getProvider() : "";
        f.staying = staying;
        f.intervalAfterSec = track.currentIntervalSec;
        f.distanceFromAnchorM = track.lastDistanceM;
        State.lastFix = f; // memory only, never persisted
        State.fixCount++;
        State.mode = State.WAITING;
        scheduleWake(cfg, track.currentIntervalSec);
    }

    private void onTimeout() {
        if (!acquiring) return;
        stopUpdates();
        Policy.Config cfg = Store.loadConfig(this);
        State.failureCount++;
        int wait = Policy.onFailure(cfg, track);
        State.message = "取得できませんでした（タイムアウト " + cfg.timeoutSec + "秒）";
        State.mode = State.WAITING;
        scheduleWake(cfg, wait);
    }

    /** Permission/provider problem: show the error, keep retrying. */
    private void fail(String message, int retrySec) {
        State.mode = State.ERROR;
        State.message = message;
        State.currentIntervalSec = retrySec;
        scheduleWake(Store.loadConfig(this), retrySec);
    }

    /**
     * Reserve the next cycle twice over: a Handler for the alive-process
     * case and a wake-up alarm for the sleeping/killed case. The
     * generation counter makes whichever fires second a no-op.
     */
    private void scheduleWake(Policy.Config cfg, int waitSec) {
        syncState();
        State.nextFixAtElapsedMs = SystemClock.elapsedRealtime() + waitSec * 1000L;
        armMotion(cfg);
        final int gen = ++scheduleGen;
        handler.postDelayed(() -> {
            if (gen == scheduleGen && !acquiring && State.running()) startAcquire();
        }, waitSec * 1000L);
        Alarms.scheduleNextFix(this, gen, waitSec * 1000L);
        Alarms.scheduleWatchdog(this);
        updateNotification();
    }

    private void syncState() {
        State.currentIntervalSec = track.currentIntervalSec;
        State.stationaryCount = track.stationaryCount;
        State.hasAnchor = track.hasAnchor;
        State.anchorLat = track.anchorLat;
        State.anchorLon = track.anchorLon;
    }

    // ---- significant motion ----

    private void armMotion(Policy.Config cfg) {
        disarmMotion();
        if (cfg.motionWake && sm != null && motionSensor != null) {
            try { sm.requestTriggerSensor(motionListener, motionSensor); }
            catch (Exception ignored) {}
        }
    }

    private void disarmMotion() {
        if (sm != null && motionSensor != null) {
            try { sm.cancelTriggerSensor(motionListener, motionSensor); }
            catch (Exception ignored) {}
        }
    }

    // ---- GNSS satellite counts (dashboard) ----

    private void registerGnss() {
        if (lm == null) return;
        gnssCallback = new GnssStatus.Callback() {
            @Override public void onSatelliteStatusChanged(GnssStatus status) {
                int used = 0;
                for (int i = 0; i < status.getSatelliteCount(); i++) {
                    if (status.usedInFix(i)) used++;
                }
                State.satellitesTotal = status.getSatelliteCount();
                State.satellitesUsed = used;
            }
        };
        try { lm.registerGnssStatusCallback(gnssCallback, handler); }
        catch (Exception ignored) {}
    }

    @Override public void onProviderEnabled(String provider) {
        if (State.mode == State.ERROR) {
            scheduleGen++;
            startAcquire();
        }
    }

    @Override public void onProviderDisabled(String provider) {
        if (LocationManager.GPS_PROVIDER.equals(provider) && acquiring) {
            stopUpdates();
            fail("GPS がオフになりました", 60);
        }
    }

    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    // ---- notification ----

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "GPS の状態", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("捕捉中／待機中などの状態を常時表示します");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification());
    }

    private int iconForState() {
        switch (State.mode) {
            case State.ACQUIRING: return R.drawable.ic_stat_searching;
            case State.ERROR: return R.drawable.ic_stat_error;
            case State.WAITING:
                return State.stationaryCount > 0
                        ? R.drawable.ic_stat_staying : R.drawable.ic_stat_fixed;
            default: return R.drawable.ic_stat_fixed;
        }
    }

    private Notification buildNotification() {
        Policy.Config cfg = Store.loadConfig(this);
        String title;
        StringBuilder text = new StringBuilder();
        switch (State.mode) {
            case State.ACQUIRING:
                title = "GPS 捕捉中…";
                if (State.lastFix != null) {
                    text.append("前回 ").append(Ui.fmtTime(State.lastFix.timeMs));
                }
                break;
            case State.ERROR:
                title = "GPS エラー（再試行中）";
                text.append(State.message);
                break;
            case State.WAITING:
            default:
                title = State.stationaryCount > 0 ? "静止中・間隔を延長中" : "GPS 捕捉済み";
                long remain = State.nextFixAtElapsedMs > 0
                        ? Math.max(0, (State.nextFixAtElapsedMs
                                - SystemClock.elapsedRealtime()) / 1000)
                        : State.currentIntervalSec;
                text.append("次回取得まで ").append(Ui.fmtDuration(remain));
                text.append("（間隔 ").append(Ui.fmtDuration(State.currentIntervalSec));
                if (State.currentIntervalSec >= cfg.maxIntervalSec) text.append("・上限");
                text.append("）");
                if (State.lastFix != null) {
                    text.append("\n前回 ").append(Ui.fmtTime(State.lastFix.timeMs));
                    if (State.lastFix.accuracyM >= 0) {
                        text.append(String.format(java.util.Locale.JAPAN,
                                " ±%.0fm", State.lastFix.accuracyM));
                    }
                }
                break;
        }
        if (cfg.showCoordsInNotification && State.lastFix != null) {
            if (text.length() > 0) text.append("\n");
            text.append(Ui.fmtCoord(State.lastFix.lat, State.lastFix.lon));
        }

        PendingIntent openPi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class)
                        .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent nowPi = PendingIntent.getService(this, 1,
                new Intent(this, GpsService.class).setAction(ACTION_NOW),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopPi = PendingIntent.getService(this, 2,
                new Intent(this, GpsService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent deletePi = PendingIntent.getService(this, 3,
                new Intent(this, GpsService.class).setAction(ACTION_RENOTIFY),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return b.setSmallIcon(iconForState())
                .setContentTitle(title)
                .setContentText(text.toString())
                .setStyle(new Notification.BigTextStyle().bigText(text.toString()))
                .setContentIntent(openPi)
                .setDeleteIntent(deletePi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(
                                this, R.drawable.ic_stat_fixed), "今すぐ取得", nowPi).build())
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(
                                this, R.drawable.ic_stat_error), "停止", stopPi).build())
                .build();
    }
}
