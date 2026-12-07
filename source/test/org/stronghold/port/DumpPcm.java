package org.stronghold.port;

import java.io.File;
import java.io.FileOutputStream;

/** Decodes WAV files with the app's own decoder and writes 16-bit PCM, for outside comparison. */
public final class DumpPcm {
    public static void main(String[] args) throws Exception {
        for (int a = 0; a + 1 < args.length; a += 2) {
            byte[] b = Wav.readAll(new File(args[a]));
            Wav.Info f = Wav.inspect(b, b.length);
            float[][] pcm = Wav.decode(b, f);
            if (pcm == null) {
                System.out.println("DECODE FAILED " + args[a]);
                continue;
            }
            int ch = pcm.length, n = pcm[0].length;
            byte[] out = new byte[n * ch * 2];
            double ss = 0, sd = 0;
            for (int i = 0; i < n; i++) {
                for (int c = 0; c < ch; c++) {
                    int v = Math.round(pcm[c][i] * 32767f);
                    if (v > 32767) v = 32767;
                    if (v < -32768) v = -32768;
                    out[(i * ch + c) * 2] = (byte) v;
                    out[(i * ch + c) * 2 + 1] = (byte) (v >> 8);
                    ss += (double) pcm[c][i] * pcm[c][i];
                    if (i > 0) {
                        double d = pcm[c][i] - pcm[c][i - 1];
                        sd += d * d;
                    }
                }
            }
            FileOutputStream o = new FileOutputStream(args[a + 1]);
            o.write(out);
            o.close();
            double rms = Math.sqrt(ss / (n * ch)), dr = Math.sqrt(sd / (n * ch));
            System.out.printf("%s tag=%d ch=%d rate=%d ba=%d frames=%d fact=%d rms=%.4f diff/rms=%.3f%n",
                    new File(args[a]).getName(), f.tag, ch, f.rate, f.blockAlign, n, f.factSamples, rms, dr / rms);
        }
    }
}
