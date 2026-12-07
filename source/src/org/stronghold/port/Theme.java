package org.stronghold.port;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Compile-time stub. The real class ships in the APK and is NOT replaced by this build. */
final class Theme {
    static final int ACCENT = 0xFFE7B45C;
    static final int BACKGROUND = 0xFF0F151C;
    static final int SURFACE = 0xFF1A232D;
    static final int SURFACE_HIGH = 0xFF26313D;
    static final int TEXT = 0xFFEEF2F6;
    static final int MUTED = 0xFFA7B3C0;
    static final int GOOD = 0xFF9FD59A;
    static final int BAD = 0xFFFFA08C;
    static final int ON_ACCENT = 0xFF21180A;
    static final int OUTLINE = 0x2EFFFFFF;

    private Theme() {}

    static Drawable backdrop() { return null; }
    static Button button(Context c, String label, boolean primary) { return null; }
    static LinearLayout card(Context c) { return null; }
    static int dp(Context c, float value) { return 0; }
    static void edgeToEdge(Activity a) {}
    static void enable(View v, boolean enabled) {}
    static EditText field(Context c, String text, String hint) { return null; }
    static WindowInsets padInsets(View v, WindowInsets insets, int l, int t, int r, int b) { return insets; }
    static GradientDrawable rounded(Context c, int color, float radius) { return null; }
    static LinearLayout row(Context c) { return null; }
    static TextView text(Context c, String value, float size, int color, boolean medium) { return null; }
    static void transparentBars(Activity a) {}
    static LinearLayout.LayoutParams weight(Context c, float w, int marginStartDp) { return null; }
}
