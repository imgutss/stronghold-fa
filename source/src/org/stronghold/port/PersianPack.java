package org.stronghold.port;

import android.content.Context;

import java.io.File;
import java.util.List;

/** Compile-time stub. The real class ships in the APK and is NOT replaced by this build. */
public final class PersianPack {
    public static final String PREFS = "stronghold_fa_extras";
    public static final String KEY_TEXT_MODE = "text_mode";
    public static final String KEY_VOICE_MODE = "voice_mode";
    public static final String KEY_MAPS_FA = "maps_fa";
    public static final String KEY_LAST_PATH = "last_game_path";
    public static final String MODE_FUN = "fun";
    public static final String MODE_FORMAL = "formal";
    public static final String MODE_ENGLISH = "english";
    public static final String VOICE_SCRIBE = "scribe_fa";
    public static final String VOICE_DARINOOS = "darinoos_fa";
    public static final String VOICE_ENGLISH = "english";

    private PersianPack() {}

    public static void apply(Context ctx, String gameDir) {}
    public static void applyTextMode(Context ctx, File dir, String mode) {}
    public static void applyScribeVoice(Context ctx, File dir) {}
    public static int restoreEnglishVoice(File dir) { return 0; }
    public static void installMaps(Context ctx, File dir) {}
    public static List<File> findInstalledGameDirs(Context ctx) { return null; }
}
