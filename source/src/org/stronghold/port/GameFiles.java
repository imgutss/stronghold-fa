package org.stronghold.port;

import java.io.File;

/** Compile-time stub. The real class ships in the APK and is NOT replaced by this build. */
final class GameFiles {
    static final String DEFAULT_GAME = "/sdcard/Stronghold/game";
    static final String DEFAULT_STRONGHOLD = "/sdcard/Stronghold/stronghold-hd";

    private GameFiles() {}

    static String[] lastSuccess(File filesDir) { return null; }
    static String defaultPath(String edition) { return null; }
    static String[] savedPaths(String a, String b, String c) { return null; }
    static boolean original(String edition) { return false; }
}
