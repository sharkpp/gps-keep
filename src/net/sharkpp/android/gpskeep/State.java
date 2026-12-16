package net.sharkpp.android.gpskeep;

/**
 * Live snapshot shared between the service (writer) and the dashboard
 * (reader, polling). Persisted facts live in {@link Store}.
 */
public final class State {
    public static final int STOPPED = 0;
    public static final int ACQUIRING = 1;  // GPS on, waiting for a fix
    public static final int WAITING = 2;    // GPS off, counting down to next fix
    public static final int ERROR = 3;      // no permission / provider off / timeout

    public static volatile int mode = STOPPED;
    public static volatile String message = "";
    public static volatile Store.Fix lastFix;
    public static volatile int currentIntervalSec;
    public static volatile int stationaryCount;
    public static volatile long nextFixAtElapsedMs; // SystemClock.elapsedRealtime base
    public static volatile long acquiringSinceElapsedMs;
    public static volatile long stationarySinceMs;  // wall clock, 0 = not staying
    public static volatile double anchorLat, anchorLon;
    public static volatile boolean hasAnchor;
    public static volatile int satellitesUsed = -1;
    public static volatile int satellitesTotal = -1;
    public static volatile int fixCount;
    public static volatile int failureCount;
    public static volatile long serviceStartedMs;
    public static volatile long heartbeatElapsedMs;

    private State() {}

    public static boolean running() { return mode != STOPPED; }
}
