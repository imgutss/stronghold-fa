package org.stronghold.port;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.lang.reflect.Method;

/**
 * "Full map" view.
 *
 * <p>The engine draws as much of the map as its internal resolution allows, so the game is
 * started at a larger internal resolution (up to twice the usual one) and the interface is
 * scaled by the same factor. The picture on the phone stays the same size; the map behind it
 * shows about four times the area, without turning the view.</p>
 *
 * <p>Only modes the engine already supports are used (the same code path as its own high
 * resolution setting), nothing in the native libraries is modified, and a session that turns
 * out too slow is lowered for the next start.</p>
 */
public final class FullMap {

    static final String PREFS = "stronghold_fa_extras";
    /** 0 = normal, 1 = 1.5x, 2 = 2x. */
    static final String KEY_LEVEL = SpeechGuard.K_MAP_VIEW;
    /** The level the player picked last; the effective level may be lower. */
    static final String KEY_USER = "map_view_user";

    /**
     * Whether this build hooks the enlarged view into the game. v6 does not: the game's own
     * code is left untouched so that it starts exactly the way it did in the build that ran,
     * and the map card is hidden instead of switching something that does nothing.
     */
    static final boolean HOOKED = false;

    static final int LEVELS = 3;
    /**
     * The level a fresh install starts with. The enlarged view is opt-in: a game that does
     * not start is far worse than a smaller map, and the guard can only undo it afterwards.
     */
    static final int DEFAULT_LEVEL = 0;
    private static final long SAMPLE_MS = 5000L, WARMUP_MS = 20000L;
    private static final float SLOW_FPS = 20f;

    private FullMap() {
    }

    @SuppressWarnings("deprecation")
    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_MULTI_PROCESS);
    }

    private static int clamp(int level) {
        return level < 0 ? 0 : level > LEVELS - 1 ? LEVELS - 1 : level;
    }

    /** The level in effect for the next game start. */
    public static int level(Context ctx) {
        try {
            return clamp(prefs(ctx).getInt(KEY_LEVEL, DEFAULT_LEVEL));
        } catch (Throwable t) {
            return 0;
        }
    }

    /** The level the player chose (may be higher than {@link #level}). */
    public static int userLevel(Context ctx) {
        try {
            return clamp(prefs(ctx).getInt(KEY_USER, DEFAULT_LEVEL));
        } catch (Throwable t) {
            return 0;
        }
    }

    /** The player's choice; it becomes the level in effect. */
    public static void choose(Context ctx, int level) {
        try {
            int lv = clamp(level);
            prefs(ctx).edit().putInt(KEY_LEVEL, lv).putInt(KEY_USER, lv).commit();
        } catch (Throwable ignored) {
        }
    }

    /** The device's memory in whole gigabytes, or 0 when the system does not say. */
    public static int memoryGb(Context ctx) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            return (int) (info.totalMem / (1024L * 1024 * 1024));
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Called from GameActivity once the usual mode was chosen. Returns the mode to start the
     * engine with: {width, height, interface scale in percent}.
     */
    public static int[] apply(Context ctx, String edition, int w, int h, int ui) {
        try {
            return MapMode.mode(ctx == null ? 0 : level(ctx), GameFiles.original(edition), w, h, ui);
        } catch (Throwable t) {
            return new int[]{w, h, ui};
        }
    }

    private static float[] stats() {
        try {
            Class<?> c = Class.forName("org.stronghold.port.GameActivity");
            Method m = c.getDeclaredMethod("nativePerfStats", boolean.class);
            m.setAccessible(true);
            Object r = m.invoke(null, Boolean.TRUE);
            return r instanceof float[] ? (float[]) r : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Called from GameActivity once the engine runs. When the enlarged view turns out too
     * slow for this device, the level is lowered for the next start and the player is told.
     */
    public static void watch(final Activity act) {
        try {
            if (act == null) return;
            final Context ctx = act.getApplicationContext();
            if (level(ctx) <= 0) return;
            final Handler handler = new Handler(Looper.getMainLooper());
            final long began = SystemClock.uptimeMillis();
            final int[] slow = new int[1];
            handler.postDelayed(new Runnable() {
                public void run() {
                    try {
                        if (act.isFinishing() || act.isDestroyed()) return;
                        if (SystemClock.uptimeMillis() - began < WARMUP_MS) {
                            handler.postDelayed(this, SAMPLE_MS);
                            return;
                        }
                        float[] st = stats();
                        if (st != null && st.length >= 4) {
                            float fps = st[3];
                            if (fps > 0.5f && fps < SLOW_FPS) slow[0]++;
                            else slow[0] = 0;
                            int lv = level(ctx);
                            if (slow[0] >= 2 && lv > 0) {
                                prefs(ctx).edit().putInt(KEY_LEVEL, lv - 1).commit();
                                Toast.makeText(act, "کارایی پایین تشخیص داده شد؛ «دید نقشه» برای اجرای بعدی کاهش یافت",
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                        }
                        handler.postDelayed(this, SAMPLE_MS);
                    } catch (Throwable ignored) {
                    }
                }
            }, SAMPLE_MS);
        } catch (Throwable ignored) {
        }
    }
}
