package org.stronghold.port;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plain JVM checks for the speech format guard.
 * Run with: java org.stronghold.port.SpeechGuardTest [voice_fa_dir] [english_speech_dir]
 */
public final class SpeechGuardTest {

    private static int failures = 0;

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
        if (!ok) failures++;
    }

    // ------------------------------------------------------------------ helpers

    private static byte[] fmt(int tag, int ch, int rate, int blockAlign, int bits, int cbSize, int extra) {
        byte[] b = new byte[extra > 0 ? 18 + extra : 16];
        b[0] = (byte) tag;
        b[1] = (byte) (tag >> 8);
        b[2] = (byte) ch;
        b[3] = (byte) (ch >> 8);
        b[4] = (byte) rate;
        b[5] = (byte) (rate >> 8);
        b[6] = (byte) (rate >> 16);
        b[7] = (byte) (rate >> 24);
        int avg = tag == 1 ? rate * blockAlign : rate * blockAlign / 2;
        b[8] = (byte) avg;
        b[9] = (byte) (avg >> 8);
        b[10] = (byte) (avg >> 16);
        b[11] = (byte) (avg >> 24);
        b[12] = (byte) blockAlign;
        b[13] = (byte) (blockAlign >> 8);
        b[14] = (byte) bits;
        b[15] = (byte) (bits >> 8);
        if (b.length >= 18) {
            b[16] = (byte) cbSize;
            b[17] = (byte) (cbSize >> 8);
        }
        return b;
    }

    private static Wav.Info template(int tag, int ch, int rate, int blockAlign, int bits, String layout) {
        Wav.Info t = new Wav.Info();
        t.tag = tag;
        t.channels = ch;
        t.rate = rate;
        t.blockAlign = blockAlign;
        t.bits = bits;
        t.layout = layout;
        int extra = tag == Wav.TAG_IMA_ADPCM ? 2 : tag == Wav.TAG_MS_ADPCM ? 32 : 0;
        t.fmt = fmt(tag, ch, rate, blockAlign, bits, extra, extra);
        if (extra == 2) {
            int spb = Wav.samplesPerBlock(tag, ch, blockAlign);
            t.fmt[18] = (byte) spb;
            t.fmt[19] = (byte) (spb >> 8);
        } else if (extra == 32) {
            int spb = Wav.samplesPerBlock(tag, ch, blockAlign);
            t.fmt[18] = (byte) spb;
            t.fmt[19] = (byte) (spb >> 8);
            for (int k = 0; k < 7; k++) {
                int a = new int[]{256, 512, 0, 192, 240, 460, 392}[k];
                int c = new int[]{0, -256, 0, 64, 0, -208, -232}[k];
                t.fmt[20 + k * 4] = (byte) a;
                t.fmt[21 + k * 4] = (byte) (a >> 8);
                t.fmt[22 + k * 4] = (byte) c;
                t.fmt[23 + k * 4] = (byte) (c >> 8);
            }
        }
        t.hasFact = layout.contains("fact");
        t.dataSize = tag == Wav.TAG_PCM || tag == Wav.TAG_ALAW || tag == Wav.TAG_ULAW
                ? 22050L * blockAlign : 4L * blockAlign;   // about two seconds of the original
        return t;
    }

    private static float[][] tone(int ch, int frames, int rate) {
        float[][] pcm = new float[ch][frames];
        for (int c = 0; c < ch; c++) {
            for (int i = 0; i < frames; i++) {
                double t = (double) i / rate;
                pcm[c][i] = (float) (0.45 * Math.sin(2 * Math.PI * (180 + 90 * c) * t)
                        + 0.2 * Math.sin(2 * Math.PI * 733 * t) * Math.sin(2 * Math.PI * 3 * t));
            }
        }
        return pcm;
    }

    private static byte[] wav(int tag, int ch, int rate, int blockAlign, int bits, String layout, float[][] pcm) {
        Wav.Info t = template(tag, ch, rate, blockAlign, bits, layout);
        byte[] out = Wav.encode(pcm, t);
        if (out == null) throw new IllegalStateException("encode failed for tag " + tag);
        return out;
    }

    private static void write(File f, byte[] b) throws Exception {
        FileOutputStream o = new FileOutputStream(f);
        o.write(b);
        o.close();
    }

    private static double rmsError(float[][] a, float[][] b) {
        int n = Math.min(a[0].length, b[0].length);
        double se = 0;
        for (int c = 0; c < a.length; c++) {
            for (int i = 0; i < n; i++) {
                double d = a[c][i] - b[c][i];
                se += d * d;
            }
        }
        return Math.sqrt(se / (n * a.length));
    }

    private static double rms(float[][] a) {
        double ss = 0;
        int n = a[0].length * a.length;
        for (float[] c : a) {
            for (float v : c) ss += (double) v * v;
        }
        return Math.sqrt(ss / n);
    }

    /**
     * Mean sample-to-sample step inside the blocks against the step across block boundaries.
     * A decoder that reads the blocks in the wrong order or from the wrong place shows a jump
     * at every boundary; a correct one continues the waveform.
     */
    private static double boundaryRatio(Wav.Info f, float[][] pcm) {
        int spb = Wav.samplesPerBlock(f.tag, f.channels, f.blockAlign);
        if (spb <= 0) return 1.0;
        double inner = 0, bound = 0;
        long ni = 0, nb = 0;
        for (float[] x : pcm) {
            for (int i = 1; i < x.length; i++) {
                double d = Math.abs(x[i] - x[i - 1]);
                if (i % spb == 0) {
                    bound += d;
                    nb++;
                } else {
                    inner += d;
                    ni++;
                }
            }
        }
        if (ni == 0 || nb == 0 || inner <= 0) return 1.0;
        return (bound / nb) / (inner / ni);
    }

    // ------------------------------------------------------------------ fake android

    private static final class MemStore implements SpeechGuard.Store {
        final Map<String, Object> map = new HashMap<String, Object>();

        public String get(String key, String def) {
            Object v = map.get(key);
            return v instanceof String ? (String) v : def;
        }

        public long getLong(String key, long def) {
            Object v = map.get(key);
            return v instanceof Long ? (Long) v : def;
        }

        public int getInt(String key, int def) {
            Object v = map.get(key);
            if (v instanceof Integer) return (Integer) v;
            if (v instanceof Long) return (int) (long) (Long) v;   // like the real store's fallback
            return def;
        }

        public void put(String key, String value) {
            map.put(key, value);
        }

        public void put(String key, long value) {
            map.put(key, value);
        }

        public void put(String key, int value) {
            map.put(key, value);
        }
    }

    private static final class Probe implements SpeechGuard.Probe {
        int pid = 100;
        String detail = "";
        long now = 1000;
        String exit = "";

        public int myPid() {
            return pid;
        }

        public boolean alive(int p) {
            return p == pid;
        }

        public long now() {
            return now;
        }

        public String exitCause(int p, long since, String edition) {
            return exit;
        }

        public String exitDetail(int p, long since, String edition) {
            return detail;
        }
    }

    // ------------------------------------------------------------------ tests

    public static void main(String[] args) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "sgtest");
        deleteTree(dir);
        new File(dir, "fx/speech").mkdirs();
        File assets = new File(args.length > 0 ? args[0] : "/tmp/build/dec/assets/voice_fa");
        File english = new File(args.length > 1 ? args[1] : "/home/user/.cache/speech_en");

        // 1. every supported target format round-trips
        float[][] pcm = tone(1, 22050, 22050);
        int[][] targets = {
                {Wav.TAG_PCM, 2, 22050, 16}, {Wav.TAG_PCM, 1, 22050, 8}, {Wav.TAG_PCM, 1, 22050, 24},
                {Wav.TAG_IMA_ADPCM, 256, 22050, 4}, {Wav.TAG_IMA_ADPCM, 512, 22050, 4},
                {Wav.TAG_IMA_ADPCM, 1024, 22050, 4},
                {Wav.TAG_MS_ADPCM, 256, 22050, 4}, {Wav.TAG_MS_ADPCM, 512, 22050, 4},
                {Wav.TAG_ALAW, 1, 22050, 8}, {Wav.TAG_ULAW, 1, 22050, 8}};
        for (int[] t : targets) {
            int ch = t[0] == Wav.TAG_IMA_ADPCM && t[1] == 1024 ? 2 : 1;
            float[][] src = ch == 2 ? tone(2, 22050, 22050) : pcm;
            byte[] b = wav(t[0], ch, t[2], t[1], t[3], "fmt,data", src);
            Wav.Info f = Wav.inspect(b, b.length);
            float[][] back = Wav.decode(b, f);
            boolean ok = Wav.valid(f) && back != null && back[0].length > 20000;
            double err = ok ? rmsError(src, back) : 9;
            check(ok && err < (t[0] == Wav.TAG_PCM ? 0.01 : 0.12),
                    "round trip tag=" + t[0] + " ch=" + ch + " block=" + t[1] + " bits=" + t[3]
                            + " err=" + String.format("%.4f", err));
        }

        // 2. the real English files: readable, self-consistent, continuous across blocks
        File[] en = english.listFiles();
        Wav.Info ima = null;
        byte[] englishBytes = null;
        if (en != null && en.length > 0) {
            Arrays.sort(en);
            int bad = 0, checked = 0, reencoded = 0, reBad = 0;
            double worst = 0;
            String worstName = "";
            for (File c : en) {
                if (!c.getName().endsWith(".wav")) continue;
                byte[] b = Wav.readAll(c);
                Wav.Info f = Wav.inspect(b, b.length);
                if (f == null || !Wav.valid(f) || !Wav.canonical(b, b.length, f)) {
                    bad++;
                    if (bad < 5) System.out.println("  not canonical: " + c.getName());
                    continue;
                }
                float[][] d = Wav.decode(b, f);
                long frames = Wav.framesOf(f.dataSize, f);
                if (d == null || d[0].length != frames || rms(d) < 0.003
                        || (f.hasFact && (f.factSamples > frames || frames - f.factSamples > 7))) {
                    bad++;
                    if (bad < 5) System.out.println("  decode mismatch: " + c.getName());
                    continue;
                }
                double r = boundaryRatio(f, d);
                if (r > worst) {
                    worst = r;
                    worstName = c.getName();
                }
                if (r > 4.0) {
                    bad++;
                    if (bad < 5) System.out.println("  discontinuity " + String.format("%.2f", r) + ": " + c.getName());
                }
                checked++;
                if (checked % 25 == 0) {
                    byte[] out = Wav.normalize(b, f);
                    if (out == null || !Wav.canonical(out, out.length, f)) reBad++;
                    else reencoded++;
                }
            }
            check(bad == 0, "English originals read back exactly: " + checked + " files, " + bad + " bad, "
                    + "worst block boundary step ratio " + String.format("%.2f", worst) + " (" + worstName + ")");
            check(reBad == 0, "English originals re-encode into their own format: " + reencoded + " ok, " + reBad + " bad");
            for (File c : en) {
                if (c.getName().equals("General_Startgame.wav")) {
                    englishBytes = Wav.readAll(c);
                    ima = Wav.inspect(englishBytes, englishBytes.length);
                }
            }
            check(ima != null && ima.tag == Wav.TAG_IMA_ADPCM && ima.blockAlign == 512 && ima.hasFact,
                    "template General_Startgame.wav: tag=" + (ima == null ? -1 : ima.tag)
                            + " block=" + (ima == null ? -1 : ima.blockAlign) + " layout=" + (ima == null ? "" : ima.layout));
        } else {
            System.out.println("SKIP English originals (not found at " + english + ")");
            ima = template(Wav.TAG_IMA_ADPCM, 1, 22050, 512, 4, "fmt,fact,data");
            englishBytes = wav(Wav.TAG_IMA_ADPCM, 1, 22050, 512, 4, "fmt,fact,data", tone(1, 11025, 22050));
        }
        final Wav.Info tpl = ima;
        final byte[] tplBytes = englishBytes;

        // 3. the bundled Scribe clips convert into the layout of the file they replace
        File[] clips = assets.listFiles();
        if (clips != null && clips.length > 0) {
            int converted = 0, bad = 0;
            for (File c : clips) {
                if (!c.getName().endsWith(".wav")) continue;
                byte[] src = Wav.readAll(c);
                Wav.Info own = Wav.inspect(src, src.length);
                Wav.Info t = tpl;
                File e = new File(english, c.getName());
                if (e.isFile()) {
                    Wav.Info x = Wav.inspectFile(e);
                    if (Wav.valid(x)) t = x;
                }
                byte[] out = Wav.normalize(src, t);
                if (out == null) {
                    bad++;
                    continue;
                }
                Wav.Info o = Wav.inspect(out, out.length);
                float[][] a = Wav.decode(src, own);
                float[][] b = Wav.decode(out, o);
                if (Wav.canonical(out, out.length, t) && Arrays.equals(o.fmt, t.fmt)
                        && a != null && b != null && rmsError(a, b) < 0.12) converted++;
                else bad++;
            }
            check(converted >= 10 && bad == 0, "Scribe clips converted to the original format: " + converted + " ok, " + bad + " bad");
        } else {
            System.out.println("SKIP Scribe clips (assets not found at " + assets + ")");
        }

        // 4. what a dubbing pack may look like, rebuilt into the original layout
        float[][] voice = Wav.decode(tplBytes, tpl);
        byte[] pcm16 = wav(Wav.TAG_PCM, 1, 22050, 2, 16, "fmt,data", voice);
        byte[] out1 = Wav.normalize(pcm16, tpl);
        check(out1 != null && Wav.canonical(out1, out1.length, tpl), "PCM16 -> original IMA layout");
        byte[] ima256 = wav(Wav.TAG_IMA_ADPCM, 1, 22050, 256, 4, "fmt,data", voice);
        byte[] out1b = Wav.normalize(ima256, tpl);
        check(out1b != null && Wav.canonical(out1b, out1b.length, tpl)
                && rmsError(voice, Wav.decode(out1b, Wav.inspect(out1b, out1b.length))) < 0.12,
                "IMA 256 without a fact chunk -> original IMA layout");
        byte[] stereo44 = wav(Wav.TAG_PCM, 2, 44100, 4, 16, "fmt,data", tone(2, 44100, 44100));
        byte[] out2 = Wav.normalize(stereo44, tpl);
        check(out2 != null && Wav.canonical(out2, out2.length, tpl), "stereo 44.1k -> mono 22.05k IMA");
        byte[] cut = Arrays.copyOf(pcm16, pcm16.length - 5000);
        byte[] out4 = Wav.normalize(cut, tpl);
        check(out4 != null && Wav.canonical(out4, out4.length, tpl), "truncated file is rebuilt");
        byte[] badFact = tplBytes.clone();
        int factAt = badFact.length - 8 - (int) tpl.dataSize - 12;
        if (tpl.layout.startsWith("fmt,fact")) {
            badFact[factAt] = (byte) 0xFF;
            badFact[factAt + 1] = (byte) 0xFF;
            badFact[factAt + 2] = (byte) 0xFF;
            badFact[factAt + 3] = (byte) 0x7F;
            check(!Wav.canonical(badFact, badFact.length, tpl), "a sample count longer than the data is not canonical");
            byte[] fixed = Wav.normalize(badFact, tpl);
            Wav.Info fi = fixed == null ? null : Wav.inspect(fixed, fixed.length);
            check(fixed != null && Wav.canonical(fixed, fixed.length, tpl) && fi.factSamples == voice[0].length,
                    "a wrong sample count is corrected (" + (fi == null ? -1 : fi.factSamples) + " samples)");
        }
        byte[] badRiff = tplBytes.clone();
        badRiff[4] = 0x55;
        check(!Wav.canonical(badRiff, badRiff.length, tpl), "wrong RIFF size is not canonical");
        check(Wav.normalize(badRiff, tpl) != null, "wrong RIFF size is rebuilt");
        byte[] garbage = new byte[4096];
        for (int i = 0; i < garbage.length; i++) garbage[i] = (byte) (i * 31);
        check(Wav.normalize(garbage, tpl) == null, "garbage is rejected");
        check(Wav.normalize(new byte[0], tpl) == null, "empty file is rejected");
        byte[] tiny = wav(Wav.TAG_PCM, 1, 22050, 2, 16, "fmt,data", tone(1, 200, 22050));
        check(Wav.normalize(tiny, tpl) == null, "9 ms clip is rejected");
        byte[] wrongSpb = ima256.clone();
        wrongSpb[18] = 0x11;
        wrongSpb[19] = 0x22;
        check(Wav.normalize(wrongSpb, tpl) == null, "a block size that contradicts the header is rejected");

        // 5. layouts with fact and extra chunks
        Wav.Info withFact = template(Wav.TAG_IMA_ADPCM, 1, 22050, 256, 4, "fmt,fact,data");
        byte[] factFile = Wav.encode(pcm, withFact);
        check(Wav.canonical(factFile, factFile.length, withFact), "fmt,fact,data layout is canonical");
        byte[] out5 = Wav.normalize(pcm16, withFact);
        check(out5 != null && Wav.canonical(out5, out5.length, withFact), "PCM16 -> fmt,fact,data");
        Wav.Info withList = template(Wav.TAG_IMA_ADPCM, 1, 22050, 256, 4, "fmt,LIST,data");
        withList.extra.add(new Wav.Chunk(new byte[]{'L', 'I', 'S', 'T'},
                new byte[]{'I', 'N', 'F', 'O', 1, 2, 3, 4}));
        byte[] listFile = Wav.encode(pcm, withList);
        check(Wav.canonical(listFile, listFile.length, withList), "fmt,LIST,data layout is canonical");
        byte[] out6 = Wav.normalize(pcm16, withList);
        check(out6 != null && Wav.canonical(out6, out6.length, withList), "PCM16 keeps the LIST chunk");
        Wav.Info pcmList = template(Wav.TAG_PCM, 1, 22050, 2, 16, "fmt,data,LIST");
        pcmList.extra.add(new Wav.Chunk(new byte[]{'L', 'I', 'S', 'T'}, new byte[]{'I', 'N', 'F', 'O', 9, 9}));
        byte[] out7 = Wav.normalize(ima256, pcmList);
        check(out7 != null && Wav.canonical(out7, out7.length, pcmList), "IMA -> PCM16 with a LIST chunk after the data");

        // 6. SpeechGuard on a directory
        File speech = new File(dir, "fx/speech");
        File bak = new File(dir, "fx/speech_en_bak");
        bak.mkdirs();
        write(new File(bak, "General_Startgame.wav"), tplBytes);
        write(new File(bak, "Food_None.wav"), tplBytes);
        write(new File(bak, "Other.wav"), tplBytes);
        write(new File(speech, "General_Startgame.wav"), pcm16);
        write(new File(speech, "Food_None.wav"), ima256);
        write(new File(speech, "Other.wav"), tplBytes);
        write(new File(speech, "Broken.wav"), garbage);
        write(new File(speech, "NoBackup.wav"), pcm16);
        SpeechGuard.Counts c = SpeechGuard.normalizeDir(speech, null, null);
        check(c.normalized == 2 && c.restored == 0 && c.deleted == 1 && c.kept == 2,
                "normalizeDir counts " + c.normalized + "/" + c.restored + "/" + c.deleted + "/" + c.kept);
        check(Wav.canonical(Wav.readAll(new File(speech, "General_Startgame.wav")),
                (int) new File(speech, "General_Startgame.wav").length(), tpl), "Scribe file now matches the original");
        check(Wav.canonical(Wav.readAll(new File(speech, "Food_None.wav")),
                (int) new File(speech, "Food_None.wav").length(), tpl), "dubbing file now matches the original");
        check(!new File(speech, "Broken.wav").exists() && new File(dir, "fx/speech_bad/Broken.wav").isFile(),
                "unreadable file moved out of the speech folder");
        check(Wav.inspectFile(new File(speech, "NoBackup.wav")) != null, "file without backup kept");

        // 7. the folder check: convert once, remember it, notice later changes
        MemStore st = new MemStore();
        check(!SpeechGuard.ready(st, speech, null), "a fresh install is not ready");
        SpeechGuard.convertDir(speech, null, null, new SpeechGuard.Ticker() {
            public void onTick(int done, int total) {
            }
        });
        SpeechGuard.storeStamp(st, speech);
        check(SpeechGuard.ready(st, speech, null), "the converted folder is recorded as ready");
        Set<String> scribe = new HashSet<String>(Arrays.asList(SpeechGuard.SCRIBE));
        check(SpeechGuard.ready(st, speech, scribe), "the Scribe stamp agrees");
        write(new File(speech, "General_Startgame.wav"), pcm16);     // PersianPack copies it again
        check(SpeechGuard.ready(st, speech, scribe), "rewriting one of the ten Scribe clips needs no pass");
        check(!SpeechGuard.ready(st, speech, null), "a dubbing pack owns those clips too");
        write(new File(speech, "Other.wav"), pcm16);
        check(!SpeechGuard.ready(st, speech, scribe), "a changed dubbing file needs a pass");
        SpeechGuard.convertDir(speech, null, null, null);
        SpeechGuard.storeStamp(st, speech);
        check(SpeechGuard.ready(st, speech, null) && SpeechGuard.ready(st, speech, scribe),
                "the recorded folder is ready again");
        check(Wav.canonical(Wav.readAll(new File(speech, "Other.wav")),
                (int) new File(speech, "Other.wav").length(), tpl), "the pass converted the dubbing file");
        check(Wav.canonical(Wav.readAll(new File(speech, "General_Startgame.wav")),
                (int) new File(speech, "General_Startgame.wav").length(), tpl), "and the Scribe clip");

        // 8. session recording and crash recovery
        File files = new File(dir, "files");
        files.mkdirs();
        File stronghold = new File(dir, "Stronghold");
        File data = new File(stronghold, "userdata");
        data.mkdirs();
        File journal = new File(data, "stronghold-crash.txt");
        Probe probe = new Probe();
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null, "no session, no crash");

        SpeechGuard.writeSession(files, "extreme", 4242, 1000L, SpeechGuard.VOICE_SCRIBE, 0);
        probe.pid = 4242;
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null, "a running session is left alone");
        check(SpeechGuard.sessionFile(files, "extreme").isFile(), "the running session is still recorded");

        probe.pid = 100;
        write(new File(files, "launch-extreme.pending"), new byte[0]);   // the launcher's marker
        write(journal, "Game exit: 0\n".getBytes("UTF-8"));
        journal.setLastModified(2000L);
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null, "\"Game exit: 0\" is a clean exit");
        check(!SpeechGuard.sessionFile(files, "extreme").exists(), "a finished session is forgotten");

        st.put(SpeechGuard.KEY_VOICE_MODE, SpeechGuard.VOICE_DARINOOS);
        SpeechGuard.writeSession(files, "extreme", 4242, 3000L, SpeechGuard.VOICE_DARINOOS, 0);
        write(new File(files, "launch-extreme.pending"), new byte[0]);
        write(journal, ("Native signal: 0x000000000000000b\nSignal code: 0x0000000000000001\n"
                + "Fault address: 0x0000000000000000\nGuest function: 0x00000000004b33b0\n").getBytes("UTF-8"));
        journal.setLastModified(4000L);
        String notice = SpeechGuard.crashCore(st, files, stronghold, probe);
        check(notice != null && notice.contains("خطای موتور بازی") && notice.contains("11"),
                "a native signal is a crash: " + (notice == null ? "null" : notice.replace('\n', ' ')));
        check(SpeechGuard.VOICE_ENGLISH.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")),
                "the Persian voice is switched off after a crash");
        check(st.getInt(SpeechGuard.K_RESTORED, 0) == 1 && st.getInt(SpeechGuard.K_FALLBACKS, 0) == 1,
                "the fallback is counted");
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null, "the same crash is reported once");

        SpeechGuard.writeSession(files, "stronghold", 5151, 5000L, SpeechGuard.VOICE_ENGLISH, 0);
        probe.exit = SpeechGuard.C_USER;
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null,
                "a session the player ended himself is not a crash");
        SpeechGuard.writeSession(files, "stronghold", 5151, 6000L, SpeechGuard.VOICE_ENGLISH, 2);
        write(new File(files, "launch-stronghold.pending"), new byte[0]);
        File sdata = new File(stronghold, "userdata-stronghold");
        sdata.mkdirs();
        File firstFrame = new File(sdata, "stronghold-first-frame");
        write(firstFrame, new byte[0]);
        firstFrame.setLastModified(7000L);          // the engine had drawn
        probe.exit = SpeechGuard.C_ANR;
        st.put(SpeechGuard.K_MAP_VIEW, 2);
        notice = SpeechGuard.crashCore(st, files, stronghold, probe);
        check(notice != null && notice.contains("عدم پاسخ‌گویی") && st.getInt(SpeechGuard.K_MAP_VIEW, -1) == 1,
                "an ANR lowers the map view");
        check(SpeechGuard.VOICE_ENGLISH.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")), "an ANR keeps the voice");

        st.put(SpeechGuard.KEY_VOICE_MODE, SpeechGuard.VOICE_SCRIBE);
        SpeechGuard.writeSession(files, "classic", 6161, 7000L, SpeechGuard.VOICE_SCRIBE, 0);
        probe.exit = "";
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null
                        && SpeechGuard.VOICE_SCRIBE.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")),
                "an ending nobody can explain changes nothing");

        SpeechGuard.writeSession(files, "classic", 6161, 8000L, SpeechGuard.VOICE_SCRIBE, 0);
        write(new File(files, "launch-classic.pending"), new byte[0]);
        write(new File(files, "sg-java-classic"),
                "8000\njava.lang.IllegalStateException: boom\n\tat org.stronghold.port.GameActivity.startGame\n".getBytes("UTF-8"));
        notice = SpeechGuard.crashCore(st, files, stronghold, probe);
        check(notice != null && notice.contains("خطای برنامه")
                        && SpeechGuard.VOICE_ENGLISH.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")),
                "a Java failure is a crash");

        st.put(SpeechGuard.KEY_VOICE_MODE, SpeechGuard.VOICE_SCRIBE);
        SpeechGuard.writeSession(files, "extreme", 4242, 9000L, SpeechGuard.VOICE_SCRIBE, 0);
        probe.exit = "";
        new File(files, "launch-extreme.pending").delete();
        new File(files, "launch-classic.pending").delete();
        new File(files, "launch-stronghold.pending").delete();
        write(journal, "Native signal: 0x000000000000000b\n".getBytes("UTF-8"));
        journal.setLastModified(4000L);
        check(SpeechGuard.crashCore(st, files, stronghold, probe) == null
                        && SpeechGuard.VOICE_SCRIBE.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")),
                "a journal older than the session is not this session's");

        SpeechGuard.writeSession(files, "extreme", 4242, 10000L, SpeechGuard.VOICE_SCRIBE, 0);
        write(new File(files, "launch-extreme.pending"), new byte[0]);
        write(journal, "Game exit: 3\n".getBytes("UTF-8"));
        journal.setLastModified(11000L);
        notice = SpeechGuard.crashCore(st, files, stronghold, probe);
        check(notice != null && notice.contains("خروج غیرعادی"), "a non-zero exit code is a crash");

        // 9. the v6 path: the launch marker alone says a session ended badly
        st.put(SpeechGuard.KEY_VOICE_MODE, SpeechGuard.VOICE_SCRIBE);
        st.put(SpeechGuard.K_FALLBACKS, 0);
        probe.exit = SpeechGuard.C_NATIVE;
        probe.detail = "SIGSEGV";
        write(new File(files, "launch-classic.pending"), new byte[0]);
        notice = SpeechGuard.markerCore(st, files, stronghold, probe);
        check(notice != null && notice.contains("خطای موتور بازی") && notice.contains("SIGSEGV"),
                "the marker alone reports a native crash");
        check(!new File(files, "launch-classic.pending").exists(), "the marker is consumed once");
        check(SpeechGuard.VOICE_ENGLISH.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")),
                "a crash with a Persian voice falls back to English");

        st.put(SpeechGuard.KEY_VOICE_MODE, SpeechGuard.VOICE_DARINOOS);
        write(new File(files, "launch-extreme.pending"), new byte[0]);
        probe.exit = SpeechGuard.C_LOW_MEMORY;
        notice = SpeechGuard.markerCore(st, files, stronghold, probe);
        check(notice != null && notice.contains("کمبود حافظه")
                        && SpeechGuard.VOICE_DARINOOS.equals(st.get(SpeechGuard.KEY_VOICE_MODE, "")),
                "a low-memory kill keeps the voice");

        write(new File(files, "launch-classic.pending"), new byte[0]);
        probe.exit = SpeechGuard.C_USER;
        check(SpeechGuard.markerCore(st, files, stronghold, probe) == null,
                "a session the player left himself is not reported");

        check(SpeechGuard.markerCore(st, files, stronghold, probe) == null, "nothing left to report");

        System.out.println(failures == 0 ? "ALL PASS" : (failures + " FAILED"));
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void deleteTree(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) deleteTree(k);
            }
        }
        f.delete();
    }
}
