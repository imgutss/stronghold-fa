package org.stronghold.port;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Minimal RIFF/WAVE reader and writer.
 *
 * <p>The game engine was built for one exact speech layout (the original English files). A dubbing
 * file that uses another sample rate, another ADPCM block size, extra chunks or a cut-off data
 * chunk sends the engine through code it never runs with its own files. This class rewrites a
 * dubbing file so that it is structurally identical to the original: the {@code fmt} chunk is
 * copied byte for byte from the original, the chunk order and the other chunks are the
 * original's, and the data chunk is complete.</p>
 */
final class Wav {

    static final int TAG_PCM = 1, TAG_MS_ADPCM = 2, TAG_IEEE = 3, TAG_ALAW = 6, TAG_ULAW = 7,
            TAG_IMA_ADPCM = 0x11;

    private static final int[] INDEX = {
            -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] STEP = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
            50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253,
            279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166,
            1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428,
            4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289,
            16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};
    private static final int[][] MS_COEF = {
            {256, 0}, {512, -256}, {0, 0}, {192, 64}, {240, 0}, {460, -208}, {392, -232}};
    /** Step adaptation of MS ADPCM, indexed by the magnitude of the nibble. */
    private static final int[] MS_ADAPT = {230, 230, 230, 230, 307, 409, 512, 614};
    private static final int EXTRA_LIMIT = 256 * 1024;

    /** A chunk that is neither fmt, data nor fact. */
    static final class Chunk {
        final byte[] id;   // the four id bytes exactly as they are in the file
        final byte[] body;

        Chunk(byte[] id, byte[] body) {
            this.id = id;
            this.body = body;
        }
    }

    /** What a file looks like; null for anything that is not RIFF/WAVE. */
    static final class Info {
        boolean riff;       // the RIFF size field matches the file length
        boolean truncated;  // a chunk claims more bytes than the file holds
        boolean oversized;  // a chunk too large to reproduce
        boolean tail;       // bytes left over after the last chunk
        int tag, channels, rate, blockAlign, bits, cbSize;
        byte[] fmt;         // raw fmt chunk payload
        long dataOffset, dataSize, fileSize;
        boolean hasFact;
        long factSamples;
        String layout = ""; // chunk ids in file order, for example "fmt,data"
        List<Chunk> extra = new ArrayList<Chunk>();
    }

    private Wav() {
    }

    // ------------------------------------------------------------------ little endian helpers

    private static int u16(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
    }

    private static int u32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16)
                | ((b[o + 3] & 0xFF) << 24);
    }

    private static long u32l(byte[] b, int o) {
        return u32(b, o) & 0xFFFFFFFFL;
    }

    private static void p16(byte[] b, int o, int v) {
        b[o] = (byte) v;
        b[o + 1] = (byte) (v >> 8);
    }

    private static void p32(byte[] b, int o, int v) {
        b[o] = (byte) v;
        b[o + 1] = (byte) (v >> 8);
        b[o + 2] = (byte) (v >> 16);
        b[o + 3] = (byte) (v >> 24);
    }

    private static void tag(byte[] b, int o, String id) {
        for (int i = 0; i < 4; i++) b[o + i] = (byte) id.charAt(i);
    }

    private static String id(byte[] b, int o) {
        char[] c = new char[4];
        for (int i = 0; i < 4; i++) {
            int v = b[o + i] & 0xFF;
            c[i] = (v >= 32 && v < 127) ? (char) v : '?';
        }
        return new String(c).trim();
    }

    // ------------------------------------------------------------------ inspection

    static Info inspect(byte[] b, int len) {
        if (b == null || len < 12 || len > b.length) return null;
        if (b[0] != 'R' || b[1] != 'I' || b[2] != 'F' || b[3] != 'F'
                || b[8] != 'W' || b[9] != 'A' || b[10] != 'V' || b[11] != 'E') return null;
        Info f = new Info();
        f.fileSize = len;
        f.riff = u32l(b, 4) == len - 8L;
        StringBuilder ids = new StringBuilder();
        int pos = 12;
        int guard = 0;
        while (pos + 8 <= len && guard++ < 4096) {
            String name = id(b, pos);
            long size = u32l(b, pos + 4);
            int body = pos + 8;
            long avail = len - body;
            if (size > avail) {
                f.truncated = true;
                size = avail;
            }
            if (ids.length() > 0) ids.append(',');
            ids.append(name);
            if ("fmt".equals(name)) {
                if (f.fmt == null && size >= 16) {
                    f.fmt = Arrays.copyOfRange(b, body, body + (int) size);
                    f.tag = u16(b, body);
                    f.channels = u16(b, body + 2);
                    f.rate = u32(b, body + 4);
                    f.blockAlign = u16(b, body + 12);
                    f.bits = u16(b, body + 14);
                    f.cbSize = size >= 18 ? u16(b, body + 16) : 0;
                }
            } else if ("data".equals(name)) {
                if (f.dataOffset == 0 && f.dataSize == 0) {
                    f.dataOffset = body;
                    f.dataSize = size;
                }
            } else if ("fact".equals(name)) {
                if (!f.hasFact && size >= 4) {
                    f.hasFact = true;
                    f.factSamples = u32l(b, body);
                }
            } else if (size <= EXTRA_LIMIT) {
                f.extra.add(new Chunk(Arrays.copyOfRange(b, pos, pos + 4),
                        Arrays.copyOfRange(b, body, body + (int) size)));
            } else {
                f.oversized = true;
            }
            long next = body + size + (size & 1L);
            if (next <= pos) break;
            pos = (int) Math.min(next, (long) len + 1L);
        }
        f.layout = ids.toString();
        f.tail = pos < len;
        return f;
    }

    static Info inspectFile(File file) {
        byte[] b = readAll(file);
        return b == null ? null : inspect(b, b.length);
    }

    /** True when the file is a complete, decodable WAV. */
    static boolean valid(Info f) {
        if (f == null || f.fmt == null || f.dataSize <= 0 || f.truncated) return false;
        if (f.channels < 1 || f.channels > 8 || f.rate < 8000 || f.rate > 192000) return false;
        if (f.blockAlign < 1) return false;
        switch (f.tag) {
            case TAG_PCM:
                return f.bits == 8 || f.bits == 16 || f.bits == 24 || f.bits == 32;
            case TAG_IEEE:
                return f.bits == 32 || f.bits == 64;
            case TAG_ALAW:
            case TAG_ULAW:
                return f.bits == 8;
            case TAG_IMA_ADPCM:
                return f.bits == 4 && f.blockAlign >= 4 * f.channels + 1;
            case TAG_MS_ADPCM:
                return f.bits == 4 && f.blockAlign >= 7 * f.channels + 1;
            default:
                return false;
        }
    }

    private static int headerBytes(int format, int channels) {
        if (format == TAG_IMA_ADPCM) return 4 * channels;
        if (format == TAG_MS_ADPCM) return 7 * channels;
        return 0;
    }

    static int samplesPerBlock(int format, int channels, int blockAlign) {
        if (format == TAG_IMA_ADPCM) return ((blockAlign - 4 * channels) * 2) / channels + 1;
        if (format == TAG_MS_ADPCM) return ((blockAlign - 7 * channels) * 2) / channels + 2;
        return 0;
    }

    private static int frameBytes(Info t) {
        switch (t.tag) {
            case TAG_PCM:
            case TAG_IEEE:
                return t.channels * ((t.bits + 7) / 8);
            case TAG_ALAW:
            case TAG_ULAW:
                return t.channels;
            default:
                return 0;
        }
    }

    /** Sample frames in a final IMA block that holds only {@code rem} bytes (0 when there is none). */
    private static long tailFrames(long rem, Info t) {
        if (t.tag != TAG_IMA_ADPCM) return 0; // only IMA files end in a short block
        int head = headerBytes(t.tag, t.channels);
        if (rem < head) return 0;
        if (rem == head) return 1; // a block that is nothing but its header sample
        long nibbles = (rem - head) * 2;
        int ch = t.channels;
        long perChannel;
        if (ch == 1) {
            perChannel = nibbles;
        } else {
            // IMA keeps four bytes (eight nibbles) per channel in turn
            long groups = nibbles >> 3, rest = nibbles & 7;
            perChannel = 8 * (groups / ch) + (groups % ch == ch - 1 ? rest : 0);
        }
        return perChannel + 1;
    }

    /** Sample frames held by a data chunk of this size in this format. */
    static long framesOf(long dataSize, Info t) {
        if (t == null) return 0;
        int fb = frameBytes(t);
        if (fb > 0) return dataSize / fb;
        int spb = samplesPerBlock(t.tag, t.channels, t.blockAlign);
        if (spb <= 0 || t.blockAlign <= 0) return 0;
        return (dataSize / t.blockAlign) * spb + tailFrames(dataSize % t.blockAlign, t);
    }

    /** True when {@code b} already has exactly the layout and format of the original {@code tpl}. */
    static boolean canonical(byte[] b, int len, Info tpl) {
        if (tpl == null || !valid(tpl)) return false;
        Info f = inspect(b, len);
        if (f == null || !f.riff || f.fmt == null || f.truncated) return false;
        if (!Arrays.equals(f.fmt, tpl.fmt)) return false;
        if (!tpl.layout.equals(f.layout)) return false;
        if (f.extra.size() != tpl.extra.size()) return false;
        for (int i = 0; i < f.extra.size(); i++) {
            Chunk a = f.extra.get(i), c = tpl.extra.get(i);
            if (!Arrays.equals(a.id, c.id) || !Arrays.equals(a.body, c.body)) return false;
        }
        if (f.tail) return false;
        int spb = samplesPerBlock(tpl.tag, tpl.channels, tpl.blockAlign);
        if (spb > 0) {
            // the originals end in a short block; a block with a header and no data is not one
            long rem = f.dataSize % tpl.blockAlign;
            if (rem != 0 && tailFrames(rem, tpl) <= 0) return false;
        } else {
            int fb = frameBytes(tpl);
            if (fb <= 0 || f.dataSize % fb != 0) return false;
        }
        long frames = framesOf(f.dataSize, tpl);
        if (frames <= 0) return false;
        // the originals pad their last block, so the count may be a few samples short of it
        return !tpl.hasFact || (f.factSamples > 0 && f.factSamples <= frames && frames - f.factSamples <= 7);
    }

    // ------------------------------------------------------------------ decoding

    /**
     * The most samples one file may decode to. A conversion keeps up to three decoded copies
     * alive, so this bounds the memory a single voice line can take on a phone.
     */
    static final long MAX_SAMPLES = 6000000L;
    /** The largest file that is read at all (about 95 s of 44.1 kHz stereo PCM). */
    static final long MAX_FILE_BYTES = 16L << 20;

    /** Returns [channel][frame] samples in -1..1, or null when the file cannot be decoded. */
    static float[][] decode(byte[] b, Info f) {
        if (b == null || !valid(f)) return null;
        int off = (int) f.dataOffset;
        int size = (int) Math.min(f.dataSize, (long) b.length - off);
        if (size <= 0) return null;
        if (framesOf(size, f) * f.channels > MAX_SAMPLES) return null;
        try {
            switch (f.tag) {
                case TAG_PCM:
                    return decodePcm(b, off, size, f.channels, f.bits);
                case TAG_IEEE:
                    return decodeIeee(b, off, size, f.channels, f.bits);
                case TAG_ALAW:
                    return decodeLaw(b, off, size, f.channels, true);
                case TAG_ULAW:
                    return decodeLaw(b, off, size, f.channels, false);
                case TAG_IMA_ADPCM:
                    return decodeIma(b, off, size, f.channels, f.blockAlign);
                case TAG_MS_ADPCM:
                    return decodeMs(b, off, size, f.channels, f.blockAlign);
                default:
                    return null;
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static float[][] decodePcm(byte[] b, int off, int size, int ch, int bits) {
        int bytes = bits / 8;
        int fb = bytes * ch;
        int frames = size / fb;
        if (frames <= 0) return null;
        float[][] out = new float[ch][frames];
        for (int i = 0; i < frames; i++) {
            for (int c = 0; c < ch; c++) {
                int p = off + i * fb + c * bytes;
                float v;
                if (bytes == 1) {
                    v = ((b[p] & 0xFF) - 128) / 128f;
                } else if (bytes == 2) {
                    v = (short) u16(b, p) / 32768f;
                } else if (bytes == 3) {
                    int s = (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | (b[p + 2] << 16);
                    v = s / 8388608f;
                } else {
                    v = u32(b, p) / 2147483648f;
                }
                out[c][i] = v;
            }
        }
        return out;
    }

    private static float[][] decodeIeee(byte[] b, int off, int size, int ch, int bits) {
        int bytes = bits / 8;
        int fb = bytes * ch;
        int frames = size / fb;
        if (frames <= 0) return null;
        float[][] out = new float[ch][frames];
        for (int i = 0; i < frames; i++) {
            for (int c = 0; c < ch; c++) {
                int p = off + i * fb + c * bytes;
                float v;
                if (bytes == 4) {
                    v = Float.intBitsToFloat(u32(b, p));
                } else {
                    long lo = u32l(b, p), hi = u32l(b, p + 4);
                    v = (float) Double.longBitsToDouble((hi << 32) | lo);
                }
                if (v > 1f) v = 1f;
                else if (v < -1f) v = -1f;
                else if (v != v) v = 0f;
                out[c][i] = v;
            }
        }
        return out;
    }

    private static int alaw(int a) {
        a ^= 0x55;
        int t = (a & 0x0F) << 4;
        int seg = (a & 0x70) >> 4;
        if (seg == 0) t += 8;
        else if (seg == 1) t += 0x108;
        else {
            t += 0x108;
            t <<= seg - 1;
        }
        return (a & 0x80) != 0 ? t : -t;
    }

    private static int ulaw(int u) {
        u = ~u & 0xFF;
        int t = ((u & 0x0F) << 3) + 0x84;
        t <<= (u & 0x70) >> 4;
        return (u & 0x80) != 0 ? (0x84 - t) : (t - 0x84);
    }

    private static float[][] decodeLaw(byte[] b, int off, int size, int ch, boolean aLaw) {
        int frames = size / ch;
        if (frames <= 0) return null;
        float[][] out = new float[ch][frames];
        for (int i = 0; i < frames; i++) {
            for (int c = 0; c < ch; c++) {
                int v = b[off + i * ch + c] & 0xFF;
                out[c][i] = (aLaw ? alaw(v) : ulaw(v)) / 32768f;
            }
        }
        return out;
    }

    private static float[][] decodeIma(byte[] b, int off, int size, int ch, int blockAlign) {
        int spb = samplesPerBlock(TAG_IMA_ADPCM, ch, blockAlign);
        int head = 4 * ch;
        if (spb <= 1 || blockAlign <= head) return null;
        int full = size / blockAlign;
        int rem = size % blockAlign;
        long frames = (long) full * spb + tailFrames(rem, imaInfo(ch, blockAlign));
        if (frames <= 0 || frames > Integer.MAX_VALUE - 8) return null;
        float[][] out = new float[ch][(int) frames];
        int[] pred = new int[ch], index = new int[ch];
        int total = full + (rem >= head ? 1 : 0);
        int f0 = 0;
        for (int blk = 0; blk < total; blk++) {
            int base = off + blk * blockAlign;
            int avail = blk < full ? blockAlign : rem;
            int nibbles = Math.max(0, avail - head) * 2;
            int blockFrames = blk < full ? spb : (int) (frames - (long) full * spb);
            for (int c = 0; c < ch; c++) {
                int h = base + 4 * c;
                pred[c] = (short) u16(b, h);
                index[c] = clampIndex(b[h + 2] & 0xFF);
                out[c][f0] = pred[c] / 32768f;
            }
            for (int n = 0; n < nibbles; n++) {
                // four bytes (eight nibbles) for channel 0, then four for channel 1, ...
                int group = n >> 3, within = n & 7;
                int c = group % ch;
                int si = f0 + 1 + (group / ch) * 8 + within;
                if (si >= f0 + blockFrames) continue;
                int bytePos = base + head + (n >> 1);
                int nib = (within & 1) == 0 ? (b[bytePos] & 0x0F) : ((b[bytePos] >> 4) & 0x0F);
                int step = STEP[index[c]];
                int vpdiff = step >> 3;
                if ((nib & 4) != 0) vpdiff += step;
                if ((nib & 2) != 0) vpdiff += step >> 1;
                if ((nib & 1) != 0) vpdiff += step >> 2;
                int p = clamp16(pred[c] + ((nib & 8) != 0 ? -vpdiff : vpdiff));
                pred[c] = p;
                index[c] = clampIndex(index[c] + INDEX[nib]);
                out[c][si] = p / 32768f;
            }
            f0 += blockFrames;
        }
        return out;
    }

    private static Info imaInfo(int ch, int blockAlign) {
        Info t = new Info();
        t.tag = TAG_IMA_ADPCM;
        t.channels = ch;
        t.blockAlign = blockAlign;
        return t;
    }

    private static float[][] decodeMs(byte[] b, int off, int size, int ch, int blockAlign) {
        int spb = samplesPerBlock(TAG_MS_ADPCM, ch, blockAlign);
        int blocks = size / blockAlign;
        if (spb <= 0 || blocks <= 0) return null;
        float[][] out = new float[ch][blocks * spb];
        int nibbles = (blockAlign - 7 * ch) * 2;
        for (int blk = 0; blk < blocks; blk++) {
            int base = off + blk * blockAlign;
            int f0 = blk * spb;
            int[] delta = new int[ch], s1 = new int[ch], s2 = new int[ch], co = new int[ch];
            for (int c = 0; c < ch; c++) {
                int h = base + 7 * c;
                int p = b[h] & 0xFF;
                co[c] = p > 6 ? 6 : p;
                delta[c] = (short) u16(b, h + 1);
                s1[c] = (short) u16(b, h + 3);
                s2[c] = (short) u16(b, h + 5);
                out[c][f0] = s2[c] / 32768f;
                out[c][f0 + 1] = s1[c] / 32768f;
            }
            for (int n = 0; n < nibbles; n++) {
                int bytePos = base + 7 * ch + (n >> 1);
                int nib = (n & 1) == 0 ? ((b[bytePos] >> 4) & 0x0F) : (b[bytePos] & 0x0F);
                int c = n % ch;
                int step = delta[c];
                int vpdiff = step >> 3;
                if ((nib & 4) != 0) vpdiff += step;
                if ((nib & 2) != 0) vpdiff += step >> 1;
                if ((nib & 1) != 0) vpdiff += step >> 2;
                if ((nib & 8) != 0) vpdiff = -vpdiff;
                int predicted = (MS_COEF[co[c]][0] * s1[c] + MS_COEF[co[c]][1] * s2[c]) >> 8;
                int p = clamp16(predicted + vpdiff);
                out[c][f0 + 2 + n / ch] = p / 32768f;
                s2[c] = s1[c];
                s1[c] = p;
                int d = (MS_ADAPT[nib & 7] * step) >> 8;
                delta[c] = d < 16 ? 16 : d;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ encoding

    private static int clamp16(int v) {
        return v > 32767 ? 32767 : v < -32768 ? -32768 : v;
    }

    private static int clampIndex(int v) {
        return v < 0 ? 0 : v > 88 ? 88 : v;
    }

    private static int quant(float v) {
        if (v != v) return 0;
        return clamp16((int) Math.round(v * 32767f));
    }

    /** Writes {@code pcm} in the format of {@code tpl} with the original chunk layout. */
    static byte[] encode(float[][] pcm, Info tpl) {
        if (pcm == null || tpl == null || !valid(tpl) || tpl.oversized) return null;
        int ch = tpl.channels;
        int frames = pcm[0].length;
        if (frames <= 0 || pcm.length < ch) return null;
        byte[] data;
        if (tpl.tag == TAG_PCM) {
            data = encodePcm(pcm, tpl, frames);
        } else if (tpl.tag == TAG_IMA_ADPCM) {
            data = encodeIma(pcm, tpl, frames);
        } else if (tpl.tag == TAG_MS_ADPCM) {
            data = encodeMs(pcm, tpl, frames);
        } else if (tpl.tag == TAG_ALAW || tpl.tag == TAG_ULAW) {
            data = encodeLaw(pcm, tpl, frames);
        } else {
            return null;
        }
        if (data == null) return null;
        long total = tpl.tag == TAG_MS_ADPCM ? framesOf(data.length, tpl) : frames;
        String[] order = tpl.layout.split(",");
        int size = 12;
        for (String id : order) {
            if ("fmt".equals(id)) size += 8 + tpl.fmt.length;
            else if ("data".equals(id)) size += 8 + data.length + (data.length & 1);
            else if ("fact".equals(id)) size += 12;
        }
        for (Chunk c : tpl.extra) size += 8 + c.body.length + (c.body.length & 1);
        byte[] out = new byte[size];
        tag(out, 0, "RIFF");
        p32(out, 4, size - 8);
        tag(out, 8, "WAVE");
        int o = 12;
        int extraIndex = 0;
        for (String id : order) {
            if ("fmt".equals(id)) {
                tag(out, o, "fmt ");
                p32(out, o + 4, tpl.fmt.length);
                System.arraycopy(tpl.fmt, 0, out, o + 8, tpl.fmt.length);
                o += 8 + tpl.fmt.length;
            } else if ("data".equals(id)) {
                tag(out, o, "data");
                p32(out, o + 4, data.length);
                System.arraycopy(data, 0, out, o + 8, data.length);
                o += 8 + data.length;
                if ((data.length & 1) != 0) o++;
            } else if ("fact".equals(id)) {
                tag(out, o, "fact");
                p32(out, o + 4, 4);
                p32(out, o + 8, (int) total);
                o += 12;
            } else if (extraIndex < tpl.extra.size()) {
                Chunk c = tpl.extra.get(extraIndex++);
                System.arraycopy(c.id, 0, out, o, 4);
                p32(out, o + 4, c.body.length);
                System.arraycopy(c.body, 0, out, o + 8, c.body.length);
                o += 8 + c.body.length;
                if ((c.body.length & 1) != 0) o++;
            }
        }
        return o == size ? out : null;
    }

    private static byte[] encodePcm(float[][] pcm, Info t, int frames) {
        int ch = t.channels, bytes = t.bits / 8;
        byte[] out = new byte[frames * ch * bytes];
        int o = 0;
        for (int i = 0; i < frames; i++) {
            for (int c = 0; c < ch; c++) {
                float v = pcm[c][i];
                if (v != v) v = 0f;
                if (bytes == 1) {
                    int s = (int) Math.round(v * 127f) + 128;
                    out[o++] = (byte) (s < 0 ? 0 : s > 255 ? 255 : s);
                } else if (bytes == 2) {
                    p16(out, o, quant(v));
                    o += 2;
                } else if (bytes == 3) {
                    int s = (int) Math.round(v * 8388607f);
                    if (s > 8388607) s = 8388607;
                    else if (s < -8388608) s = -8388608;
                    out[o++] = (byte) s;
                    out[o++] = (byte) (s >> 8);
                    out[o++] = (byte) (s >> 16);
                } else {
                    long s = (long) Math.round((double) v * 2147483647.0);
                    if (s > 2147483647L) s = 2147483647L;
                    else if (s < -2147483648L) s = -2147483648L;
                    p32(out, o, (int) s);
                    o += 4;
                }
            }
        }
        return out;
    }

    private static final int[] SEG_AEND = {0x1F, 0x3F, 0x7F, 0xFF, 0x1FF, 0x3FF, 0x7FF};
    private static final int[] SEG_UEND = {0x3F, 0x7F, 0xFF, 0x1FF, 0x3FF, 0x7FF, 0xFFF, 0x1FFF};

    private static int search(int val, int[] table) {
        for (int i = 0; i < table.length; i++) {
            if (val <= table[i]) return i;
        }
        return table.length;
    }

    /** ITU-T G.711 A-law, 16-bit linear in, 8-bit out. */
    private static int encodeAlaw(int pcm) {
        int v = pcm >> 3;
        int mask;
        if (v >= 0) {
            mask = 0xD5;
        } else {
            mask = 0x55;
            v = -v - 1;
        }
        int seg = search(v, SEG_AEND);
        if (seg >= 8) return (0x7F ^ mask) & 0xFF;
        int aval = seg << 4;
        if (seg < 2) aval |= (v >> 1) & 0x0F;
        else aval |= (v >> seg) & 0x0F;
        return (aval ^ mask) & 0xFF;
    }

    /** ITU-T G.711 mu-law, 16-bit linear in, 8-bit out. */
    private static int encodeUlaw(int pcm) {
        int v = pcm >> 2;
        int mask;
        if (v < 0) {
            v = -v;
            mask = 0x7F;
        } else {
            mask = 0xFF;
        }
        if (v > 8159) v = 8159;
        v += 0x84 >> 2;
        int seg = search(v, SEG_UEND);
        if (seg >= 8) return (0x7F ^ mask) & 0xFF;
        int uval = (seg << 4) | ((v >> (seg + 1)) & 0x0F);
        return (uval ^ mask) & 0xFF;
    }

    private static byte[] encodeLaw(float[][] pcm, Info t, int frames) {
        int ch = t.channels;
        byte[] out = new byte[frames * ch];
        int o = 0;
        boolean aLaw = t.tag == TAG_ALAW;
        for (int i = 0; i < frames; i++) {
            for (int c = 0; c < ch; c++) {
                int s = quant(pcm[c][i]);
                out[o++] = (byte) (aLaw ? encodeAlaw(s) : encodeUlaw(s));
            }
        }
        return out;
    }

    private static byte[] encodeIma(float[][] pcm, Info t, int frames) {
        int ch = t.channels, blockAlign = t.blockAlign;
        int spb = samplesPerBlock(TAG_IMA_ADPCM, ch, blockAlign);
        int head = 4 * ch;
        if (spb <= 1 || blockAlign <= head) return null;
        int full = frames / spb;
        int last = frames - full * spb;
        int lastBytes = blockAlign;
        if (last > 0) {
            // the originals end in a short block: the remaining samples, padded to four bytes
            int data = (last - 1) * ch;
            data = (data + 1) / 2;
            lastBytes = head + ((data + 3) / 4) * 4;
        }
        byte[] out = new byte[full * blockAlign + (last > 0 ? lastBytes : 0)];
        int[] pred = new int[ch], index = new int[ch];
        int blocks = full + (last > 0 ? 1 : 0);
        for (int blk = 0; blk < blocks; blk++) {
            int base = blk * blockAlign;
            int i0 = blk * spb;
            int avail = blk < full ? blockAlign : lastBytes;
            int nibbles = (avail - head) * 2;
            for (int c = 0; c < ch; c++) {
                int s = i0 < frames ? quant(pcm[c][i0]) : 0;
                pred[c] = s;
                index[c] = 0;
                p16(out, base + 4 * c, s);
                out[base + 4 * c + 2] = 0;
                out[base + 4 * c + 3] = 0;
            }
            for (int n = 0; n < nibbles; n++) {
                int group = n >> 3, within = n & 7;
                int c = group % ch;
                int si = i0 + 1 + (group / ch) * 8 + within;
                int target = si < frames ? quant(pcm[c][si]) : pred[c];
                int step = STEP[index[c]];
                int diff = target - pred[c];
                int nb = 0;
                if (diff < 0) {
                    nb = 8;
                    diff = -diff;
                }
                int vpdiff = step >> 3;
                if (diff >= step) {
                    vpdiff += step;
                    nb |= 4;
                    diff -= step;
                }
                if (diff >= step >> 1) {
                    vpdiff += step >> 1;
                    nb |= 2;
                    diff -= step >> 1;
                }
                if (diff >= step >> 2) {
                    vpdiff += step >> 2;
                    nb |= 1;
                }
                pred[c] = clamp16((nb & 8) != 0 ? pred[c] - vpdiff : pred[c] + vpdiff);
                index[c] = clampIndex(index[c] + INDEX[nb]);
                int bytePos = base + head + (n >> 1);
                if ((within & 1) == 0) out[bytePos] = (byte) nb;
                else out[bytePos] |= (byte) (nb << 4);
            }
        }
        return out;
    }

    private static final int[] MS_DELTA = {16, 32, 64, 128, 256, 512, 1024, 2048};

    private static byte[] encodeMs(float[][] pcm, Info t, int frames) {
        int ch = t.channels, blockAlign = t.blockAlign;
        int spb = samplesPerBlock(TAG_MS_ADPCM, ch, blockAlign);
        if (spb <= 2) return null;
        int blocks = (frames + spb - 1) / spb;
        byte[] out = new byte[blocks * blockAlign];
        int nibbles = (blockAlign - 7 * ch) * 2;
        byte[] trial = new byte[blockAlign - 7 * ch];
        int[] delta = new int[ch], s1 = new int[ch], s2 = new int[ch];
        int[] first = new int[ch], second = new int[ch];
        for (int blk = 0; blk < blocks; blk++) {
            int base = blk * blockAlign;
            int i0 = blk * spb;
            for (int c = 0; c < ch; c++) {
                first[c] = i0 < frames ? quant(pcm[c][i0]) : 0;
                second[c] = i0 + 1 < frames ? quant(pcm[c][i0 + 1]) : first[c];
            }
            // The decoder reads any predictor and starting step, so try them all per block.
            int bestCo = 0, bestDelta = MS_DELTA[0];
            long bestErr = Long.MAX_VALUE;
            byte[] bestBytes = null;
            for (int k = 0; k < MS_COEF.length; k++) {
                for (int d0 : MS_DELTA) {
                    java.util.Arrays.fill(trial, (byte) 0);
                    for (int c = 0; c < ch; c++) {
                        delta[c] = d0;
                        s1[c] = second[c];
                        s2[c] = first[c];
                    }
                    long err = 0;
                    for (int n = 0; n < nibbles; n++) {
                        int c = n % ch;
                        int si = i0 + 2 + n / ch;
                        int predicted = (MS_COEF[k][0] * s1[c] + MS_COEF[k][1] * s2[c]) >> 8;
                        int target = si < frames ? quant(pcm[c][si]) : predicted;
                        int step = delta[c];
                        int diff = target - predicted;
                        int nb = 0;
                        if (diff < 0) {
                            nb = 8;
                            diff = -diff;
                        }
                        int vpdiff = step >> 3;
                        if (diff >= step) {
                            vpdiff += step;
                            nb |= 4;
                            diff -= step;
                        }
                        if (diff >= step >> 1) {
                            vpdiff += step >> 1;
                            nb |= 2;
                            diff -= step >> 1;
                        }
                        if (diff >= step >> 2) {
                            vpdiff += step >> 2;
                            nb |= 1;
                        }
                        int p = clamp16((nb & 8) != 0 ? predicted - vpdiff : predicted + vpdiff);
                        s2[c] = s1[c];
                        s1[c] = p;
                        int d = (MS_ADAPT[nb & 7] * step) >> 8;
                        delta[c] = d < 16 ? 16 : d;
                        long e = target - p;
                        err += e * e;
                        int bytePos = n >> 1;
                        if ((n & 1) == 0) trial[bytePos] = (byte) (nb << 4);
                        else trial[bytePos] |= (byte) nb;
                    }
                    if (err < bestErr) {
                        bestErr = err;
                        bestCo = k;
                        bestDelta = d0;
                        bestBytes = trial.clone();
                    }
                }
            }
            for (int c = 0; c < ch; c++) {
                out[base + 7 * c] = (byte) bestCo;
                p16(out, base + 7 * c + 1, bestDelta);
                p16(out, base + 7 * c + 3, second[c]);
                p16(out, base + 7 * c + 5, first[c]);
            }
            System.arraycopy(bestBytes, 0, out, base + 7 * ch, bestBytes.length);
        }
        return out;
    }

    // ------------------------------------------------------------------ conversion

    private static float[][] mix(float[][] pcm, int ch) {
        if (pcm.length == ch) return pcm;
        int frames = pcm[0].length;
        float[][] out = new float[ch][frames];
        if (pcm.length > ch) {
            for (int c = 0; c < ch; c++) {
                int n = 0;
                for (int k = c; k < pcm.length; k += ch) n++;
                for (int i = 0; i < frames; i++) {
                    float s = 0f;
                    for (int k = c; k < pcm.length; k += ch) s += pcm[k][i];
                    out[c][i] = s / n;
                }
            }
        } else {
            for (int c = 0; c < ch; c++) out[c] = pcm[c % pcm.length];
        }
        return out;
    }

    private static float[][] resample(float[][] in, int from, int to) {
        if (from == to) return in;
        int ch = in.length, n = in[0].length;
        int outLen = Math.max(1, (int) Math.round((double) n * to / from));
        float[][] src = in;
        int w = from > to ? Math.max(1, (int) Math.round((double) from / to)) : 1;
        if (w > 1) {
            // a short box filter keeps the aliasing down when the rate is halved
            src = new float[ch][n];
            int left = (w - 1) / 2;
            for (int c = 0; c < ch; c++) {
                for (int i = 0; i < n; i++) {
                    float s = 0f;
                    for (int k = i - left; k < i - left + w; k++) {
                        s += in[c][k < 0 ? 0 : k >= n ? n - 1 : k];
                    }
                    src[c][i] = s / w;
                }
            }
        }
        float[][] out = new float[ch][outLen];
        for (int i = 0; i < outLen; i++) {
            double p = outLen > 1 ? (double) i * (n - 1) / (outLen - 1) : 0.0;
            int i0 = (int) Math.floor(p);
            if (i0 > n - 1) i0 = n - 1;
            int i1 = Math.min(n - 1, i0 + 1);
            float t = (float) (p - i0);
            for (int c = 0; c < ch; c++) out[c][i] = src[c][i0] * (1f - t) + src[c][i1] * t;
        }
        return out;
    }

    private static boolean similar(float[][] a, float[][] b) {
        if (a == null || b == null || a.length != b.length) return false;
        int n = Math.min(a[0].length, b[0].length);
        if (n <= 0) return false;
        if (Math.abs(a[0].length - b[0].length) > 8192) return false;
        double se = 0, ss = 0;
        for (int c = 0; c < a.length; c++) {
            for (int i = 0; i < n; i++) {
                double d = a[c][i] - b[c][i];
                se += d * d;
                ss += (double) a[c][i] * a[c][i];
            }
        }
        if (ss < 1e-9) return se < 1e-3;
        return Math.sqrt(se / n) < 0.35 * Math.sqrt(ss / n);
    }

    /**
     * Converts {@code src} into the exact format and layout of the original {@code tpl}.
     * Returns null when the file cannot be read, is unusable, or the result fails its own check.
     */
    static byte[] normalize(byte[] src, Info tpl) {
        if (src == null || tpl == null || !valid(tpl)) return null;
        Info f = inspect(src, src.length);
        if (f == null || f.fmt == null) return null;
        if (f.truncated) {
            // keep what is there: a cut-off file is still a usable voice line once rebuilt
            long avail = src.length - f.dataOffset;
            if (avail <= 0) return null;
            f.truncated = false;
            f.dataSize = Math.min(f.dataSize, avail);
        }
        if (!valid(f)) return null;
        if ((f.tag == TAG_IMA_ADPCM || f.tag == TAG_MS_ADPCM) && f.fmt.length >= 20
                && u16(f.fmt, 18) != samplesPerBlock(f.tag, f.channels, f.blockAlign)) {
            return null; // the header contradicts itself: the engine cannot be trusted with it
        }
        float[][] pcm = decode(src, f);
        if (pcm == null || pcm[0].length <= 0) return null;
        float[][] mixed = mix(pcm, tpl.channels);
        float[][] res = resample(mixed, f.rate, tpl.rate);
        int frames = res[0].length;
        if (frames < tpl.rate / 20) return null; // shorter than 50 ms: not a voice line
        double tplSeconds = (double) framesOf(tpl.dataSize, tpl) / tpl.rate;
        double maxSeconds = Math.min(180.0, Math.max(30.0, tplSeconds * 4.0 + 5.0));
        int maxFrames = (int) (maxSeconds * tpl.rate);
        if (frames > maxFrames) {
            int fade = Math.min(frames - maxFrames, tpl.rate / 50);
            float[][] cut = new float[res.length][maxFrames];
            for (int c = 0; c < res.length; c++) {
                System.arraycopy(res[c], 0, cut[c], 0, maxFrames);
                for (int i = 0; i < fade; i++) {
                    cut[c][maxFrames - 1 - i] *= (float) i / fade;
                }
            }
            res = cut;
        }
        byte[] out = encode(res, tpl);
        if (out == null) return null;
        if (!canonical(out, out.length, tpl)) return null;
        Info check = inspect(out, out.length);
        float[][] back = check == null ? null : decode(out, check);
        if (!similar(res, back)) return null;
        return out;
    }

    // ------------------------------------------------------------------ file helpers

    static byte[] readAll(File file) {
        if (file == null) return null;
        RandomAccessFile in = null;
        try {
            in = new RandomAccessFile(file, "r");
            long len = in.length();
            if (len <= 0 || len > MAX_FILE_BYTES) return null;
            byte[] b = new byte[(int) len];
            in.readFully(b);
            return b;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static final String TMP_TAG = Long.toHexString(System.nanoTime() ^ (System.identityHashCode(Wav.class) * 31L));

    /**
     * Replaces the file in one step so the engine never sees a half written voice line. The
     * temporary name is unique to this process, so the launcher's pass and the game's pass can
     * run at the same time. If the file cannot be replaced in one step it is left untouched.
     */
    static boolean writeAtomic(File file, byte[] data) {
        if (file == null || data == null) return false;
        File tmp = new File(file.getParentFile(), file.getName() + "." + TMP_TAG + ".sgtmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(data);
            out.flush();
            out.getFD().sync();
            out.close();
            out = null;
            if (tmp.renameTo(file)) return true;
        } catch (Throwable t) {
            // fall through: the file itself is not touched
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
        }
        tmp.delete();
        return false;
    }
}
