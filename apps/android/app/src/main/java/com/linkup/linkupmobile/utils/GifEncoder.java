package com.linkup.linkupmobile.utils;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * Мінімальний кодер анімованого GIF89a (чиста Java, без Android): одна спільна палітра на всю анімацію
 * (NeuQuant, Anthony Dekker), LZW-стиснення як у класичному GIF-кодері. Потрібен, щоб зменшити великий
 * GIF перед завантаженням (сховище приймає GIF до 5 МБ).
 *
 * Порядок: train(...) для зразків пікселів кількох кадрів → start(w, h) → addFrame(...) для кожного кадру → finish().
 */
public final class GifEncoder {

    private final ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
    private byte[] palette;          // 256 * 3, RGB
    private boolean transparent;     // індекс 255 — прозорий
    private final short[] cache = new short[1 << 15];
    private int w, h;

    // Палітра

    /** Навчити палітру на зразках пікселів (ARGB). withAlpha — чи є прозорі пікселі. */
    public void train(int[] samples, int count, boolean withAlpha) {
        transparent = withAlpha;
        int n = withAlpha ? 255 : 256;
        byte[] rgb = new byte[Math.max(count, 1) * 3];
        int k = 0;
        for (int i = 0; i < count; i++) {
            int c = samples[i];
            rgb[k++] = (byte) (c >> 16);
            rgb[k++] = (byte) (c >> 8);
            rgb[k++] = (byte) c;
        }
        NeuQuant nq = new NeuQuant(rgb, k, 10, n);
        int[][] net = nq.process();
        palette = new byte[256 * 3];
        for (int i = 0; i < n; i++) {
            palette[i * 3] = (byte) net[i][0];
            palette[i * 3 + 1] = (byte) net[i][1];
            palette[i * 3 + 2] = (byte) net[i][2];
        }
    }

    private int index(int argb) {
        if (transparent && (argb >>> 24) < 0x80) return 255;
        int r = (argb >> 16) & 0xff, g = (argb >> 8) & 0xff, b = argb & 0xff;
        int key = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
        int hit = cache[key];
        if (hit != 0) return hit - 1;
        int n = transparent ? 255 : 256, best = 0, bestD = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            int dr = (palette[i * 3] & 0xff) - r, dg = (palette[i * 3 + 1] & 0xff) - g, db = (palette[i * 3 + 2] & 0xff) - b;
            int d = dr * dr * 2 + dg * dg * 4 + db * db * 3;
            if (d < bestD) { bestD = d; best = i; }
        }
        cache[key] = (short) (best + 1);
        return best;
    }

    // Файл

    public void start(int width, int height) {
        w = width;
        h = height;
        writeAscii("GIF89a");
        short16(w);
        short16(h);
        out.write(0x80 | 0x70 | 7); // глобальна палітра на 256 кольорів
        out.write(0);
        out.write(0);
        out.write(palette, 0, palette.length);
        // нескінченний повтор
        out.write(0x21); out.write(0xff); out.write(11);
        writeAscii("NETSCAPE2.0");
        out.write(3); out.write(1); short16(0); out.write(0);
    }

    /** Кадр повного розміру (ARGB, w*h), затримка в мілісекундах. */
    public void addFrame(int[] argb, int delayMs) {
        out.write(0x21); out.write(0xf9); out.write(4);
        int disposal = transparent ? 2 : 1;
        out.write((disposal << 2) | (transparent ? 1 : 0));
        short16(Math.max(2, Math.round(delayMs / 10f)));
        out.write(transparent ? 255 : 0);
        out.write(0);
        out.write(0x2c);
        short16(0); short16(0); short16(w); short16(h);
        out.write(0); // без локальної палітри, без черезрядковості
        byte[] idx = new byte[w * h];
        for (int i = 0; i < idx.length; i++) idx[i] = (byte) index(argb[i]);
        lzw(idx);
    }

    public byte[] finish() {
        out.write(0x3b);
        return out.toByteArray();
    }

    public int size() { return out.size(); }

    private void short16(int v) { out.write(v & 0xff); out.write((v >> 8) & 0xff); }

    private void writeAscii(String s) { for (int i = 0; i < s.length(); i++) out.write((byte) s.charAt(i)); }

    // LZW

    private static final int BITS = 12, HSIZE = 5003, MAXMAX = 1 << BITS;
    private final int[] htab = new int[HSIZE], codetab = new int[HSIZE];
    private int nBits, maxcode, freeEnt, clearCode, eofCode, curAccum, curBits;
    private boolean clearFlg;
    private final byte[] block = new byte[256];
    private int blockLen;

    private void lzw(byte[] px) {
        int initBits = 9;
        out.write(8);
        nBits = initBits;
        maxcode = (1 << nBits) - 1;
        clearCode = 1 << 8;
        eofCode = clearCode + 1;
        freeEnt = clearCode + 2;
        clearFlg = false;
        curAccum = 0;
        curBits = 0;
        blockLen = 0;
        Arrays.fill(htab, -1);
        output(clearCode);
        int ent = px.length > 0 ? px[0] & 0xff : 0;
        int hshift = 0;
        for (int f = HSIZE; f < 65536; f *= 2) ++hshift;
        hshift = 8 - hshift;
        outer:
        for (int p = 1; p < px.length; p++) {
            int c = px[p] & 0xff;
            int fcode = (c << BITS) + ent;
            int i = (c << hshift) ^ ent;
            if (htab[i] == fcode) { ent = codetab[i]; continue; }
            if (htab[i] >= 0) {
                int disp = i == 0 ? 1 : HSIZE - i;
                do {
                    if ((i -= disp) < 0) i += HSIZE;
                    if (htab[i] == fcode) { ent = codetab[i]; continue outer; }
                } while (htab[i] >= 0);
            }
            output(ent);
            ent = c;
            if (freeEnt < MAXMAX) {
                codetab[i] = freeEnt++;
                htab[i] = fcode;
            } else {
                Arrays.fill(htab, -1);
                freeEnt = clearCode + 2;
                clearFlg = true;
                output(clearCode);
            }
        }
        output(ent);
        output(eofCode);
        flushBlock();
        out.write(0);
    }

    private void output(int code) {
        curAccum &= (1 << curBits) - 1;
        curAccum = curBits > 0 ? curAccum | (code << curBits) : code;
        curBits += nBits;
        while (curBits >= 8) {
            put(curAccum & 0xff);
            curAccum >>= 8;
            curBits -= 8;
        }
        if (freeEnt > maxcode || clearFlg) {
            if (clearFlg) {
                nBits = 9;
                maxcode = (1 << nBits) - 1;
                clearFlg = false;
            } else {
                ++nBits;
                maxcode = nBits == BITS ? MAXMAX : (1 << nBits) - 1;
            }
        }
        if (code == eofCode) {
            while (curBits > 0) {
                put(curAccum & 0xff);
                curAccum >>= 8;
                curBits -= 8;
            }
        }
    }

    private void put(int b) {
        block[blockLen++] = (byte) b;
        if (blockLen >= 254) flushBlock();
    }

    private void flushBlock() {
        if (blockLen > 0) {
            out.write(blockLen);
            out.write(block, 0, blockLen);
            blockLen = 0;
        }
    }

    // NeuQuant (Anthony Dekker, 1994)

    private static final class NeuQuant {
        static final int NCYCLES = 100, NETBIASSHIFT = 4, INTBIASSHIFT = 16, INTBIAS = 1 << INTBIASSHIFT,
                GAMMASHIFT = 10, BETASHIFT = 10, BETA = INTBIAS >> BETASHIFT, BETAGAMMA = INTBIAS << (GAMMASHIFT - BETASHIFT),
                RADIUSBIASSHIFT = 6, RADIUSBIAS = 1 << RADIUSBIASSHIFT, RADIUSDEC = 30,
                ALPHABIASSHIFT = 10, INITALPHA = 1 << ALPHABIASSHIFT, RADBIASSHIFT = 8, RADBIAS = 1 << RADBIASSHIFT,
                ALPHARADBSHIFT = ALPHABIASSHIFT + RADBIASSHIFT, ALPHARADBIAS = 1 << ALPHARADBSHIFT,
                PRIME1 = 499, PRIME2 = 491, PRIME3 = 487, PRIME4 = 503, MINPICTUREBYTES = 3 * PRIME4;

        final int netsize, initrad, initradius;
        final byte[] pic;
        final int len;
        int samplefac;
        final int[][] network;
        final int[] bias, freq, radpower;

        NeuQuant(byte[] pic, int len, int sample, int netsize) {
            this.pic = pic;
            this.len = len;
            this.samplefac = sample;
            this.netsize = netsize;
            initrad = netsize >> 3;
            initradius = initrad * RADIUSBIAS;
            network = new int[netsize][3];
            bias = new int[netsize];
            freq = new int[netsize];
            radpower = new int[initrad];
            for (int i = 0; i < netsize; i++) {
                int v = (i << (NETBIASSHIFT + 8)) / netsize;
                network[i][0] = network[i][1] = network[i][2] = v;
                freq[i] = INTBIAS / netsize;
            }
        }

        int[][] process() {
            if (len >= 3) learn();
            for (int[] n : network)
                for (int j = 0; j < 3; j++) n[j] = Math.max(0, Math.min(255, n[j] >> NETBIASSHIFT));
            return network;
        }

        void learn() {
            if (len < MINPICTUREBYTES) samplefac = 1;
            int alphadec = 30 + ((samplefac - 1) / 3);
            int samplepixels = len / (3 * samplefac);
            int delta = Math.max(1, samplepixels / NCYCLES);
            int alpha = INITALPHA, radius = initradius;
            int rad = radius >> RADIUSBIASSHIFT;
            if (rad <= 1) rad = 0;
            for (int i = 0; i < rad; i++) radpower[i] = alpha * (((rad * rad - i * i) * RADBIAS) / (rad * rad));
            int step;
            if (len < MINPICTUREBYTES) step = 3;
            else if (len % PRIME1 != 0) step = 3 * PRIME1;
            else if (len % PRIME2 != 0) step = 3 * PRIME2;
            else if (len % PRIME3 != 0) step = 3 * PRIME3;
            else step = 3 * PRIME4;
            int pix = 0;
            for (int i = 0; i < samplepixels; ) {
                int r = (pic[pix] & 0xff) << NETBIASSHIFT, g = (pic[pix + 1] & 0xff) << NETBIASSHIFT, b = (pic[pix + 2] & 0xff) << NETBIASSHIFT;
                int j = contest(r, g, b);
                alterSingle(alpha, j, r, g, b);
                if (rad != 0) alterNeigh(rad, j, r, g, b);
                pix += step;
                if (pix >= len) pix -= len;
                i++;
                if (i % delta == 0) {
                    alpha -= alpha / alphadec;
                    radius -= radius / RADIUSDEC;
                    rad = radius >> RADIUSBIASSHIFT;
                    if (rad <= 1) rad = 0;
                    for (int k = 0; k < rad; k++) radpower[k] = alpha * (((rad * rad - k * k) * RADBIAS) / (rad * rad));
                }
            }
        }

        void alterSingle(int alpha, int i, int r, int g, int b) {
            int[] n = network[i];
            n[0] -= (alpha * (n[0] - r)) / INITALPHA;
            n[1] -= (alpha * (n[1] - g)) / INITALPHA;
            n[2] -= (alpha * (n[2] - b)) / INITALPHA;
        }

        void alterNeigh(int rad, int i, int r, int g, int b) {
            int lo = Math.max(i - rad, -1), hi = Math.min(i + rad, netsize);
            int j = i + 1, k = i - 1, m = 1;
            while (j < hi || k > lo) {
                int a = radpower[m++];
                if (j < hi) {
                    int[] p = network[j++];
                    p[0] -= (a * (p[0] - r)) / ALPHARADBIAS;
                    p[1] -= (a * (p[1] - g)) / ALPHARADBIAS;
                    p[2] -= (a * (p[2] - b)) / ALPHARADBIAS;
                }
                if (k > lo) {
                    int[] p = network[k--];
                    p[0] -= (a * (p[0] - r)) / ALPHARADBIAS;
                    p[1] -= (a * (p[1] - g)) / ALPHARADBIAS;
                    p[2] -= (a * (p[2] - b)) / ALPHARADBIAS;
                }
            }
        }

        int contest(int r, int g, int b) {
            int bestd = Integer.MAX_VALUE, bestbiasd = bestd, bestpos = -1, bestbiaspos = -1;
            for (int i = 0; i < netsize; i++) {
                int[] n = network[i];
                int dist = Math.abs(n[0] - r) + Math.abs(n[1] - g) + Math.abs(n[2] - b);
                if (dist < bestd) { bestd = dist; bestpos = i; }
                int biasdist = dist - (bias[i] >> (INTBIASSHIFT - NETBIASSHIFT));
                if (biasdist < bestbiasd) { bestbiasd = biasdist; bestbiaspos = i; }
                int betafreq = freq[i] >> BETASHIFT;
                freq[i] -= betafreq;
                bias[i] += betafreq << GAMMASHIFT;
            }
            freq[bestpos] += BETA;
            bias[bestpos] -= BETAGAMMA;
            return bestbiaspos;
        }
    }
}
