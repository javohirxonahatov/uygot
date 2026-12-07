import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import uz.uygot.alarm.Descriptor;

/**
 * Descriptor sinovi — Android'siz, oddiy JVM'da ishlaydi.
 *
 * Sun'iy "sahna"lar yaratiladi (bir necha dog' + chiziq), so'ng ular
 * ertalabki sharoitni taqlid qilib buziladi: yorug'lik o'zgaradi, kadr
 * siljiydi, shovqin va xiralik qo'shiladi. Shundan keyin:
 *   - bir xil sahna (buzilgan) qanchalik yuqori ball oladi,
 *   - boshqa sahna qanchalik past ball oladi
 * — tekshiriladi. Ikkisi orasida aniq tirqish bo'lishi kerak.
 */
public final class MatchTest {

    static final int W = 320;
    static final int H = 240;
    static final int CW = 160;
    static final int CH = 120;

    static class Scene {
        byte[] y = new byte[W * H];
        byte[] u = new byte[CW * CH];
        byte[] v = new byte[CW * CH];
    }

    /** Tasodifiy, lekin tuzilmali sahna: dog'lar, chiziqlar, fon qiyaligi. */
    static Scene makeScene(Random r) {
        Scene s = new Scene();
        float[] lum = new float[W * H];
        float[] cu = new float[CW * CH];
        float[] cv = new float[CW * CH];

        float base = 60 + r.nextFloat() * 90;
        float gx = (r.nextFloat() - 0.5f) * 60;
        float gy = (r.nextFloat() - 0.5f) * 60;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                lum[y * W + x] = base + gx * (x / (float) W) + gy * (y / (float) H);
            }
        }

        int blobs = 5 + r.nextInt(5);
        for (int b = 0; b < blobs; b++) {
            float bx = r.nextFloat() * W;
            float by = r.nextFloat() * H;
            float rad = 18 + r.nextFloat() * 55;
            float amp = (r.nextFloat() - 0.4f) * 150;
            float du = (r.nextFloat() - 0.5f) * 70;
            float dv = (r.nextFloat() - 0.5f) * 70;
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    float d2 = (x - bx) * (x - bx) + (y - by) * (y - by);
                    float w = (float) Math.exp(-d2 / (2 * rad * rad));
                    lum[y * W + x] += amp * w;
                }
            }
            for (int y = 0; y < CH; y++) {
                for (int x = 0; x < CW; x++) {
                    float d2 = (2 * x - bx) * (2 * x - bx) + (2 * y - by) * (2 * y - by);
                    float w = (float) Math.exp(-d2 / (2 * rad * rad));
                    cu[y * CW + x] += du * w;
                    cv[y * CW + x] += dv * w;
                }
            }
        }

        // bir necha o'tkir chiziq (mebel qirralari)
        int lines = 2 + r.nextInt(3);
        for (int l = 0; l < lines; l++) {
            boolean vert = r.nextBoolean();
            int pos = r.nextInt(vert ? W : H);
            float amp = (r.nextFloat() - 0.5f) * 120;
            int th = 2 + r.nextInt(5);
            for (int k = 0; k < th; k++) {
                if (vert) {
                    int x = pos + k;
                    if (x >= W) {
                        continue;
                    }
                    for (int y = 0; y < H; y++) {
                        lum[y * W + x] += amp;
                    }
                } else {
                    int y = pos + k;
                    if (y >= H) {
                        continue;
                    }
                    for (int x = 0; x < W; x++) {
                        lum[y * W + x] += amp;
                    }
                }
            }
        }

        for (int i = 0; i < lum.length; i++) {
            s.y[i] = clampB(lum[i]);
        }
        for (int i = 0; i < cu.length; i++) {
            s.u[i] = clampB(128 + cu[i]);
            s.v[i] = clampB(128 + cv[i]);
        }
        return s;
    }

    static byte clampB(float f) {
        int v = Math.round(f);
        if (v < 0) {
            v = 0;
        }
        if (v > 255) {
            v = 255;
        }
        return (byte) v;
    }

    /** Ertalabki sharoit: boshqa yorug'lik, siljish, shovqin, xiralik. */
    static Scene distort(Scene in, Random r, float gain, float bias,
                         int tx, int ty, float noise, boolean blur) {
        Scene s = new Scene();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int sx = clamp(x + tx, W);
                int sy = clamp(y + ty, H);
                float val = (in.y[sy * W + sx] & 0xFF) * gain + bias;
                val += (float) r.nextGaussian() * noise;
                s.y[y * W + x] = clampB(val);
            }
        }
        if (blur) {
            byte[] tmp = new byte[W * H];
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    int sum = 0;
                    int n = 0;
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dx = -2; dx <= 2; dx++) {
                            sum += s.y[clamp(y + dy, H) * W + clamp(x + dx, W)] & 0xFF;
                            n++;
                        }
                    }
                    tmp[y * W + x] = (byte) (sum / n);
                }
            }
            s.y = tmp;
        }
        for (int y = 0; y < CH; y++) {
            for (int x = 0; x < CW; x++) {
                int sx = clamp(x + tx / 2, CW);
                int sy = clamp(y + ty / 2, CH);
                // oq balansining siljishi: rangga umumiy ofset
                s.u[y * CW + x] = clampB((in.u[sy * CW + sx] & 0xFF) * 0.9f + 12);
                s.v[y * CW + x] = clampB((in.v[sy * CW + sx] & 0xFF) * 0.9f + 10);
            }
        }
        return s;
    }

    static int clamp(int v, int n) {
        if (v < 0) {
            return 0;
        }
        return v >= n ? n - 1 : v;
    }

    static Descriptor desc(Scene s) {
        return Descriptor.build(s.y, W, H, s.u, s.v, CW, CH);
    }

    public static void main(String[] args) {
        Random r = new Random(20261127L);

        int n = 120;
        List<Scene> scenes = new ArrayList<Scene>();
        for (int i = 0; i < n; i++) {
            scenes.add(makeScene(r));
        }

        // Har bir sahna uchun 3 ta namuna (sozlash paytida olingan)
        List<List<Descriptor>> refs = new ArrayList<List<Descriptor>>();
        for (int i = 0; i < n; i++) {
            List<Descriptor> rs = new ArrayList<Descriptor>();
            for (int k = 0; k < 3; k++) {
                rs.add(desc(distort(scenes.get(i), r, 1.0f, 0, k * 4 - 4, k * 3 - 3, 2f, false)));
            }
            refs.add(rs);
        }

        double posMin = 2;
        double posSum = 0;
        int posN = 0;
        double negMax = -1;
        double negSum = 0;
        int negN = 0;
        int posBelow = 0;
        int negAbove = 0;

        final double TH = 0.62;

        for (int i = 0; i < n; i++) {
            // ertalabki urinishlar: turli yorug'lik va siljish
            for (int t = 0; t < 6; t++) {
                float gain = 0.55f + r.nextFloat() * 1.0f;
                float bias = (r.nextFloat() - 0.5f) * 70;
                int tx = r.nextInt(41) - 20;
                int ty = r.nextInt(31) - 15;
                Scene probe = distort(scenes.get(i), r, gain, bias, tx, ty, 5f, t % 2 == 0);
                double sc = Descriptor.bestScore(desc(probe), refs.get(i));
                posSum += sc;
                posN++;
                if (sc < posMin) {
                    posMin = sc;
                }
                if (sc < TH) {
                    posBelow++;
                }
            }
            // boshqa joylar
            for (int t = 0; t < 6; t++) {
                int j = r.nextInt(n);
                if (j == i) {
                    continue;
                }
                Scene probe = distort(scenes.get(j), r, 1.0f, 0, 0, 0, 4f, false);
                double sc = Descriptor.bestScore(desc(probe), refs.get(i));
                negSum += sc;
                negN++;
                if (sc > negMax) {
                    negMax = sc;
                }
                if (sc >= TH) {
                    negAbove++;
                }
            }
        }

        System.out.println("=== Descriptor sinovi ===");
        System.out.printf("Bir xil joy  : o'rtacha %.3f   eng past %.3f   (%d ta)%n",
                posSum / posN, posMin, posN);
        System.out.printf("Boshqa joy   : o'rtacha %.3f   eng yuqori %.3f  (%d ta)%n",
                negSum / negN, negMax, negN);
        System.out.printf("Chegara %.2f : noto'g'ri RAD ETISH %d/%d (%.1f%%),  "
                        + "noto'g'ri QABUL %d/%d (%.1f%%)%n",
                TH, posBelow, posN, 100.0 * posBelow / posN,
                negAbove, negN, 100.0 * negAbove / negN);

        // Bo'sh kadr tekshiruvi
        Scene flat = new Scene();
        for (int i = 0; i < flat.y.length; i++) {
            flat.y[i] = 8;
        }
        System.out.println("Qorong'i kadr isBlank = " + desc(flat).isBlank()
                + " (true bo'lishi kerak)");

        boolean ok = (100.0 * posBelow / posN) < 8.0 && (100.0 * negAbove / negN) < 2.0
                && desc(flat).isBlank();
        System.out.println(ok ? "NATIJA: O'TDI" : "NATIJA: O'TMADI");
        if (!ok) {
            System.exit(1);
        }
    }
}
