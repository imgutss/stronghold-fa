package org.stronghold.port;

/**
 * The mode the engine is started with for each "full map" level. Pure arithmetic, no Android:
 * every result stays inside what the engine itself offers as a resolution.
 */
final class MapMode {

    /** Upper bound of the enlarged mode: 2560x1200 pixels. */
    static final int MAX_PIXELS = 2560 * 1200;
    /** Heights the classic engine has a real mode for (its own table, plus the wide ones). */
    private static final int[] CLASSIC_HEIGHTS = {600, 720, 768, 900, 1024, 1050, 1080, 1200, 1440, 1600};

    private MapMode() {
    }

    /** 0 = as chosen by the game, 1 = 1.5x, 2 = 2x. */
    static double factor(int level) {
        return level >= 2 ? 2.0 : level == 1 ? 1.5 : 1.0;
    }

    /**
     * The engine's own rule for a world mode (TouchControls.worldResolution): the short side
     * is at least 600, the long side at most 4056, the height at most 2076 and the width a
     * multiple of eight. Reimplemented here so this class never shadows the real one.
     */
    static int[] worldResolution(int w, int h) {
        int max = Math.max(w, h), min = Math.max(1, Math.min(w, h));
        double aspect = Math.max(4.0 / 3.0, Math.min(3.0, max / min));
        double d = min;
        int hh = Math.max(600, (int) Math.floor(d * Math.min(1.0,
                Math.min(4056.0 / ((int) Math.round(d * aspect)), 2076.0 / d))));
        int ww = Math.max(800, Math.min(Math.min(4056, hh * 3) & ~7,
                (((int) Math.round(hh * aspect)) + 7) & ~7));
        return new int[]{ww, hh};
    }

    /** The classic engine: a height from its table, a width of at most 2560. */
    static int[] classicResolution(int w, int h, double factor) {
        double aspect = Math.max(4.0 / 3.0, (double) w / h);
        double limit = Math.min(h * factor, Math.min(Math.floor(2560.0 / aspect),
                Math.floor(Math.sqrt(MAX_PIXELS / aspect))));
        int hh = h;
        for (int c : CLASSIC_HEIGHTS) {
            if (c <= limit && c > hh) hh = c;
        }
        int ww = Math.max(800, Math.min(2560, ((int) Math.round(hh * aspect) + 7) & ~7));
        return new int[]{ww, hh};
    }

    /**
     * Returns {width, height, interface scale in percent} for a level. The mode never gets
     * smaller than the one the game chose, and the interface grows with it so that it keeps
     * its size on the phone.
     */
    static int[] mode(int level, boolean classic, int w, int h, int ui) {
        if (level <= 0 || w <= 0 || h <= 0) return new int[]{w, h, ui};
        double factor = factor(level);
        int[] r;
        if (classic) {
            r = classicResolution(w, h, factor);
        } else {
            double tw = w * factor, th = h * factor;
            double pixels = tw * th;
            if (pixels > MAX_PIXELS) {
                double k = Math.sqrt(MAX_PIXELS / pixels);
                tw *= k;
                th *= k;
            }
            r = worldResolution((int) Math.round(tw), (int) Math.round(th));
            // the engine rounds the width up to eight pixels: stay under the cap anyway
            for (int i = 0; i < 16 && (long) r[0] * r[1] > MAX_PIXELS; i++) {
                tw *= 0.99;
                th *= 0.99;
                r = worldResolution((int) Math.round(tw), (int) Math.round(th));
            }
        }
        int nw = Math.max(w, r[0]), nh = Math.max(h, r[1]);
        if (nw == w && nh == h) return new int[]{w, h, ui};
        int nui = ui > 0 ? Math.min(200, (int) Math.round(ui * (double) nh / h)) : ui;
        return new int[]{nw, nh, nui};
    }
}
