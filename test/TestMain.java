import net.sharkpp.android.gpskeep.Policy;

public class TestMain {
    static int checks = 0;
    static void ok(boolean cond, String name) {
        checks++;
        if (!cond) throw new AssertionError("FAIL: " + name);
    }
    public static void main(String[] args) {
        Policy.Config cfg = new Policy.Config(); // 50m, 10s, x2, max 300s
        ok(cfg.validate() == null, "default config valid");

        // ~111 m per 0.001 deg latitude
        double d = Policy.haversineM(35.0, 139.0, 35.001, 139.0);
        ok(d > 105 && d < 118, "haversine 0.001deg lat ~111m: " + d);
        ok(Policy.haversineM(35, 139, 35, 139) == 0, "haversine zero");

        // interval growth and cap
        ok(Policy.intervalFor(cfg, 0) == 10, "interval 0");
        ok(Policy.intervalFor(cfg, 1) == 20, "interval 1");
        ok(Policy.intervalFor(cfg, 2) == 40, "interval 2");
        ok(Policy.intervalFor(cfg, 4) == 160, "interval 4");
        ok(Policy.intervalFor(cfg, 5) == 300, "interval capped");
        ok(Policy.intervalFor(cfg, 99) == 300, "interval stays capped");
        Policy.Config slow = cfg.copy(); slow.factor = 1.5;
        ok(Policy.intervalFor(slow, 2) == 23, "factor 1.5: " + Policy.intervalFor(slow, 2));
        Policy.Config flat = cfg.copy(); flat.factor = 1.0;
        ok(Policy.intervalFor(flat, 10) == 10, "factor 1.0 never grows");

        // stay test with accuracy slack (capped at radius)
        ok(Policy.isStaying(49, 5, 50), "inside radius stays");
        ok(Policy.isStaying(80, 40, 50), "accuracy slack stays");
        ok(!Policy.isStaying(120, 40, 50), "beyond radius+slack moves");
        ok(!Policy.isStaying(101, 500, 50), "slack capped at radius");

        // track: anchor, staying growth, move resets anchor+interval
        Policy.Track t = new Policy.Track();
        ok(!Policy.onFix(cfg, t, 35.0, 139.0, 5), "first fix anchors");
        ok(t.currentIntervalSec == 10, "first interval base");
        ok(Policy.onFix(cfg, t, 35.0001, 139.0, 5), "11m stays");
        ok(t.currentIntervalSec == 20 && t.stationaryCount == 1, "growth 1");
        ok(Policy.onFix(cfg, t, 35.0002, 139.0, 5), "22m from anchor stays");
        ok(t.currentIntervalSec == 40, "growth 2");
        // slow drift accumulates against the anchor, not the previous fix
        ok(!Policy.onFix(cfg, t, 35.001, 139.0, 5), "111m from anchor moves");
        ok(t.currentIntervalSec == 10 && t.stationaryCount == 0, "move resets");
        ok(Math.abs(t.anchorLat - 35.001) < 1e-9, "anchor moved");

        // failure backs off, motion reset clears it
        Policy.onFailure(cfg, t); Policy.onFailure(cfg, t);
        ok(t.currentIntervalSec == 40, "failure backoff");
        Policy.resetBackoff(cfg, t);
        ok(t.currentIntervalSec == 10 && t.stationaryCount == 0, "reset backoff");
        ok(t.hasAnchor, "reset keeps anchor");

        // validation
        Policy.Config bad = cfg.copy(); bad.maxIntervalSec = 5;
        ok(bad.validate() != null, "max < base rejected");
        bad = cfg.copy(); bad.radiusM = 1;
        ok(bad.validate() != null, "tiny radius rejected");

        System.out.println("ALL " + checks + " TESTS PASSED");
    }
}
