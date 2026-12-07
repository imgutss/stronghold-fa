package org.stronghold.port;

/**
 * Plain JVM checks for the "full map" mode arithmetic.
 * Run with: java org.stronghold.port.MapModeTest
 */
public final class MapModeTest {

    private static int failures = 0;

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
        if (!ok) failures++;
    }

    /** TouchControls.worldResolution exactly as the game computes it. */
    private static int[] reference(int i, int i2, boolean z) {
        int max = Math.max(i, i2);
        int max2 = Math.max(1, Math.min(i, i2));
        double max3 = Math.max(1.3333333333333333d, Math.min(3.0d, z ? max / max2 : 1.7777777777777777d));
        double d = max2;
        int max4 = Math.max(600, (int) Math.floor(d * Math.min(1.0d,
                Math.min(4056.0d / ((int) Math.round(d * max3)), 2076.0d / d))));
        return new int[]{Math.max(800, Math.min(Math.min(4056, max4 * 3) & (-8),
                (((int) Math.round(max4 * max3)) + 7) & (-8))), max4};
    }

    private static String show(int[] r) {
        return r[0] + "x" + r[1] + (r.length > 2 ? " ui " + r[2] : "");
    }

    public static void main(String[] args) {
        // 1. the world-mode rule is the game's own
        boolean same = true;
        int[][] cases = {{1286, 600}, {2400, 1200}, {1920, 900}, {800, 600}, {4056, 2076}, {2560, 1440},
                {3600, 1680}, {1016, 600}, {2076, 1038}, {1280, 720}, {1024, 768}, {9999, 3000}};
        for (int[] c : cases) {
            int[] a = MapMode.worldResolution(c[0], c[1]);
            int[] b = reference(c[0], c[1], true);
            if (a[0] != b[0] || a[1] != b[1]) {
                same = false;
                System.out.println("  " + c[0] + "x" + c[1] + " -> " + show(a) + " expected " + show(b));
            }
        }
        check(same, "worldResolution equals TouchControls.worldResolution for " + cases.length + " modes");

        // 2. the phone this was built for: 1200x600 (2:1, auto) and 1440x720 (classic)
        int[] r = MapMode.mode(0, false, 1200, 600, 120);
        check(r[0] == 1200 && r[1] == 600 && r[2] == 120, "level 0 keeps the mode: " + show(r));
        r = MapMode.mode(2, false, 1200, 600, 120);
        check(r[0] == 2400 && r[1] == 1200 && r[2] == 200, "level 2 doubles 1200x600: " + show(r));
        r = MapMode.mode(1, false, 1200, 600, 120);
        check(r[0] == 1800 && r[1] == 900 && r[2] == 180, "level 1 gives 1800x900: " + show(r));
        r = MapMode.mode(2, true, 1440, 720, 100);
        check(r[0] == 2400 && r[1] == 1200 && r[2] == 167, "classic level 2 from 1440x720: " + show(r));
        r = MapMode.mode(1, true, 1440, 720, 100);
        check(r[0] == 2160 && r[1] == 1080 && r[2] == 150, "classic level 1 from 1440x720: " + show(r));
        r = MapMode.mode(2, true, 1280, 720, 100);
        check(r[0] == 2136 && r[1] == 1200 && r[2] == 167, "classic level 2 from 1280x720: " + show(r));
        r = MapMode.mode(2, true, 960, 720, 100);
        check(r[0] == 1920 && r[1] == 1440 && r[2] == 200, "classic level 2 from 960x720: " + show(r));

        // 3. a mode the game already enlarged is never shrunk, only capped
        r = MapMode.mode(2, false, 2400, 1200, 200);
        check(r[0] >= 2400 && r[1] >= 1200 && r[0] * r[1] <= MapMode.MAX_PIXELS && r[2] == 200,
                "an already large mode only grows up to the cap: " + show(r));
        r = MapMode.mode(2, false, 1920, 900, 150);
        check(r[0] * r[1] <= MapMode.MAX_PIXELS && r[0] >= 1920 && r[1] >= 900 && r[2] == 200,
                "a 1920x900 base is capped, not doubled: " + show(r));

        // 4. every level of a grid of real base modes stays inside the engine's limits
        int bad = 0, n = 0;
        int[] classicHeights = {600, 720, 768, 900, 1080};
        for (int h = 600; h <= 1200; h += 20) {
            for (double aspect = 1.2; aspect <= 3.01; aspect += 0.1) {
                int[] base = reference((int) Math.round(h * aspect), h, true);   // what the game chooses
                for (int level = 1; level <= 2; level++) {
                    int[] m = MapMode.mode(level, false, base[0], base[1], 120);
                    n++;
                    boolean ok = m[0] >= base[0] && m[1] >= base[1] && m[0] >= 800 && m[1] >= 600
                            && m[0] <= 4056 && m[1] <= 2076 && (m[0] & 7) == 0 && m[0] <= m[1] * 3
                            && m[0] * 3 >= m[1] * 4 && m[2] >= 120 && m[2] <= 200
                            && (m[0] == base[0] && m[1] == base[1] || m[0] * m[1] <= MapMode.MAX_PIXELS);
                    if (!ok) {
                        bad++;
                        if (bad < 6) System.out.println("  bad " + show(base) + " level " + level + " -> " + show(m));
                    }
                }
            }
        }
        for (int h : classicHeights) {
            for (double aspect = 4.0 / 3.0; aspect <= 3.01; aspect += 0.1) {
                int w = Math.max(800, Math.min(2560, ((int) Math.round(h * Math.max(4.0 / 3.0, aspect)) + 7) & ~7));
                for (int level = 1; level <= 2; level++) {
                    int[] m = MapMode.mode(level, true, w, h, 100);
                    n++;
                    boolean ok = m[0] >= w && m[1] >= h && m[0] >= 800 && m[0] <= 2560 && (m[0] & 7) == 0
                            && (m[1] == h || m[1] == 600 || m[1] == 720 || m[1] == 768 || m[1] == 900
                            || m[1] == 1024 || m[1] == 1050 || m[1] == 1080 || m[1] == 1200
                            || m[1] == 1440 || m[1] == 1600)
                            && m[2] >= 100 && m[2] <= 200
                            && (m[0] == w && m[1] == h || m[0] * m[1] <= MapMode.MAX_PIXELS);
                    if (!ok) {
                        bad++;
                        if (bad < 6) System.out.println("  bad classic " + w + "x" + h + " level " + level + " -> " + show(m));
                    }
                }
            }
        }
        check(bad == 0, "all " + n + " enlarged modes are valid engine modes: " + bad + " bad");

        System.out.println(failures == 0 ? "ALL PASS" : (failures + " FAILED"));
        System.exit(failures == 0 ? 0 : 1);
    }
}
