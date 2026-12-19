package com.bainamigo.qrreader;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The decoding brain of QR Reader, free of Android classes so
 * it can be tested on a plain JVM.
 *
 * Why it exists: stock ZXing reads dark-on-light codes only.
 * Real-world codes are often styled - light dots on a dark
 * panel (inverted), round dots, circular finder eyes, a logo
 * or wear in the middle. The decoder therefore tries, in
 * order of cost:
 *
 *   1. normal polarity, then inverted polarity
 *   2. a second binarizer (global histogram) for each
 *   3. a softly blurred copy, which fuses round dots into
 *      solid modules and makes circular eyes read as squares
 *   4. other scales and other regions of the picture, for a
 *      code that is small inside a big photo
 *
 * decodeFrame() is the light path for live camera frames.
 * decodeImage() is the thorough path for a picked image file.
 */
public final class QrDecoder {

    private QrDecoder() {}

    private static Map<DecodeHintType, Object> hints() {
        Map<DecodeHintType, Object> h =
                new EnumMap<>(DecodeHintType.class);
        h.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        return h;
    }

    // ---------- live camera frames: fast, both polarities ----------

    /**
     * @param y luminance plane, width*height bytes, no row padding
     */
    public static Result decodeFrame(byte[] y, int w, int h,
            MultiFormatReader reader) {
        LuminanceSource src =
                new PlanarYUVLuminanceSource(y, w, h, 0, 0, w, h, false);
        Result r = tryBoth(src, reader, false);
        if (r != null) return r;
        // Dots on a camera frame are often soft: one blurred try.
        byte[] soft = boxBlur(y, w, h, Math.max(1, Math.min(w, h) / 360));
        src = new PlanarYUVLuminanceSource(soft, w, h, 0, 0, w, h, false);
        return tryBoth(src, reader, false);
    }

    // ---------- picked image file: thorough ----------

    /**
     * @param argb pixels as Bitmap.getPixels() gives them
     */
    public static Result decodeImage(int[] argb, int w, int h) {
        byte[] lum = new byte[w * h];
        for (int i = 0; i < lum.length; i++) {
            int p = argb[i];
            lum[i] = (byte) ((((p >> 16) & 255) * 30
                    + ((p >> 8) & 255) * 59
                    + (p & 255) * 11) / 100);
        }
        return decodeLuma(lum, w, h);
    }

    public static Result decodeLuma(byte[] lum, int w, int h) {
        MultiFormatReader reader = new MultiFormatReader();
        reader.setHints(hints());

        // Region list: whole picture first, then parts of it.
        List<int[]> regions = new ArrayList<>();
        regions.add(new int[]{0, 0, w, h});
        regions.add(new int[]{w / 5, h / 5, w * 3 / 5, h * 3 / 5});
        regions.add(new int[]{0, 0, w * 3 / 5, h});
        regions.add(new int[]{w * 2 / 5, 0, w * 3 / 5, h});
        regions.add(new int[]{0, 0, w, h * 3 / 5});
        regions.add(new int[]{0, h * 2 / 5, w, h * 3 / 5});

        int[] targets = {1400, 900, 600};   // longest side, pixels

        for (int[] rg : regions) {
            byte[] sub = crop(lum, w, rg[0], rg[1], rg[2], rg[3]);
            for (int target : targets) {
                int longest = Math.max(rg[2], rg[3]);
                int nw = rg[2], nh = rg[3];
                byte[] pix = sub;
                if (longest > target) {
                    double f = (double) target / longest;
                    nw = Math.max(32, (int) (rg[2] * f));
                    nh = Math.max(32, (int) (rg[3] * f));
                    pix = scaleDown(sub, rg[2], rg[3], nw, nh);
                } else if (target != targets[0]) {
                    continue;   // no point repeating a size
                }
                // sharp, then progressively softer
                int base = Math.max(1, Math.max(nw, nh) / 300);
                int[] blurs = {0, base, base * 2, base * 3};
                for (int br : blurs) {
                    byte[] use = br == 0 ? pix : boxBlur(pix, nw, nh, br);
                    LuminanceSource s = new PlanarYUVLuminanceSource(
                            use, nw, nh, 0, 0, nw, nh, false);
                    Result r = tryBoth(s, reader, true);
                    if (r != null) return r;
                }
            }
        }
        return null;
    }

    // ---------- one source: both polarities, both binarizers ----------

    private static Result tryBoth(LuminanceSource src,
            MultiFormatReader reader, boolean bothBinarizers) {
        Result r = attempt(src, reader, false);
        if (r != null) return r;
        r = attempt(src.invert(), reader, false);
        if (r != null) return r;
        if (bothBinarizers) {
            r = attempt(src, reader, true);
            if (r != null) return r;
            r = attempt(src.invert(), reader, true);
            if (r != null) return r;
        }
        return null;
    }

    private static Result attempt(LuminanceSource s,
            MultiFormatReader reader, boolean global) {
        try {
            BinaryBitmap bm = new BinaryBitmap(global
                    ? new GlobalHistogramBinarizer(s)
                    : new HybridBinarizer(s));
            return reader.decodeWithState(bm);
        } catch (Exception e) {
            return null;
        } finally {
            reader.reset();
        }
    }

    // ---------- pixel helpers ----------

    private static byte[] crop(byte[] src, int w,
            int x, int y, int cw, int ch) {
        byte[] out = new byte[cw * ch];
        for (int r = 0; r < ch; r++) {
            System.arraycopy(src, (y + r) * w + x, out, r * cw, cw);
        }
        return out;
    }

    /** Area-average downscale: keeps dots intact, unlike skipping. */
    private static byte[] scaleDown(byte[] src, int w, int h,
            int nw, int nh) {
        byte[] out = new byte[nw * nh];
        for (int y = 0; y < nh; y++) {
            int y0 = (int) ((long) y * h / nh);
            int y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * h / nh));
            for (int x = 0; x < nw; x++) {
                int x0 = (int) ((long) x * w / nw);
                int x1 = Math.max(x0 + 1,
                        (int) ((long) (x + 1) * w / nw));
                int sum = 0, n = 0;
                for (int yy = y0; yy < y1 && yy < h; yy++) {
                    for (int xx = x0; xx < x1 && xx < w; xx++) {
                        sum += src[yy * w + xx] & 255;
                        n++;
                    }
                }
                out[y * nw + x] = (byte) (n == 0 ? 0 : sum / n);
            }
        }
        return out;
    }

    /** Separable box blur, radius r pixels. */
    private static byte[] boxBlur(byte[] src, int w, int h, int r) {
        if (r <= 0) return src;
        byte[] tmp = new byte[w * h];
        byte[] out = new byte[w * h];
        for (int y = 0; y < h; y++) {
            int sum = 0, cnt = 0;
            for (int x = 0; x <= r && x < w; x++) {
                sum += src[y * w + x] & 255;
                cnt++;
            }
            for (int x = 0; x < w; x++) {
                tmp[y * w + x] = (byte) (sum / cnt);
                int add = x + r + 1, rem = x - r;
                if (add < w) { sum += src[y * w + add] & 255; cnt++; }
                if (rem >= 0) { sum -= src[y * w + rem] & 255; cnt--; }
            }
        }
        for (int x = 0; x < w; x++) {
            int sum = 0, cnt = 0;
            for (int y = 0; y <= r && y < h; y++) {
                sum += tmp[y * w + x] & 255;
                cnt++;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = (byte) (sum / cnt);
                int add = y + r + 1, rem = y - r;
                if (add < h) { sum += tmp[add * w + x] & 255; cnt++; }
                if (rem >= 0) { sum -= tmp[rem * w + x] & 255; cnt--; }
            }
        }
        return out;
    }
}
