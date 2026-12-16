package net.sharkpp.android.gpskeep;

/**
 * Pure-Java adaptive-interval policy (unit-tested on the host).
 *
 * Rule: while fixes stay within {@code radiusM} of the anchor point, the
 * wait between fixes grows by {@code factor} each time, capped at
 * {@code maxIntervalSec}. A fix outside the radius moves the anchor and
 * resets the wait to {@code baseIntervalSec}.
 */
public final class Policy {
    private Policy() {}

    public static final class Config {
        public double radiusM = 50;
        public int baseIntervalSec = 10;
        public int maxIntervalSec = 300;
        public double factor = 2.0;
        public int timeoutSec = 60;
        public boolean networkAssist = false;
        public boolean motionWake = true;
        public boolean showCoordsInNotification = false;
        public boolean autostart = true;

        public Config copy() {
            Config c = new Config();
            c.radiusM = radiusM; c.baseIntervalSec = baseIntervalSec;
            c.maxIntervalSec = maxIntervalSec; c.factor = factor;
            c.timeoutSec = timeoutSec; c.networkAssist = networkAssist;
            c.motionWake = motionWake;
            c.showCoordsInNotification = showCoordsInNotification;
            c.autostart = autostart;
            return c;
        }

        /** Returns an error message, or null when valid. */
        public String validate() {
            if (radiusM < 5 || radiusM > 100000) return "静止とみなす範囲は 5〜100000 m で指定してください";
            if (baseIntervalSec < 1 || baseIntervalSec > 3600) return "基本の取得間隔は 1〜3600 秒で指定してください";
            if (maxIntervalSec < baseIntervalSec || maxIntervalSec > 86400)
                return "最大の取得間隔は基本間隔以上、86400 秒以下で指定してください";
            if (factor < 1.0 || factor > 10.0) return "伸ばし方は 1.0〜10.0 倍で指定してください";
            if (timeoutSec < 5 || timeoutSec > 600) return "取得のタイムアウトは 5〜600 秒で指定してください";
            return null;
        }
    }

    /** Mutable tracking state the policy advances on each fix. */
    public static final class Track {
        public boolean hasAnchor;
        public double anchorLat, anchorLon;
        public int stationaryCount;      // consecutive fixes inside the radius
        public int currentIntervalSec;   // wait chosen after the last fix
        public double lastDistanceM = -1; // distance from anchor at last fix
    }

    public static double haversineM(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * Stay test. GPS accuracy widens the radius a little (at most by the
     * radius itself) so jitter inside the error circle does not count as
     * movement, but a very coarse fix cannot mask real travel.
     */
    public static boolean isStaying(double distanceM, double accuracyM, double radiusM) {
        double slack = Math.min(Math.max(accuracyM, 0), radiusM);
        return distanceM <= radiusM + slack;
    }

    /** Wait after {@code stationaryCount} consecutive staying fixes. */
    public static int intervalFor(Config cfg, int stationaryCount) {
        double v = cfg.baseIntervalSec * Math.pow(cfg.factor, Math.max(0, stationaryCount));
        return (int) Math.min(cfg.maxIntervalSec, Math.max(cfg.baseIntervalSec, Math.round(v)));
    }

    /**
     * Feed one fix. Returns true when it counted as staying.
     * The first fix (or a moved fix) becomes the new anchor.
     */
    public static boolean onFix(Config cfg, Track t, double lat, double lon, double accuracyM) {
        if (!t.hasAnchor) {
            t.hasAnchor = true; t.anchorLat = lat; t.anchorLon = lon;
            t.stationaryCount = 0; t.lastDistanceM = 0;
            t.currentIntervalSec = cfg.baseIntervalSec;
            return false;
        }
        double d = haversineM(t.anchorLat, t.anchorLon, lat, lon);
        t.lastDistanceM = d;
        if (isStaying(d, accuracyM, cfg.radiusM)) {
            t.stationaryCount++;
            t.currentIntervalSec = intervalFor(cfg, t.stationaryCount);
            return true;
        }
        t.anchorLat = lat; t.anchorLon = lon;
        t.stationaryCount = 0;
        t.currentIntervalSec = cfg.baseIntervalSec;
        return false;
    }

    /** A failed/timed-out fix: keep the anchor, back off like staying. */
    public static int onFailure(Config cfg, Track t) {
        t.stationaryCount++;
        t.currentIntervalSec = intervalFor(cfg, t.stationaryCount);
        return t.currentIntervalSec;
    }

    /** Motion wake / manual request: forget the backoff, keep the anchor. */
    public static void resetBackoff(Config cfg, Track t) {
        t.stationaryCount = 0;
        t.currentIntervalSec = cfg.baseIntervalSec;
    }
}
