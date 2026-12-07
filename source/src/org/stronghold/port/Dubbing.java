package org.stronghold.port;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Installs the full Persian dubbing pack (err0r.ir "fx" folder) into every installed
 * Stronghold game folder. Works with plain files and with Storage-Access-Framework trees.
 */
public final class Dubbing {

    public static final String PREFS = "stronghold_fa_extras";
    public static final String KEY_VOICE_MODE = "voice_mode";
    public static final String VOICE_DARINOOS = "darinoos_fa";
    private static final String KEY_BACKUP_DIRS = "dub_backup_dirs";
    private static final String KEY_INSTALLED = "dub_installed";

    public interface Progress {
        void onProgress(String message);
    }

    /** A speech folder picked through the system folder picker. */
    public static final class DocSrc {
        public final Uri tree;
        public final String id;

        DocSrc(Uri tree, String id) {
            this.tree = tree;
            this.id = id;
        }
    }

    private static final class Doc {
        String id;
        String name;
        boolean dir;
    }

    private static final Set<String> SKIP = new HashSet<String>(Arrays.asList(
            "android", "miui", ".miui", "dcim", "pictures", "movies", "music", "whatsapp", "telegram",
            "instagram", "facebook", "gallery", "magisk", "lost.dir", "backups", "recordings", "ringtones",
            "alarms", "notifications", "fonts", "themes", "coloros", "heytap", "huawei", "samsung",
            "xiaomi", "tencent", "tencentfiles", "bilibili", "snapseed", "podcasts", "thumbnails",
            ".thumbnails", "cache", ".cache", "logs", "mtz", "videos", "video", "screenshots"));

    private Dubbing() {
    }

    // ------------------------------------------------------------------ helpers

    public static boolean isWav(String name) {
        return name != null && name.toLowerCase(Locale.US).endsWith(".wav");
    }

    public static boolean isAuthenticName(String lower) {
        return lower.startsWith("general_") || lower.startsWith("arch_")
                || lower.startsWith("abow_") || lower.startsWith("peasant");
    }

    public static int countWavs(File dir) {
        if (dir == null) return 0;
        File[] kids = kids(dir);
        if (kids == null) return 0;
        int n = 0;
        for (File f : kids) {
            if (f.isFile() && isWav(f.getName())) n++;
        }
        return n;
    }

    /** listFiles() that never throws (storage can deny access on some devices). */
    private static File[] kids(File dir) {
        try {
            return dir.listFiles();
        } catch (Throwable t) {
            return null;
        }
    }

    public static File findChildCI(File dir, String name) {
        if (dir == null || !dir.isDirectory()) return null;
        File direct = new File(dir, name);
        if (direct.exists()) return direct;
        File[] kids = kids(dir);
        if (kids == null) return null;
        for (File f : kids) {
            if (f.getName().equalsIgnoreCase(name)) return f;
        }
        return null;
    }

    /** Existing speech folder of a game folder (fx/speech or speech), or null. */
    public static File findSpeechDir(File gameDir) {
        File fx = findChildCI(gameDir, "fx");
        if (fx != null) {
            File sp = findChildCI(fx, "speech");
            if (sp != null && sp.isDirectory()) return sp;
        }
        File sp = findChildCI(gameDir, "speech");
        if (sp != null && sp.isDirectory()) return sp;
        return null;
    }

    private static File resolveSpeechDir(File gameDir, boolean create) {
        File sp = findSpeechDir(gameDir);
        if (sp != null) return sp;
        if (!create) return null;
        File fx = findChildCI(gameDir, "fx");
        if (fx == null) fx = new File(gameDir, "fx");
        return new File(fx, "speech");
    }

    /**
     * How much a folder looks like a real Stronghold game folder. A folder that only holds an
     * "fx/speech" tree (for example the extracted dubbing pack itself) scores too low.
     */
    public static int gameScore(File d) {
        if (d == null || !d.isDirectory()) return 0;
        File[] kids = kids(d);
        if (kids == null) return 0;
        boolean tex = false, gfx = false, maps = false, gm = false, aiv = false;
        boolean fx = false, speech = false, bin = false;
        for (File f : kids) {
            String n = f.getName().toLowerCase(Locale.US);
            if (f.isDirectory()) {
                if ("gfx".equals(n)) gfx = true;
                else if ("maps".equals(n) || "mapsextreme".equals(n)) maps = true;
                else if ("gm".equals(n)) gm = true;
                else if ("aiv".equals(n)) aiv = true;
                else if ("fx".equals(n)) fx = true;
                else if ("speech".equals(n)) speech = true;
            } else {
                if ("cr.tex".equals(n) || "sh.tex".equals(n)) tex = true;
                else if (n.endsWith(".exe") || n.endsWith(".dll")) bin = true;
            }
        }
        if (fx && !speech) {
            File sp = findChildCI(new File(d, "fx"), "speech");
            speech = sp != null && sp.isDirectory();
        }
        int s = 0;
        if (tex) s += 3;
        if (gfx) s += 2;
        if (maps) s += 2;
        if (gm) s += 1;
        if (aiv) s += 1;
        if (speech) s += 1;
        if (bin) s += 2;
        return s;
    }

    public static boolean isGameDir(File d) {
        return gameScore(d) >= 3;
    }

    private static void copyFile(File src, File dst) throws IOException {
        InputStream in = new FileInputStream(src);
        try {
            writeStream(in, dst);
        } finally {
            closeQuietly(in);
        }
    }

    private static void writeStream(InputStream in, File dst) throws IOException {
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            out.flush();
        } finally {
            closeQuietly(out);
        }
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Throwable ignored) {
        }
    }

    private static void addSecondaryVolumes(List<File> roots) {
        try {
            File[] kids = kids(new File("/storage"));
            if (kids == null) return;
            for (File k : kids) {
                String n = k.getName();
                if ("emulated".equals(n) || "self".equals(n)) continue;
                if (k.isDirectory()) roots.add(k);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ source discovery (plain files)

    private static String canonical(File f) {
        try {
            return f.getCanonicalPath();
        } catch (IOException e) {
            return f.getAbsolutePath();
        }
    }

    /** Finds the extracted err0r.ir speech folder with the most original game .wav files. */
    public static File findSourceSpeech() {
        return findSourceSpeech(null);
    }

    /**
     * Same as {@link #findSourceSpeech()} but never returns a speech folder that already
     * belongs to an installed game (those hold the English voices).
     */
    public static File findSourceSpeech(List<File> gameDirs) {
        Set<String> exclude = new HashSet<String>();
        if (gameDirs != null) {
            for (File g : gameDirs) {
                File sp = findSpeechDir(g);
                if (sp != null) exclude.add(canonical(sp));
                exclude.add(canonical(new File(new File(g, "fx"), "speech_en_bak")));
            }
        }
        List<File> roots = new ArrayList<File>();
        File ext = Environment.getExternalStorageDirectory();
        if (ext != null) {
            roots.add(new File(ext, "Download"));
            roots.add(new File(ext, "Downloads"));
            roots.add(new File(ext, "Documents"));
            roots.add(ext);
        }
        addSecondaryVolumes(roots);
        File best = null;
        int bestCount = 0;
        for (File root : roots) {
            if (root == null || !root.isDirectory()) continue;
            int depth = (ext != null && root.equals(ext)) ? 3 : 6;
            File cand = scanForSpeech(root, depth, 6000, exclude);
            if (cand != null) {
                int c = countWavs(cand);
                if (c > bestCount) {
                    best = cand;
                    bestCount = c;
                }
            }
        }
        return best;
    }

    private static File scanForSpeech(File root, int maxDepth, int budget, Set<String> exclude) {
        ArrayDeque<File> q = new ArrayDeque<File>();
        ArrayDeque<Integer> depths = new ArrayDeque<Integer>();
        q.add(root);
        depths.add(0);
        int visited = 0;
        File best = null;
        int bestCount = 19;
        while (!q.isEmpty() && visited < budget) {
            File dir = q.poll();
            Integer depthObj = depths.poll();
            if (dir == null || depthObj == null) continue;
            int depth = depthObj;
            visited++;
            if (exclude.contains(canonical(dir))) continue;
            File[] kids = kids(dir);
            if (kids == null) continue;
            int wavs = 0;
            boolean auth = false;
            for (File f : kids) {
                if (!f.isFile()) continue;
                String n = f.getName().toLowerCase(Locale.US);
                if (n.endsWith(".wav")) {
                    wavs++;
                    if (isAuthenticName(n)) auth = true;
                }
            }
            if (wavs > bestCount && auth) {
                best = dir;
                bestCount = wavs;
            }
            if (depth < maxDepth) {
                for (File f : kids) {
                    if (!f.isDirectory()) continue;
                    String n = f.getName().toLowerCase(Locale.US);
                    if (n.startsWith(".") || SKIP.contains(n) || "speech_en_bak".equals(n)) continue;
                    q.add(f);
                    depths.add(depth + 1);
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ game folders

    private static void addPrefs(Context ctx, String name, Set<String> out) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE);
            for (Object v : sp.getAll().values()) {
                if (!(v instanceof String)) continue;
                String s = ((String) v).trim();
                if (s.startsWith("file://")) s = s.substring(7);
                if (s.length() > 1 && s.length() < 500 && s.startsWith("/")) out.add(s);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void addUnique(List<File> out, Set<String> seen, File f) {
        String key;
        try {
            key = f.getCanonicalPath();
        } catch (IOException e) {
            key = f.getAbsolutePath();
        }
        if (seen.add(key)) out.add(f);
    }

    /** Every Stronghold game folder we can find on this device. */
    public static List<File> findGameDirs(Context ctx) {
        LinkedHashSet<String> paths = new LinkedHashSet<String>();
        addPrefs(ctx, "LauncherActivity", paths);
        addPrefs(ctx, "stronghold_fa_extras", paths);
        try {
            String[] ls = GameFiles.lastSuccess(ctx.getFilesDir());
            if (ls != null && ls.length >= 2 && ls[1] != null) paths.add(ls[1]);
        } catch (Throwable ignored) {
        }
        try {
            paths.add(GameFiles.defaultPath("extreme"));
            paths.add(GameFiles.defaultPath("stronghold"));
        } catch (Throwable ignored) {
        }
        File ext = Environment.getExternalStorageDirectory();
        if (ext != null) {
            String[] guesses = {
                    "Stronghold Extreme HD", "Stronghold Crusader HD",
                    "Stronghold/Stronghold Extreme HD", "Stronghold/Stronghold Crusader HD",
                    "Download/Stronghold Extreme HD", "Download/Stronghold Crusader HD",
                    "Stronghold/game", "Stronghold/stronghold-hd"
            };
            for (String g : guesses) paths.add(new File(ext, g).getAbsolutePath());
        }

        List<File> out = new ArrayList<File>();
        Set<String> seen = new HashSet<String>();
        for (String p : paths) {
            if (p == null || p.isEmpty()) continue;
            File f = new File(p);
            if (gameScore(f) >= 3) addUnique(out, seen, f);
        }

        // Quick look in the usual places, so a game folder saved under another name is found too.
        if (ext != null) {
            scanForGames(new File(ext, "Stronghold"), 4, 2000, out, seen);
            scanForGames(ext, 3, 3000, out, seen);
        }
        if (!out.isEmpty()) return out;

        // Nothing known: scan the storage for a real game folder.
        List<File> roots = new ArrayList<File>();
        if (ext != null) {
            roots.add(ext);
            roots.add(new File(ext, "Download"));
        }
        try {
            File ef = ctx.getExternalFilesDir(null);
            if (ef != null) roots.add(ef);
        } catch (Throwable ignored) {
        }
        try {
            roots.add(ctx.getFilesDir());
        } catch (Throwable ignored) {
        }
        addSecondaryVolumes(roots);
        for (File root : roots) {
            if (root == null || !root.isDirectory()) continue;
            int depth = (ext != null && root.equals(ext)) ? 4 : 6;
            scanForGames(root, depth, 9000, out, seen);
        }
        return out;
    }

    private static void scanForGames(File root, int maxDepth, int budget, List<File> out, Set<String> seen) {
        ArrayDeque<File> q = new ArrayDeque<File>();
        ArrayDeque<Integer> depths = new ArrayDeque<Integer>();
        q.add(root);
        depths.add(0);
        int visited = 0;
        while (!q.isEmpty() && visited < budget) {
            File dir = q.poll();
            Integer depthObj = depths.poll();
            if (dir == null || depthObj == null) continue;
            int depth = depthObj;
            visited++;
            if (gameScore(dir) >= 3) {
                addUnique(out, seen, dir);
                continue;
            }
            if (depth >= maxDepth) continue;
            File[] kids = kids(dir);
            if (kids == null) continue;
            for (File f : kids) {
                if (!f.isDirectory()) continue;
                String n = f.getName().toLowerCase(Locale.US);
                if (n.startsWith(".") || SKIP.contains(n)) continue;
                q.add(f);
                depths.add(depth + 1);
            }
        }
    }

    // ------------------------------------------------------------------ install

    private static void ensureBackup(Context ctx, File speech) {
        String key = speech.getAbsolutePath();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> done;
        try {
            done = sp.getStringSet(KEY_BACKUP_DIRS, Collections.<String>emptySet());
        } catch (Throwable t) {
            done = Collections.emptySet();
        }
        if (done.contains(key)) return;
        File bak = new File(speech.getParentFile(), "speech_en_bak");
        if (!bak.isDirectory()) bak.mkdirs();
        File[] cur = kids(speech);
        if (cur != null) {
            for (File f : cur) {
                if (!f.isFile() || !isWav(f.getName())) continue;
                File b = new File(bak, f.getName());
                if (b.exists()) continue;
                try {
                    copyFile(f, b);
                } catch (IOException ignored) {
                }
            }
        }
        Set<String> next = new HashSet<String>(done);
        next.add(key);
        sp.edit().putStringSet(KEY_BACKUP_DIRS, next).apply();
    }

    private static void markInstalled(Context ctx) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_VOICE_MODE, VOICE_DARINOOS)
                    .putBoolean(KEY_INSTALLED, true)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ speech guard

    private static final StringBuilder SUMMARY = new StringBuilder();

    private static void note(String s) {
        if (s == null || s.isEmpty()) return;
        if (SUMMARY.length() > 0) SUMMARY.append("، ");
        SUMMARY.append(s);
    }

    /**
     * Makes every freshly copied clip match the game's original file, so the engine's mixer
     * never sees a format it does not expect. Runs on the installer's worker thread.
     */
    private static void guard(Context ctx, File gameDir, final Progress cb) {
        try {
            note(SpeechGuard.afterInstall(ctx, gameDir, cb == null ? null : new SpeechGuard.Progress() {
                public void onProgress(String message) {
                    cb.onProgress(message);
                }
            }));
        } catch (Throwable ignored) {
        }
    }

    /** What the speech guard did during the last install; reading it clears it. */
    public static String lastSummary() {
        String s = SUMMARY.toString();
        SUMMARY.setLength(0);
        return s;
    }

    /** True once the full dubbing pack has been installed by this app. */
    public static boolean isInstalled(SharedPreferences sp) {
        try {
            return sp != null && sp.getBoolean(KEY_INSTALLED, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Copies every .wav of {@code srcSpeech} into the speech folder of each game. */
    public static int install(Context ctx, File srcSpeech, List<File> gameDirs, Progress cb) {
        if (srcSpeech == null || gameDirs == null || gameDirs.isEmpty()) return 0;
        File[] wavs = kids(srcSpeech);
        if (wavs == null) return 0;
        SUMMARY.setLength(0);
        int total = 0;
        for (File g : gameDirs) {
            File speech = resolveSpeechDir(g, true);
            if (speech == null) continue;
            if (!speech.isDirectory() && !speech.mkdirs()) continue;
            ensureBackup(ctx, speech);
            int n = 0;
            for (File f : wavs) {
                if (!f.isFile() || !isWav(f.getName())) continue;
                File dst = new File(speech, f.getName());
                try {
                    if (canonical(f).equals(canonical(dst))) continue;
                    copyFile(f, dst);
                    n++;
                } catch (IOException ignored) {
                }
            }
            total += n;
            if (cb != null) cb.onProgress("نصب در «" + g.getName() + "»: " + n + " فایل");
            guard(ctx, g, cb);
        }
        if (total > 0) markInstalled(ctx);
        return total;
    }

    // ------------------------------------------------------------------ Storage Access Framework

    private static List<Doc> listChildren(Context ctx, Uri treeUri, String docId) {
        List<Doc> out = new ArrayList<Doc>();
        Uri uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
            if (c != null) {
                while (c.moveToNext()) {
                    Doc d = new Doc();
                    d.id = c.getString(0);
                    String name = c.getString(1);
                    d.name = name == null ? "" : name;
                    d.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2));
                    out.add(d);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return out;
    }

    /** Looks inside a picked folder tree for the speech folder holding the real game voices. */
    public static DocSrc findSpeechDoc(Context ctx, Uri treeUri) {
        try {
            String rootId = DocumentsContract.getTreeDocumentId(treeUri);
            if (rootId == null) return null;
            ArrayDeque<String> q = new ArrayDeque<String>();
            ArrayDeque<Integer> depths = new ArrayDeque<Integer>();
            q.add(rootId);
            depths.add(0);
            int visited = 0;
            DocSrc best = null;
            int bestCount = 19;
            while (!q.isEmpty() && visited < 3000) {
                String id = q.poll();
                Integer depthObj = depths.poll();
                if (id == null || depthObj == null) continue;
                int depth = depthObj;
                visited++;
                List<Doc> kids = listChildren(ctx, treeUri, id);
                int wavs = 0;
                boolean auth = false;
                for (Doc k : kids) {
                    if (k.dir) continue;
                    String n = k.name.toLowerCase(Locale.US);
                    if (n.endsWith(".wav")) {
                        wavs++;
                        if (isAuthenticName(n)) auth = true;
                    }
                }
                if (wavs > bestCount && auth) {
                    best = new DocSrc(treeUri, id);
                    bestCount = wavs;
                }
                if (depth < 6) {
                    for (Doc k : kids) {
                        if (!k.dir) continue;
                        String n = k.name.toLowerCase(Locale.US);
                        if (n.startsWith(".") || "speech_en_bak".equals(n)) continue;
                        q.add(k.id);
                        depths.add(depth + 1);
                    }
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    public static int installFromDoc(Context ctx, DocSrc src, List<File> gameDirs, Progress cb) {
        if (src == null || gameDirs == null || gameDirs.isEmpty()) return 0;
        List<Doc> files = listChildren(ctx, src.tree, src.id);
        SUMMARY.setLength(0);
        int total = 0;
        for (File g : gameDirs) {
            File speech = resolveSpeechDir(g, true);
            if (speech == null) continue;
            if (!speech.isDirectory() && !speech.mkdirs()) continue;
            ensureBackup(ctx, speech);
            int n = 0;
            for (Doc d : files) {
                if (d.dir || !isWav(d.name)) continue;
                InputStream in = null;
                try {
                    Uri u = DocumentsContract.buildDocumentUriUsingTree(src.tree, d.id);
                    in = ctx.getContentResolver().openInputStream(u);
                    if (in == null) continue;
                    writeStream(in, new File(speech, d.name));
                    n++;
                } catch (Throwable ignored) {
                } finally {
                    closeQuietly(in);
                }
            }
            total += n;
            if (cb != null) cb.onProgress("نصب در «" + g.getName() + "»: " + n + " فایل");
            guard(ctx, g, cb);
        }
        if (total > 0) markInstalled(ctx);
        return total;
    }

    /** Converts a picked folder into a real path when the volume is reachable by plain files. */
    public static File treeToFile(Uri treeUri) {
        try {
            String id = DocumentsContract.getTreeDocumentId(treeUri);
            if (id == null) return null;
            int i = id.indexOf(':');
            String vol = i >= 0 ? id.substring(0, i) : "";
            String rest = i >= 0 ? id.substring(i + 1) : id;
            if ("primary".equalsIgnoreCase(vol)) return new File("/sdcard/" + rest);
            if (vol.isEmpty()) return new File("/" + rest);
            File v = new File("/storage/" + vol);
            if (v.isDirectory()) return new File(v, rest);
            return null;
        } catch (Throwable t) {
            return null;
        }
    }
}
