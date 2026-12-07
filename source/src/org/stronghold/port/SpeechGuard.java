package org.stronghold.port;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.nio.channels.FileLock;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Keeps the speech folder safe for the engine, and the game startable.
 *
 * <ul>
 * <li>Every dubbing file is rewritten into the exact format and layout of the game's original
 * English file (see {@link Wav}); a file that cannot be converted gets the original back.
 * The game's own mixer then treats a Persian clip exactly like an English one: same codec,
 * same rate, same channel count, same block size.</li>
 * <li>The conversion never runs while the engine plays: the launcher does it in the background,
 * and a game start waits for it (with a progress bar) instead of racing it. Only one process
 * converts at a time, and a file is replaced in one step.</li>
 * <li>Each game session is recorded together with the launch marker and the engine's own
 * journal. When a session ends without the engine ever drawing a frame, the enlarged map view
 * is switched off first, then the Persian voice; when it ends in a crash, the most likely
 * cause is taken out of the equation once. The player is told what happened.</li>
 * </ul>
 *
 * The game, the launcher and the installer run in different processes of the same app, so
 * everything shared between them is a file (never a preference cache).
 *
 * The core is written against small interfaces so it can be exercised without Android.
 */
public final class SpeechGuard {

    static final String PREFS = "stronghold_fa_extras";
    static final String KEY_VOICE_MODE = "voice_mode";
    static final String VOICE_SCRIBE = "scribe_fa";
    static final String VOICE_DARINOOS = "darinoos_fa";
    static final String VOICE_ENGLISH = "english";

    /** Effective map-view level (see FullMap): 0 normal, 1 = 1.5x, 2 = 2x. */
    static final String K_MAP_VIEW = "map_view";
    static final String K_FALLBACKS = "sg_fallbacks";
    static final String K_RESTORED = "sg_restored";
    static final String K_NOTICE = "sg_notice";
    static final String K_STAMP = "sg_stamp_";
    static final String K_DUB_INSTALLED = "dub_installed";
    /** How often a start with the enlarged map view failed to draw a frame. */
    static final String K_MAP_FAILED = "sg_map_failed";
    /** Set when the wait for the speech folder timed out: the next start goes ahead anyway. */
    static final String K_FORCE_START = "sg_force_start";

    static final String[] EDITIONS = {"classic", "extreme", "stronghold"};
    static final String[] SCRIBE = {
            "General_Startgame.wav", "General_Saving.wav", "General_Victory1.wav", "Food_None.wav",
            "Food_Warning1.wav", "Resource_Need1.wav", "Resource_Need2.wav", "Resource_Need3.wav",
            "General_Warning1.wav", "Pop_Falling.wav"};
    private static final Set<String> SCRIBE_SET = new HashSet<String>(Arrays.asList(SCRIBE));

    static final int KEEP = 0, NORMALIZED = 1, RESTORED = 2, DELETED = 3;

    // crash causes
    static final String C_NATIVE = "native-signal", C_JAVA = "java", C_EXIT = "exit", C_ANR = "anr",
            C_LOW_MEMORY = "low-memory", C_SYSTEM = "system-kill", C_USER = "user",
            C_START = "start-failed", C_UNKNOWN = "unknown";

    private static final String NATIVE_JOURNAL = "stronghold-crash.txt";
    private static final String FIRST_FRAME = "stronghold-first-frame";
    private static final String LOG = "sg-log.txt";
    private static final String PROGRESS = "sg-progress";
    private static final String LOCK = "sg-convert.lock";
    private static final long WAIT_LIMIT_MS = 10L * 60 * 1000;
    /** A conversion wait is on screen; further start requests are ignored until it ends. */
    private static volatile boolean waiting;

    /** The few preference operations the core needs. */
    interface Store {
        String get(String key, String def);

        long getLong(String key, long def);

        int getInt(String key, int def);

        void put(String key, String value);

        void put(String key, long value);

        void put(String key, int value);
    }

    /** Process, clock and exit-reason lookups. */
    interface Probe {
        int myPid();

        boolean alive(int pid);

        long now();

        /** Why a process of this app ended, or "" when the system cannot tell. */
        String exitCause(int pid, long since, String edition);

        /** The system's own short description of that ending ("SIGSEGV", "ANR in ..."), or "". */
        String exitDetail(int pid, long since, String edition);
    }

    interface Progress {
        void onProgress(String message);
    }

    /** Counts files while a folder is converted. */
    interface Ticker {
        void onTick(int done, int total);
    }

    static final class Counts {
        int kept, normalized, restored, deleted;
    }

    /** One recorded game session. */
    static final class Session {
        int pid;
        long start;
        String voice = VOICE_ENGLISH;
        int level;
        boolean valid;
    }

    /** What became of a session that is over. */
    static final class Verdict {
        String edition = "", cause = "", detail = "", voice = VOICE_ENGLISH;
        int level;
        long start;
        /** The engine drew at least one frame. */
        boolean presented;
        /** The launch marker is still there: the game did not leave the normal way. */
        boolean pending;
        /** A normal ending; nothing to do. */
        boolean clean;
    }

    private SpeechGuard() {
    }

    // ------------------------------------------------------------------ files

    static File findChild(File dir, String name) {
        if (dir == null || !dir.isDirectory()) return null;
        File direct = new File(dir, name);
        if (direct.exists()) return direct;
        File[] kids = dir.listFiles();
        if (kids == null) return null;
        for (File f : kids) {
            if (f.getName().equalsIgnoreCase(name)) return f;
        }
        return null;
    }

    static File findSpeech(File game) {
        File fx = findChild(game, "fx");
        if (fx != null) {
            File sp = findChild(fx, "speech");
            if (sp != null && sp.isDirectory()) return sp;
        }
        File sp = findChild(game, "speech");
        return sp != null && sp.isDirectory() ? sp : null;
    }

    private static File backupDir(File speech) {
        return new File(speech.getParentFile(), "speech_en_bak");
    }

    private static boolean isWav(File f) {
        return f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".wav");
    }

    private static boolean sameName(Set<String> names, String name) {
        for (String n : names) {
            if (n.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /**
     * Copies a file. Inside the speech folder the copy is made through a temporary file and
     * renamed into place, so the engine never opens a half written voice line.
     */
    static void copyFile(File src, File dst) {
        File dir = dst.getParentFile();
        if (dir != null && "speech".equalsIgnoreCase(dir.getName())) {
            File tmp = new File(dir, dst.getName() + "." + Long.toHexString(System.nanoTime()) + ".sgtmp");
            if (pump(src, tmp) && tmp.renameTo(dst)) return;
            tmp.delete();
        }
        pump(src, dst);                      // last resort: in place
    }

    private static boolean pump(File src, File dst) {
        InputStream in = null;
        OutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            out.flush();
            if (out instanceof FileOutputStream) ((FileOutputStream) out).getFD().sync();
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            close(in);
            close(out);
        }
    }

    private static void close(Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Small text file written through a temporary file, so a reader never sees half of it. */
    static void writeText(File file, String text) {
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(text.getBytes("UTF-8"));
            out.flush();
            try {
                out.getFD().sync();
            } catch (Throwable ignored) {
            }
            out.close();
            out = null;
            if (!tmp.renameTo(file)) {
                FileOutputStream direct = new FileOutputStream(file);
                try {
                    direct.write(text.getBytes("UTF-8"));
                    direct.flush();
                } finally {
                    direct.close();
                }
                tmp.delete();
            }
        } catch (Throwable ignored) {
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Moves a file the engine could choke on out of the speech folder, keeping it for later. */
    private static void setAside(File f) {
        try {
            File bad = new File(f.getParentFile().getParentFile(), "speech_bad");
            if (bad.isDirectory() || bad.mkdirs()) {
                File dst = new File(bad, f.getName());
                if (dst.exists() && !dst.delete()) {
                    f.delete();
                    return;
                }
                if (f.renameTo(dst)) return;
            }
        } catch (Throwable ignored) {
        }
        f.delete();
    }

    /** Makes one file match its original; returns KEEP, NORMALIZED, RESTORED or DELETED. */
    static int normalizeOne(File f, File bakDir) {
        File bak = findChild(bakDir, f.getName());
        Wav.Info tpl = null;
        if (bak != null && bak.isFile() && !bak.getAbsolutePath().equals(f.getAbsolutePath())) {
            tpl = Wav.inspectFile(bak);
            if (!Wav.valid(tpl)) tpl = null;
        }
        byte[] src = Wav.readAll(f);
        if (tpl == null) {
            // Nothing to compare with: keep a readable WAV, set aside anything that is not one.
            Wav.Info own = src == null ? null : Wav.inspect(src, src.length);
            if (own == null || !Wav.valid(own)) {
                setAside(f);
                return DELETED;
            }
            return KEEP;
        }
        if (src == null) {
            copyFile(bak, f);
            return RESTORED;
        }
        if (Wav.canonical(src, src.length, tpl)) return KEEP;
        byte[] out = Wav.normalize(src, tpl);
        if (out != null && Wav.writeAtomic(f, out)) return NORMALIZED;
        copyFile(bak, f);
        return RESTORED;
    }

    static Counts normalizeDir(File speech, Set<String> skip, Progress cb) {
        return convertDir(speech, skip, cb, null);
    }

    /** Every file of the folder is made to match its original. */
    static Counts convertDir(File speech, Set<String> skip, Progress cb, Ticker ticker) {
        Counts c = new Counts();
        if (speech == null || !speech.isDirectory()) return c;
        File bak = backupDir(speech);
        File[] files = speech.listFiles();
        if (files == null) return c;
        Arrays.sort(files, new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareTo(b.getName());
            }
        });
        int n = 0;
        for (File f : files) {
            if (!isWav(f)) continue;
            n++;
            if (skip != null && sameName(skip, f.getName())) continue;
            switch (normalizeOne(f, bak)) {
                case NORMALIZED:
                    c.normalized++;
                    break;
                case RESTORED:
                    c.restored++;
                    break;
                case DELETED:
                    c.deleted++;
                    break;
                default:
                    c.kept++;
                    break;
            }
            if (cb != null && n % 100 == 0) {
                cb.onProgress("هم‌قالب‌سازی فایل‌های صوتی با نسخه اصلی… " + n + " / " + files.length);
            }
            if (ticker != null && n % 20 == 0) ticker.onTick(n, files.length);
        }
        if (ticker != null) ticker.onTick(files.length, files.length);
        return c;
    }

    /** Changes whenever any file but those in {@code skip} is added, removed or rewritten. */
    static long stamp(File speech, Set<String> skip) {
        long h = 1469598103934665603L;
        if (speech == null || !speech.isDirectory()) return h;
        File[] files = speech.listFiles();
        if (files == null) return h;
        Arrays.sort(files, new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareTo(b.getName());
            }
        });
        for (File f : files) {
            if (!isWav(f)) continue;
            if (skip != null && sameName(skip, f.getName())) continue;
            h = (h ^ f.getName().hashCode()) * 1099511628211L;
            h = (h ^ f.length()) * 1099511628211L;
            h = (h ^ (f.lastModified() / 1000L)) * 1099511628211L;
        }
        return h;
    }

    /**
     * The stamp key. Two are kept: one over the whole folder (a dubbing pack owns the Scribe
     * clips too) and one without the ten Scribe clips (the built-in Persian voice copies
     * them over the originals at every start).
     */
    private static String stampKey(File speech, boolean all) {
        return K_STAMP + Integer.toHexString(speech.getAbsolutePath().hashCode()) + (all ? ":all" : ":scribe");
    }

    /** True when the folder needs no conversion (or there is none). */
    static boolean ready(Store st, File speech, Set<String> skip) {
        if (speech == null || !speech.isDirectory()) return true;
        return stamp(speech, skip) == st.getLong(stampKey(speech, skip == null), 0L);
    }

    static void storeStamp(Store st, File speech) {
        if (st == null || speech == null || !speech.isDirectory()) return;
        st.put(stampKey(speech, true), stamp(speech, null));
        st.put(stampKey(speech, false), stamp(speech, SCRIBE_SET));
    }

    // ------------------------------------------------------------------ session files

    static File sessionFile(File filesDir, String edition) {
        return new File(filesDir, "sg-session-" + edition);
    }

    static File javaFile(File filesDir, String edition) {
        return new File(filesDir, "sg-java-" + edition);
    }

    /** The launcher's own marker: removed when the game leaves the normal way. */
    static File pendingFile(File filesDir, String edition) {
        return new File(filesDir, "launch-" + edition + ".pending");
    }

    static void writeSession(File filesDir, String edition, int pid, long start, String voice, int level) {
        writeText(sessionFile(filesDir, edition),
                pid + " " + start + " " + (voice == null ? VOICE_ENGLISH : voice) + " " + level + "\n");
    }

    static Session readSession(File filesDir, String edition) {
        Session s = new Session();
        String text = readText(sessionFile(filesDir, edition), 512).trim();
        if (text.isEmpty()) return s;
        String[] parts = text.split("\\s+");
        if (parts.length < 3) return s;
        try {
            s.pid = Integer.parseInt(parts[0]);
            s.start = Long.parseLong(parts[1]);
            if (parts.length >= 4) s.level = Integer.parseInt(parts[3]);
        } catch (NumberFormatException e) {
            return s;
        }
        if (s.pid <= 0 || s.start <= 0) return s;
        s.voice = parts[2];
        s.valid = true;
        return s;
    }

    static String readText(File file, int limit) {
        if (file == null || !file.isFile()) return "";
        InputStream in = null;
        try {
            in = new FileInputStream(file);
            byte[] buf = new byte[limit];
            int n = 0, r;
            while (n < limit && (r = in.read(buf, n, limit - n)) > 0) n += r;
            return new String(buf, 0, n, "UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            close(in);
        }
    }

    // ------------------------------------------------------------------ crash recovery

    static String userdata(String edition) {
        return "classic".equals(edition) ? "userdata-classic"
                : "stronghold".equals(edition) ? "userdata-stronghold" : "userdata";
    }

    static String causeFa(String cause) {
        if (C_NATIVE.equals(cause)) return "خطای موتور بازی";
        if (C_JAVA.equals(cause)) return "خطای برنامه";
        if (C_EXIT.equals(cause)) return "خروج غیرعادی";
        if (C_ANR.equals(cause)) return "عدم پاسخ‌گویی بازی";
        if (C_LOW_MEMORY.equals(cause)) return "کمبود حافظه";
        if (C_SYSTEM.equals(cause)) return "بسته شدن توسط سیستم";
        if (C_START.equals(cause)) return "بازی اجرا نشد";
        return "نامشخص";
    }

    private static String signalNumber(String journal) {
        int i = journal.indexOf("Native signal: 0x");
        if (i < 0) return "";
        int start = i + "Native signal: 0x".length();
        int end = start;
        while (end < journal.length() && "0123456789abcdefABCDEF".indexOf(journal.charAt(end)) >= 0) end++;
        try {
            return String.valueOf(Long.parseLong(journal.substring(start, end), 16));
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String javaDetail(String record) {
        // first line after the timestamp: "java.lang.RuntimeException: ..."
        String[] lines = record.split("\n", 3);
        if (lines.length < 2) return "";
        String line = lines[1].trim();
        int colon = line.indexOf(':');
        if (colon > 0) line = line.substring(0, colon);
        return line.length() > 40 ? line.substring(0, 40) : line;
    }

    /**
     * What became of the recorded session of one edition, or null while it runs (or when none
     * was recorded). A session is over when its process is gone; it ended badly when the
     * launch marker is still there, and it never started when the engine drew no frame.
     */
    static Verdict inspect(Store st, File filesDir, File stronghold, Probe probe, String edition) {
        Session s = readSession(filesDir, edition);
        if (!s.valid) return null;
        if (s.pid == probe.myPid() || probe.alive(s.pid)) return null;
        Verdict v = new Verdict();
        v.edition = edition;
        v.voice = s.voice;
        v.level = s.level;
        v.start = s.start;
        File data = new File(stronghold, userdata(edition));
        v.pending = pendingFile(filesDir, edition).exists();
        File marker = new File(data, FIRST_FRAME);
        v.presented = marker.isFile() && marker.lastModified() + 2000L >= s.start;
        String journal = "";
        File jf = new File(data, NATIVE_JOURNAL);
        if (jf.isFile() && jf.lastModified() + 2000L >= s.start) journal = readText(jf, 8192).trim();
        File java = javaFile(filesDir, edition);
        String javaText = java.isFile() ? readText(java, 16384) : "";
        if (!javaText.isEmpty()) {
            v.cause = C_JAVA;
            v.detail = javaDetail(javaText);
        } else if (journal.startsWith("Native signal:")) {
            v.cause = C_NATIVE;
            v.detail = signalNumber(journal);
        } else if (journal.startsWith("Game exit:")) {
            int code = -1;
            try {
                code = Integer.parseInt(journal.substring("Game exit:".length()).trim());
            } catch (RuntimeException ignored) {
            }
            if (code == 0) {
                v.clean = true;       // the engine shut down on its own
                return v;
            }
            v.cause = C_EXIT;
            v.detail = code < 0 ? "" : String.valueOf(code);
        } else {
            String why = probe.exitCause(s.pid, s.start, edition);
            if (C_USER.equals(why)) {
                v.clean = true;
                return v;
            }
            v.cause = why == null ? "" : why;
        }
        if (!v.pending) {
            v.clean = true;           // the game was left the normal way
            return v;
        }
        if (v.cause.isEmpty()) v.cause = C_UNKNOWN;
        return v;
    }

    /**
     * Looks for a game session that ended abnormally, takes the most likely cause out of the
     * equation once and returns the notice to show (also stored under {@link #K_NOTICE}).
     *
     * <ul>
     * <li>No frame was ever drawn: the enlarged map view goes first, the Persian voice next.</li>
     * <li>A crash after the first frame: a Persian voice goes back to English, otherwise the
     * map view is lowered. Low memory and hangs only lower the map view.</li>
     * </ul>
     */
    static String crashCore(Store st, File filesDir, File stronghold, Probe probe) {
        for (String edition : EDITIONS) {
            Verdict v = inspect(st, filesDir, stronghold, probe, edition);
            if (v == null) continue;
            sessionFile(filesDir, edition).delete();
            javaFile(filesDir, edition).delete();
            if (v.clean) continue;
            boolean persian = VOICE_DARINOOS.equals(v.voice) || VOICE_SCRIBE.equals(v.voice);
            int level = v.level;
            StringBuilder msg = new StringBuilder();
            msg.append("بازی در اجرای قبلی بسته شد");
            if (!v.presented) msg.append("، پیش از آنکه تصویری نشان دهد");
            msg.append(" (علت: ").append(causeFa(v.cause));
            if (!v.detail.isEmpty() && v.detail.length() < 40) msg.append("، ").append(v.detail);
            msg.append(").");
            boolean changed = false;
            if (!v.presented) {
                if (level > 0) {
                    st.put(K_MAP_VIEW, 0);
                    st.put(K_MAP_FAILED, st.getInt(K_MAP_FAILED, 0) + 1);
                    changed = true;
                    msg.append("\n\n«دید نقشه» به حالت معمولی برگشت، چون بازی با حالت بزرگ‌تر اصلاً بالا نیامد. ")
                            .append("اگر خواستید دوباره امتحان کنید، از کارت «دید نقشه» سطح را انتخاب کنید.");
                } else if (persian) {
                    st.put(KEY_VOICE_MODE, VOICE_ENGLISH);
                    st.put(K_RESTORED, 1L);
                    st.put(K_FALLBACKS, st.getInt(K_FALLBACKS, 0) + 1);
                    changed = true;
                    msg.append("\n\nبرای اینکه بازی بالا بیاید، صدای فارسی موقتاً خاموش شد و صدای اصلی انگلیسی برگشت. ")
                            .append("هر زمان خواستید از کارت «بسته فارسی و دوبله» دوباره روشنش کنید.");
                }
            } else {
                boolean perf = C_LOW_MEMORY.equals(v.cause) || C_ANR.equals(v.cause) || C_SYSTEM.equals(v.cause);
                if (perf) {
                    if (level > 0) {
                        st.put(K_MAP_VIEW, level - 1);
                        changed = true;
                        msg.append("\n\nبرای پایداری، «دید نقشه» یک پله کاهش یافت. هر زمان خواستید از کارت «دید نقشه» دوباره بالا ببرید.");
                    }
                } else if (persian) {
                    st.put(KEY_VOICE_MODE, VOICE_ENGLISH);
                    st.put(K_RESTORED, 1L);
                    st.put(K_FALLBACKS, st.getInt(K_FALLBACKS, 0) + 1);
                    changed = true;
                    msg.append("\n\nبرای اینکه دوباره کرش نکند، صدای فارسی موقتاً خاموش شد و صدای اصلی انگلیسی برگشت. ")
                            .append("هر زمان خواستید از کارت «بسته فارسی و دوبله» دوباره روشنش کنید.");
                } else if (level > 0) {
                    st.put(K_MAP_VIEW, level - 1);
                    changed = true;
                    msg.append("\n\nبرای اینکه دوباره کرش نکند، «دید نقشه» یک پله کاهش یافت. هر زمان خواستید از کارت «دید نقشه» دوباره بالا ببرید.");
                }
            }
            if (!changed) {
                msg.append("\n\nاگر تکرار شد، در کارت «دید نقشه» حالت «معمولی» را انتخاب کنید و گزارش فنی را بفرستید.");
            }
            String notice = msg.toString();
            st.put(K_NOTICE, notice);
            return notice;
        }
        return null;
    }

    /**
     * The v6 path. The game's own code is left exactly as it was, so nothing in the game
     * process records a session: the launch marker the game writes itself
     * (`filesDir/launch-&lt;edition&gt;.pending`, removed when the player leaves the game the normal
     * way) is the only trace. The cause comes from the system's process-exit history.
     */
    static String markerCore(Store st, File filesDir, File stronghold, Probe probe) {
        for (String edition : EDITIONS) {
            File pending = pendingFile(filesDir, edition);
            if (!pending.isFile()) continue;
            long start = pending.lastModified() - 2000L;
            pending.delete();
            String why = probe.exitCause(0, start, edition);
            if (why == null || why.isEmpty() || C_USER.equals(why)) continue;   // left normally
            String detail = probe.exitDetail(0, start, edition);
            String voice = st.get(KEY_VOICE_MODE, VOICE_SCRIBE);
            boolean persian = VOICE_DARINOOS.equals(voice) || VOICE_SCRIBE.equals(voice);
            boolean system = C_LOW_MEMORY.equals(why) || C_ANR.equals(why) || C_SYSTEM.equals(why);
            StringBuilder msg = new StringBuilder();
            msg.append("بازی در اجرای قبلی بسته شد (علت: ").append(causeFa(why));
            if (detail != null && !detail.isEmpty()) msg.append(" — ").append(detail);
            msg.append(").");
            if (system) {
                msg.append("\n\nاین بار خودِ سیستم گوشی بازی را متوقف کرد (کمبود حافظه یا پاسخ ندادن)، ")
                        .append("نه بستهٔ فارسی. یک بار گوشی را آزاد کنید یا رزولوشن بازی را پایین‌تر بیاورید.");
            } else if (persian) {
                st.put(KEY_VOICE_MODE, VOICE_ENGLISH);
                st.put(K_RESTORED, 1L);
                st.put(K_FALLBACKS, st.getInt(K_FALLBACKS, 0) + 1);
                msg.append("\n\nصدای فارسی موقتاً خاموش شد و صدای اصلی انگلیسی برگشت، تا ببینیم بازی با آن هم می‌بندد یا نه. ")
                        .append("هر وقت خواستید از کارت «بستهٔ فارسی و دوبله» دوباره روشنش کنید.");
            } else {
                msg.append("\n\nصدای بازی همین حالا هم انگلیسی است، پس مشکل از دوبله نیست. ")
                        .append("لطفاً همین متن را برایم بفرستید.");
            }
            String notice = msg.toString();
            st.put(K_NOTICE, notice);
            return notice;
        }
        return null;
    }

    // ------------------------------------------------------------------ android entry points

    static final class AndroidStore implements Store {
        private final SharedPreferences sp;

        AndroidStore(SharedPreferences sp) {
            this.sp = sp;
        }

        public String get(String key, String def) {
            try {
                return sp.getString(key, def);
            } catch (Throwable t) {
                return def;
            }
        }

        public long getLong(String key, long def) {
            try {
                return sp.getLong(key, def);
            } catch (Throwable t) {
                return def;
            }
        }

        public int getInt(String key, int def) {
            try {
                return sp.getInt(key, def);
            } catch (Throwable t) {
                try {
                    return (int) sp.getLong(key, def);
                } catch (Throwable t2) {
                    return def;
                }
            }
        }

        public void put(String key, String value) {
            sp.edit().putString(key, value).commit();
        }

        public void put(String key, long value) {
            sp.edit().putLong(key, value).commit();
        }

        public void put(String key, int value) {
            sp.edit().putInt(key, value).commit();
        }
    }

    private static final class AndroidProbe implements Probe {
        private final Context ctx;

        AndroidProbe(Context ctx) {
            this.ctx = ctx;
        }

        public int myPid() {
            return Process.myPid();
        }

        public long now() {
            return System.currentTimeMillis();
        }

        public boolean alive(int pid) {
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
                    if (list != null) {
                        for (ActivityManager.RunningAppProcessInfo p : list) {
                            if (p.pid == pid) return true;
                        }
                        return false;
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                return new File("/proc/" + pid).exists();
            } catch (Throwable t) {
                return true;
            }
        }

        public String exitCause(int pid, long since, String edition) {
            if (Build.VERSION.SDK_INT < 30) return "";
            return ExitHistory.cause(ctx, pid, since, edition);
        }

        public String exitDetail(int pid, long since, String edition) {
            if (Build.VERSION.SDK_INT < 30) return "";
            return ExitHistory.detail(ctx, pid, since, edition);
        }
    }

    /** Android 11 and newer only; kept in its own class so older devices never load it. */
    private static final class ExitHistory {
        /** The newest ending of our own processes since {@code since}, or null. */
        private static android.app.ApplicationExitInfo newest(Context ctx, int pid, long since) {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return null;
            String pkg = ctx.getPackageName();
            List<android.app.ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(pkg, pid, 8);
            android.app.ApplicationExitInfo best = null;
            for (android.app.ApplicationExitInfo e : list) {
                if (e.getTimestamp() + 3000L < since) continue;
                String name = e.getProcessName();
                if (name != null && !name.equals(pkg) && !name.startsWith(pkg + ":")) continue;
                if (best == null || e.getTimestamp() > best.getTimestamp()) best = e;
            }
            return best;
        }

        /** Something short and printable for the notice, e.g. "SIGSEGV" or "SIG: 11". */
        static String detail(Context ctx, int pid, long since, String edition) {
            try {
                android.app.ApplicationExitInfo best = newest(ctx, pid, since);
                if (best == null) return "";
                String text = best.getDescription();
                if (text == null || text.isEmpty()) {
                    int status = best.getStatus();
                    return status == 0 ? "" : "status " + status;
                }
                StringBuilder out = new StringBuilder();
                for (int i = 0; i < text.length() && out.length() < 60; i++) {
                    char c = text.charAt(i);
                    if (c == '\n' || c == '\r' || c == '\t') break;
                    out.append(c >= 32 && c < 127 ? c : '?');
                }
                return out.toString().trim();
            } catch (Throwable t) {
                return "";
            }
        }

        static String cause(Context ctx, int pid, long since, String edition) {
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am == null) return "";
                String pkg = ctx.getPackageName();
                List<android.app.ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(pkg, pid, 8);
                android.app.ApplicationExitInfo best = null;
                for (android.app.ApplicationExitInfo e : list) {
                    if (e.getTimestamp() + 3000L < since) continue;
                    String name = e.getProcessName();
                    if (name != null && !name.equals(pkg) && !name.startsWith(pkg + ":")) continue;
                    if (best == null || e.getTimestamp() > best.getTimestamp()) best = e;
                }
                if (best == null) return "";
                switch (best.getReason()) {
                    case android.app.ApplicationExitInfo.REASON_ANR:
                        return C_ANR;
                    case android.app.ApplicationExitInfo.REASON_LOW_MEMORY:
                    case android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                        return C_LOW_MEMORY;
                    case android.app.ApplicationExitInfo.REASON_CRASH:
                        return C_JAVA;
                    case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE:
                        return C_NATIVE;
                    case android.app.ApplicationExitInfo.REASON_EXIT_SELF:
                        return best.getStatus() == 0 ? C_USER : C_EXIT;
                    case android.app.ApplicationExitInfo.REASON_USER_REQUESTED:
                    case android.app.ApplicationExitInfo.REASON_USER_STOPPED:
                    case android.app.ApplicationExitInfo.REASON_PACKAGE_UPDATED:
                    case android.app.ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE:
                    case android.app.ApplicationExitInfo.REASON_FREEZER:
                        return C_USER;
                    case android.app.ApplicationExitInfo.REASON_SIGNALED:
                        return C_NATIVE;
                    case android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                    case android.app.ApplicationExitInfo.REASON_PERMISSION_CHANGE:
                    case android.app.ApplicationExitInfo.REASON_OTHER:
                    default:
                        return C_SYSTEM;
                }
            } catch (Throwable t) {
                return "";
            }
        }
    }

    private static final class Guard implements Thread.UncaughtExceptionHandler {
        private final File dir;
        private final String edition;
        private final Thread.UncaughtExceptionHandler prev;

        Guard(File dir, String edition, Thread.UncaughtExceptionHandler prev) {
            this.dir = dir;
            this.edition = edition;
            this.prev = prev;
        }

        public void uncaughtException(Thread thread, Throwable error) {
            try {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                error.printStackTrace(pw);
                String text = sw.toString();
                writeText(javaFile(dir, edition), System.currentTimeMillis() + "\n"
                        + text.substring(0, Math.min(text.length(), 12000)));
            } catch (Throwable ignored) {
            }
            try {
                if (prev != null) prev.uncaughtException(thread, error);
                else Process.killProcess(Process.myPid());
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Multi-process mode: the game runs in its own process and must see what the launcher
     * wrote a moment ago (voice mode, map view), not an old in-process copy.
     */
    @SuppressWarnings("deprecation")
    private static Store store(Context ctx) {
        return new AndroidStore(ctx.getSharedPreferences(PREFS, Context.MODE_MULTI_PROCESS));
    }

    static void log(File filesDir, String line) {
        try {
            File f = new File(filesDir, LOG);
            String text = readText(f, 1 << 20);
            if (text.length() > 24000) text = text.substring(text.length() - 12000);
            String stamp = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
            writeText(f, text + stamp + " " + line + "\n");
        } catch (Throwable ignored) {
        }
    }

    /** The last lines of the guard's own log, for a bug report. */
    public static String logTail(Context ctx) {
        try {
            String text = readText(new File(ctx.getFilesDir(), LOG), 1 << 20);
            String[] lines = text.split("\n");
            int from = Math.max(0, lines.length - 25);
            StringBuilder sb = new StringBuilder();
            for (int i = from; i < lines.length; i++) sb.append(lines[i]).append('\n');
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * Called from GameActivity right before the engine thread is created: records the session
     * and switches the engine's own crash journal on, so the next launcher start can tell a
     * crash from a normal exit and a failed start from a real game.
     */
    public static void begin(Context ctx, String edition) {
        try {
            if (ctx == null) return;
            String ed = edition == null ? "classic" : edition;
            Store st = store(ctx);
            File dir = ctx.getFilesDir();
            String voice = st.get(KEY_VOICE_MODE, VOICE_SCRIBE);
            int level = st.getInt(K_MAP_VIEW, 0);
            writeSession(dir, ed, Process.myPid(), System.currentTimeMillis(), voice, level);
            javaFile(dir, ed).delete();
            File data = new File(new File(Environment.getExternalStorageDirectory(), "Stronghold"), userdata(ed));
            new File(data, FIRST_FRAME).delete();
            new File(data, NATIVE_JOURNAL).delete();
            try {
                android.system.Os.setenv("STRONGHOLD_CRASH_MONITOR", "1", true);
            } catch (Throwable ignored) {
            }
            Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            if (!(prev instanceof Guard)) {
                Thread.setDefaultUncaughtExceptionHandler(new Guard(dir, ed, prev));
            }
            log(dir, "start " + ed + " voice=" + voice + " level=" + level);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called from GameActivity after the Persian pack was applied. True when the speech folder
     * is ready and the engine may start. When it is not, the player gets a progress bar, the
     * conversion runs (here or in the launcher, whichever holds the lock) and the activity
     * restarts itself as soon as the folder is ready; false tells the caller to stop here.
     */
    public static boolean prepare(Context ctx, String edition, String gamePath) {
        try {
            if (ctx == null || gamePath == null) return true;
            File speech = findSpeech(new File(gamePath));
            if (speech == null || !speech.isDirectory()) return true;
            Store st = store(ctx);
            String voice = st.get(KEY_VOICE_MODE, VOICE_SCRIBE);
            Set<String> skip = VOICE_SCRIBE.equals(voice) ? SCRIBE_SET : null;
            if (ready(st, speech, skip)) {
                if (VOICE_SCRIBE.equals(voice)) background(ctx, st, speech);   // the ten clips the pack copies again
                return true;
            }
            if (!(ctx instanceof Activity)) return true;
            if (st.getInt(K_FORCE_START, 0) != 0) {
                st.put(K_FORCE_START, 0);
                log(ctx.getFilesDir(), "the wait timed out before; starting anyway");
                return true;
            }
            waitForSpeech((Activity) ctx, st, speech, skip, edition);
            return false;
        } catch (Throwable t) {
            return true;       // never keep the game from starting because of the guard itself
        }
    }

    private static void background(final Context ctx, final Store st, final File speech) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                convertLocked(ctx.getApplicationContext(), st, speech);
            }
        }, "speech-guard");
        t.setPriority(Thread.MIN_PRIORITY);
        t.setDaemon(true);
        t.start();
    }

    /**
     * Converts the folder while holding a lock every process of the app shares, so the
     * launcher and the game never work on the same files at once. Returns false when another
     * process is already converting.
     */
    private static boolean convertLocked(Context ctx, Store st, File speech) {
        File dir = ctx.getFilesDir();
        RandomAccessFile raf = null;
        FileLock lock = null;
        try {
            raf = new RandomAccessFile(new File(dir, LOCK), "rw");
            try {
                lock = raf.getChannel().tryLock();
            } catch (Throwable t) {
                lock = null;
            }
            if (lock == null) return false;
            final File progress = new File(dir, PROGRESS);
            writeText(progress, "0 0");
            Counts c = convertDir(speech, null, null, new Ticker() {
                public void onTick(int done, int total) {
                    writeText(progress, done + " " + total);
                }
            });
            storeStamp(st, speech);
            writeText(progress, "1 1");
            log(dir, "converted " + speech.getName() + ": " + c.normalized + " rebuilt, " + c.restored
                    + " restored, " + c.deleted + " set aside, " + c.kept + " already right");
            return true;
        } catch (Throwable t) {
            log(dir, "conversion failed: " + t);
            return false;
        } finally {
            try {
                if (lock != null) lock.release();
            } catch (Throwable ignored) {
            }
            close(raf);
        }
    }

    private static int[] readProgress(File filesDir) {
        String text = readText(new File(filesDir, PROGRESS), 64).trim();
        String[] parts = text.split("\\s+");
        if (parts.length < 2) return null;
        try {
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 0..100 while a conversion runs, -1 when none does. */
    public static int progress(Context ctx) {
        try {
            int[] p = readProgress(ctx.getFilesDir());
            if (p == null || p[1] <= 1 || p[0] >= p[1]) return -1;
            return Math.max(0, Math.min(100, p[0] * 100 / p[1]));
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void waitForSpeech(final Activity act, final Store st, final File speech,
                                      final Set<String> skip, final String edition) {
        if (waiting) return;                 // the layout listener asks again on every pass
        waiting = true;
        final Context app = act.getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        final int side = (int) (16 * act.getResources().getDisplayMetrics().density);

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(side, side, side, side);
        final TextView label = new TextView(act);
        label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        label.setText("فایل‌های صوتی دوبله با قالب اصلی بازی هم‌سان می‌شوند تا بازی کرش نکند. لطفاً صبر کنید…");
        box.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final ProgressBar bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = side;
        bar.setLayoutParams(blp);
        box.addView(bar);

        final boolean[] over = {false};
        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setTitle("آماده‌سازی صداهای دوبله")
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("لغو و بازگشت", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        over[0] = true;
                        waiting = false;
                        pendingFile(act.getFilesDir(), edition).delete();
                        act.finish();
                    }
                })
                .create();
        dialog.show();
        log(act.getFilesDir(), "waiting for the speech folder (" + edition + ")");

        final long began = SystemClock.uptimeMillis();
        ui.post(new Runnable() {
            public void run() {
                if (over[0]) return;
                if (act.isFinishing() || act.isDestroyed()) {
                    over[0] = true;
                    return;
                }
                int[] p = readProgress(app.getFilesDir());
                if (p != null && p[1] > 1) {
                    int pct = Math.max(0, Math.min(100, p[0] * 100 / p[1]));
                    bar.setProgress(pct);
                    label.setText("فایل‌های صوتی دوبله با قالب اصلی بازی هم‌سان می‌شوند تا بازی کرش نکند.\n" + pct + "٪");
                }
                boolean done = ready(st, speech, skip);
                boolean late = SystemClock.uptimeMillis() - began > WAIT_LIMIT_MS;
                if (done || late) {
                    over[0] = true;
                    waiting = false;
                    if (!done) {
                        // never hold the player hostage: the next start runs even if the folder is
                        // still not finished, and the guard reports whatever happens then
                        st.put(K_FORCE_START, 1);
                        log(app.getFilesDir(), "giving up on the wait after " + (WAIT_LIMIT_MS / 1000) + " s");
                    }
                    try {
                        dialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    if (!act.isFinishing() && !act.isDestroyed()) act.recreate();
                    return;
                }
                ui.postDelayed(this, 500);
            }
        });
        background(app, st, speech);
    }

    /** Called from the launcher: converts whatever needs converting before the game starts. */
    public static void prepareAll(final Context ctx) {
        try {
            if (ctx == null) return;
            final Store st = store(ctx);
            List<File> games = PersianPack.findInstalledGameDirs(ctx);
            if (games == null) return;
            String voice = st.get(KEY_VOICE_MODE, VOICE_SCRIBE);
            Set<String> skip = VOICE_SCRIBE.equals(voice) ? SCRIBE_SET : null;
            for (File g : games) {
                final File speech = findSpeech(g);
                if (speech == null || !speech.isDirectory()) continue;
                if (ready(st, speech, skip)) continue;
                background(ctx, st, speech);
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called from the launcher: returns the crash notice once, or null. */
    public static String check(Context ctx) {
        try {
            if (ctx == null) return null;
            File stronghold = new File(Environment.getExternalStorageDirectory(), "Stronghold");
            Store st = store(ctx);
            Probe probe = new AndroidProbe(ctx);
            String notice = crashCore(st, ctx.getFilesDir(), stronghold, probe);
            if (notice == null) notice = markerCore(st, ctx.getFilesDir(), stronghold, probe);
            if (notice != null) log(ctx.getFilesDir(), "fallback: " + notice.replace('\n', ' '));
            return notice;
        } catch (Throwable t) {
            return null;
        }
    }

    /** The pending notice, or null; reading it clears it. */
    public static String takeNotice(Context ctx) {
        try {
            Store st = store(ctx);
            String n = st.get(K_NOTICE, null);
            if (n != null) st.put(K_NOTICE, "");
            return n == null || n.isEmpty() ? null : n;
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean restored(Context ctx) {
        try {
            return store(ctx).getInt(K_RESTORED, 0) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clearRestored(Context ctx) {
        try {
            store(ctx).put(K_RESTORED, 0);
        } catch (Throwable ignored) {
        }
    }

    /** The engine's own journal of the last session that left one, for a bug report. */
    public static String latestReport(Context ctx) {
        try {
            File stronghold = new File(Environment.getExternalStorageDirectory(), "Stronghold");
            File best = null;
            for (String edition : EDITIONS) {
                File r = new File(stronghold, userdata(edition) + "/" + NATIVE_JOURNAL);
                if (r.isFile() && (best == null || r.lastModified() > best.lastModified())) best = r;
            }
            return best == null ? "" : readText(best, 65536);
        } catch (Throwable t) {
            return "";
        }
    }

    /** After the installer copied the pack: convert every file and refresh the stamps. */
    public static String afterInstall(Context ctx, File gameDir, Progress cb) {
        try {
            File speech = findSpeech(gameDir);
            if (speech == null) return "";
            Counts c = convertDir(speech, null, cb, null);
            if (ctx != null) {
                Store st = store(ctx);
                storeStamp(st, speech);
                st.put(K_RESTORED, 0L);
            }
            StringBuilder s = new StringBuilder();
            if (c.normalized > 0) s.append(c.normalized).append(" فایل با قالب اصلی هم‌سان شد");
            if (c.restored > 0) s.append(s.length() > 0 ? "، " : "").append(c.restored)
                    .append(" فایل خراب به صدای اصلی برگشت");
            if (c.deleted > 0) s.append(s.length() > 0 ? "، " : "").append(c.deleted)
                    .append(" فایل نامعتبر کنار گذاشته شد");
            return s.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
