package uz.uygot.alarm;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

/**
 * Uyg'otuvchi ovoz. Tayyor ringtone fayliga tayanmaydi — to'lqin shakli
 * o'sha zahoti hisoblanadi, shuning uchun hech qanday qurilmada "ovoz
 * topilmadi" degan holat bo'lmaydi.
 *
 * Ovoz ataylab yoqimsiz qilingan:
 *   - ikki tovush almashinib turadi (sirena),
 *   - toq garmonikalar qo'shilgan (o'tkir, "tilimlovchi" tembr),
 *   - tez amplituda pulsatsiyasi (miya ko'nikib qolmaydi),
 *   - 45 soniyadan keyin ohangsiz ikkinchi tovush qo'shiladi,
 *   - 90 soniyadan keyin pulsatsiya tezlashadi.
 */
public final class Siren {

    private static final int SR = 44100;
    private static final int CHUNK = 1024;

    private volatile boolean running;
    private Thread thread;
    private AudioTrack track;

    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "uygot-siren");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        Thread t = thread;
        thread = null;
        if (t != null) {
            t.interrupt();
            try {
                t.join(600);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        AudioTrack tr = track;
        track = null;
        if (tr != null) {
            try {
                tr.pause();
                tr.flush();
                tr.stop();
            } catch (IllegalStateException ignored) {
                // allaqachon to'xtagan
            }
            tr.release();
        }
    }

    private void loop() {
        int min = AudioTrack.getMinBufferSize(SR,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) {
            min = SR;  // zaxira qiymat
        }
        int bufBytes = Math.max(min * 2, CHUNK * 2 * 8);

        AudioTrack tr;
        try {
            tr = new AudioTrack(
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    new AudioFormat.Builder()
                            .setSampleRate(SR)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    bufBytes,
                    AudioTrack.MODE_STREAM,
                    AudioManager.AUDIO_SESSION_ID_GENERATE);
        } catch (IllegalArgumentException e) {
            return;
        }
        track = tr;

        try {
            tr.setVolume(AudioTrack.getMaxVolume());
        } catch (IllegalStateException ignored) {
            // ba'zi qurilmalarda e'tiborsiz
        }
        tr.play();

        short[] buf = new short[CHUNK];
        double phase = 0;
        double phase2 = 0;
        long n = 0;

        while (running) {
            for (int i = 0; i < CHUNK; i++) {
                double t = (double) n / SR;

                // sirena: har 0.30 s da tovush almashadi
                int step = (int) (t / 0.30);
                double f = ((step & 1) == 0) ? 784.0 : 1046.5;

                phase += 2 * Math.PI * f / SR;
                if (phase > 2 * Math.PI) {
                    phase -= 2 * Math.PI;
                }

                // toq garmonikalar — kvadrat to'lqinga yaqin, o'tkir tembr
                double s = Math.sin(phase)
                        + 0.50 * Math.sin(3 * phase)
                        + 0.30 * Math.sin(5 * phase);
                s /= 1.80;

                // 45 soniyadan keyin: ohangsiz ikkinchi tovush
                if (t > 45) {
                    phase2 += 2 * Math.PI * (f * 1.055) / SR;
                    if (phase2 > 2 * Math.PI) {
                        phase2 -= 2 * Math.PI;
                    }
                    s = s * 0.75 + 0.35 * Math.sin(phase2);
                }

                // amplituda pulsatsiyasi
                double fm = (t > 90) ? 14.0 : 9.0;
                double trem = 0.5 + 0.5 * Math.sin(2 * Math.PI * fm * t);
                double amp = 0.25 + 0.75 * trem;

                double v = s * amp * 0.84;
                if (v > 1) {
                    v = 1;
                } else if (v < -1) {
                    v = -1;
                }
                buf[i] = (short) (v * 32767);
                n++;
            }

            try {
                int w = tr.write(buf, 0, CHUNK);
                if (w < 0) {
                    break;
                }
            } catch (IllegalStateException e) {
                break;
            }
        }

        try {
            tr.stop();
        } catch (IllegalStateException ignored) {
            // e'tiborsiz
        }
    }
}
