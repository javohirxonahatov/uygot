package uz.uygot.alarm;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Kameradan olingan kadrning "barmoq izi".
 *
 * Uch xil belgidan iborat:
 *   lum  — 32x32 yorug'lik panjarasi (joyning umumiy shakli)
 *   grad — 16x16 qirra kuchi panjarasi (yorug'likka bog'liq bo'lmagan tuzilma)
 *   cu/cv — 8x8 rang panjaralari (joyni rangi bo'yicha ajratadi)
 *
 * Taqqoslashda Pirson korrelyatsiyasi ishlatiladi — u har bir kadrning
 * o'rtacha qiymati va kontrastini hisobdan chiqaradi, shuning uchun kechqurun
 * olingan namuna ertalabki boshqa yorug'likda ham tanilaveradi.
 * Qo'l biroz siljiganini qoplash uchun -3..+3 katak oralig'ida eng mos
 * siljish qidiriladi.
 */
public final class Descriptor {

    public static final int LG = 32;   // yorug'lik panjarasi
    public static final int GG = 16;   // qirra panjarasi
    public static final int CG = 8;    // rang panjarasi
    public static final int MAX_SHIFT = 3;

    private static final int MAGIC = 0x55594731;  // "UYG1"

    public final float[] lum = new float[LG * LG];
    public final float[] grad = new float[GG * GG];
    public final float[] cu = new float[CG * CG];
    public final float[] cv = new float[CG * CG];

    /** Kadrning o'rtacha yorug'ligi (0..255) — chiroq kerakmi yo'qligini bilish uchun. */
    public float meanLum;
    /** Yorug'lik tarqoqligi — kadr butunlay tekis (qorong'i yoki yopiq) emasligini bildiradi. */
    public float stdLum;

    private Descriptor() {
    }

    // ------------------------------------------------------------ yaratish

    /**
     * Zich (row stride'siz) YUV tekisliklaridan barmoq izini hisoblaydi.
     *
     * @param y  yorug'lik, yw*yh bayt
     * @param u  ko'k-farq, cw*ch bayt (yoki null)
     * @param v  qizil-farq, cw*ch bayt (yoki null)
     */
    public static Descriptor build(byte[] y, int yw, int yh,
                                   byte[] u, byte[] v, int cw, int ch) {
        Descriptor d = new Descriptor();

        box(y, yw, yh, d.lum, LG);

        double s = 0, s2 = 0;
        for (int i = 0; i < d.lum.length; i++) {
            s += d.lum[i];
            s2 += d.lum[i] * d.lum[i];
        }
        int n = d.lum.length;
        d.meanLum = (float) (s / n);
        double var = s2 / n - (s / n) * (s / n);
        d.stdLum = (float) Math.sqrt(var > 0 ? var : 0);

        gradient(d.lum, d.grad);

        if (u != null && v != null && cw > 0 && ch > 0) {
            box(u, cw, ch, d.cu, CG);
            box(v, cw, ch, d.cv, CG);
        }
        return d;
    }

    /** Qutichali (box) kichraytirish: har bir katak o'z sohasining o'rtachasi. */
    private static void box(byte[] src, int sw, int sh, float[] dst, int g) {
        if (sw <= 0 || sh <= 0) {
            return;
        }
        for (int gy = 0; gy < g; gy++) {
            int y0 = gy * sh / g;
            int y1 = (gy + 1) * sh / g;
            if (y1 <= y0) {
                y1 = y0 + 1;
            }
            if (y1 > sh) {
                y1 = sh;
            }
            for (int gx = 0; gx < g; gx++) {
                int x0 = gx * sw / g;
                int x1 = (gx + 1) * sw / g;
                if (x1 <= x0) {
                    x1 = x0 + 1;
                }
                if (x1 > sw) {
                    x1 = sw;
                }
                long sum = 0;
                int cnt = 0;
                for (int yy = y0; yy < y1; yy++) {
                    int row = yy * sw;
                    for (int xx = x0; xx < x1; xx++) {
                        sum += src[row + xx] & 0xFF;
                        cnt++;
                    }
                }
                dst[gy * g + gx] = cnt > 0 ? (float) sum / cnt : 0f;
            }
        }
    }

    /** 32x32 yorug'likdan qirra kuchini olib, 2x2 bo'yicha 16x16 ga siqadi. */
    private static void gradient(float[] lum, float[] out) {
        float[] mag = new float[LG * LG];
        for (int y = 0; y < LG; y++) {
            int ym = y > 0 ? y - 1 : 0;
            int yp = y < LG - 1 ? y + 1 : LG - 1;
            for (int x = 0; x < LG; x++) {
                int xm = x > 0 ? x - 1 : 0;
                int xp = x < LG - 1 ? x + 1 : LG - 1;
                float gx = lum[y * LG + xp] - lum[y * LG + xm];
                float gy = lum[yp * LG + x] - lum[ym * LG + x];
                mag[y * LG + x] = Math.abs(gx) + Math.abs(gy);
            }
        }
        for (int y = 0; y < GG; y++) {
            for (int x = 0; x < GG; x++) {
                float sum = mag[(2 * y) * LG + 2 * x]
                        + mag[(2 * y) * LG + 2 * x + 1]
                        + mag[(2 * y + 1) * LG + 2 * x]
                        + mag[(2 * y + 1) * LG + 2 * x + 1];
                out[y * GG + x] = sum * 0.25f;
            }
        }
    }

    // --------------------------------------------------------- taqqoslash

    /** Kadr ma'noli tuzilmaga egami (qoplangan kamera yoki zim-ziyo emasmi). */
    public boolean isBlank() {
        return stdLum < 3.0f;
    }

    /**
     * Ikki barmoq izining o'xshashligi, 0..1.
     * 1 — aynan bir xil, 0 — umuman boshqa.
     */
    public static double score(Descriptor probe, Descriptor ref) {
        if (probe == null || ref == null) {
            return 0;
        }

        // 1) Eng mos siljishni yorug'lik panjarasi bo'yicha topamiz
        double best = -2;
        int bdx = 0;
        int bdy = 0;
        for (int dy = -MAX_SHIFT; dy <= MAX_SHIFT; dy++) {
            for (int dx = -MAX_SHIFT; dx <= MAX_SHIFT; dx++) {
                double p = pearson(probe.lum, ref.lum, LG, dx, dy);
                if (!Double.isNaN(p) && p > best) {
                    best = p;
                    bdx = dx;
                    bdy = dy;
                }
            }
        }

        double wSum = 0;
        double acc = 0;

        if (best > -2 && !Double.isNaN(best)) {
            acc += 0.45 * clamp01(best);
            wSum += 0.45;
        }

        double pg = pearson(probe.grad, ref.grad, GG, half(bdx), half(bdy));
        if (!Double.isNaN(pg)) {
            acc += 0.30 * clamp01(pg);
            wSum += 0.30;
        }

        double pu = pearson(probe.cu, ref.cu, CG, quarter(bdx), quarter(bdy));
        if (!Double.isNaN(pu)) {
            acc += 0.125 * clamp01(pu);
            wSum += 0.125;
        }

        double pv = pearson(probe.cv, ref.cv, CG, quarter(bdx), quarter(bdy));
        if (!Double.isNaN(pv)) {
            acc += 0.125 * clamp01(pv);
            wSum += 0.125;
        }

        if (wSum <= 0) {
            return 0;
        }
        return acc / wSum;
    }

    /** Bir nechta namunadan eng yaxshisi bilan solishtiradi. */
    public static double bestScore(Descriptor probe, List<Descriptor> refs) {
        double best = 0;
        if (refs == null) {
            return 0;
        }
        for (int i = 0; i < refs.size(); i++) {
            double s = score(probe, refs.get(i));
            if (s > best) {
                best = s;
            }
        }
        return best;
    }

    private static int half(int v) {
        return v >= 0 ? (v + 1) / 2 : -((-v + 1) / 2);
    }

    private static int quarter(int v) {
        return v >= 0 ? (v + 2) / 4 : -((-v + 2) / 4);
    }

    private static double clamp01(double v) {
        if (v < 0) {
            return 0;
        }
        return v > 1 ? 1 : v;
    }

    /**
     * A(x,y) va B(x+dx, y+dy) ustma-ust tushgan sohasi bo'yicha Pirson
     * korrelyatsiyasi. Soha tekis bo'lsa NaN qaytaradi.
     */
    private static double pearson(float[] a, float[] b, int g, int dx, int dy) {
        int x0 = Math.max(0, -dx);
        int x1 = Math.min(g, g - dx);
        int y0 = Math.max(0, -dy);
        int y1 = Math.min(g, g - dy);
        int n = (x1 - x0) * (y1 - y0);
        if (n < 12) {
            return Double.NaN;
        }

        double sa = 0;
        double sb = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                sa += a[y * g + x];
                sb += b[(y + dy) * g + (x + dx)];
            }
        }
        double ma = sa / n;
        double mb = sb / n;

        double saa = 0;
        double sbb = 0;
        double sab = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                double da = a[y * g + x] - ma;
                double db = b[(y + dy) * g + (x + dx)] - mb;
                saa += da * da;
                sbb += db * db;
                sab += da * db;
            }
        }
        if (saa < 1e-4 || sbb < 1e-4) {
            return Double.NaN;
        }
        return sab / Math.sqrt(saa * sbb);
    }

    // --------------------------------------------------------- saqlash

    public void write(DataOutputStream out) throws IOException {
        out.writeInt(MAGIC);
        out.writeFloat(meanLum);
        out.writeFloat(stdLum);
        writeArr(out, lum);
        writeArr(out, grad);
        writeArr(out, cu);
        writeArr(out, cv);
    }

    private static void writeArr(DataOutputStream out, float[] a) throws IOException {
        for (int i = 0; i < a.length; i++) {
            out.writeFloat(a[i]);
        }
    }

    public static Descriptor read(DataInputStream in) throws IOException {
        int magic = in.readInt();
        if (magic != MAGIC) {
            throw new IOException("noto'g'ri namuna fayli");
        }
        Descriptor d = new Descriptor();
        d.meanLum = in.readFloat();
        d.stdLum = in.readFloat();
        readArr(in, d.lum);
        readArr(in, d.grad);
        readArr(in, d.cu);
        readArr(in, d.cv);
        return d;
    }

    private static void readArr(DataInputStream in, float[] a) throws IOException {
        for (int i = 0; i < a.length; i++) {
            a[i] = in.readFloat();
        }
    }

    public static void saveAll(File f, List<Descriptor> list) throws IOException {
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory()) {
            dir.mkdirs();
        }
        DataOutputStream out = new DataOutputStream(new FileOutputStream(f));
        try {
            out.writeInt(list.size());
            for (int i = 0; i < list.size(); i++) {
                list.get(i).write(out);
            }
        } finally {
            out.close();
        }
    }

    public static List<Descriptor> loadAll(File f) {
        List<Descriptor> list = new ArrayList<Descriptor>();
        if (f == null || !f.isFile()) {
            return list;
        }
        DataInputStream in = null;
        try {
            in = new DataInputStream(new FileInputStream(f));
            int n = in.readInt();
            if (n < 0 || n > 64) {
                return list;
            }
            for (int i = 0; i < n; i++) {
                list.add(read(in));
            }
        } catch (IOException e) {
            list.clear();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                    // e'tiborsiz
                }
            }
        }
        return list;
    }
}
