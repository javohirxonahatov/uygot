package uz.uygot.alarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/**
 * Signal yonayotgan paytdagi "yurak": ovoz, tebranish, uyg'oq turish qulfi
 * va ekranni qaytarib ochadigan qo'riqchi shu yerda.
 *
 * Muhimi — ovoz RingActivity'ga emas, shu xizmatga bog'langan. Shuning uchun
 * "Home" tugmasi bosilsa ham, ilova ro'yxatdan surib tashlansa ham ovoz
 * davom etadi va ekran qaytib ochiladi.
 */
public class AlarmService extends Service {

    public static final String ACTION_START = "uz.uygot.alarm.START";
    public static final String ACTION_STOP = "uz.uygot.alarm.STOP";

    private static final int NOTIF_ID = 7701;
    /** Hech kim javob bermasa, batareyani quritmaslik uchun eng ko'pi. */
    private static final long MAX_RING_MS = 60L * 60 * 1000;
    private static final long WATCH_MS = 800;

    private static volatile AlarmService instance;
    private static volatile int ringingId = -1;

    private final Siren siren = new Siren();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private PowerManager.WakeLock wake;
    private Vibrator vibrator;
    private Alarm alarm;
    private long startedAt;
    private boolean active;

    public static boolean isRinging() {
        return ringingId >= 0;
    }

    public static int ringingAlarmId() {
        return ringingId;
    }

    /** Vazifa bajarildi — signalni to'liq to'xtatadi. */
    public static void dismiss(Context ctx) {
        AlarmService s = instance;
        if (s != null) {
            s.finishAlarm();
            return;
        }
        Intent i = new Intent(ctx, AlarmService.class);
        i.setAction(ACTION_STOP);
        try {
            ctx.startService(i);
        } catch (IllegalStateException ignored) {
            // xizmat allaqachon o'lgan
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_STOP.equals(action)) {
            finishAlarm();
            return START_NOT_STICKY;
        }

        int id = intent != null ? intent.getIntExtra(Scheduler.EXTRA_ID, -1) : -1;
        Alarm a = id >= 0 ? Store.byId(this, id) : null;
        if (a == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        // Android bu xizmatni darhol foreground'ga chiqarishni talab qiladi
        alarm = a;
        startForeground(NOTIF_ID, buildNotification(a));

        if (active) {
            return START_REDELIVER_INTENT;  // allaqachon yonmoqda
        }
        active = true;
        instance = this;
        ringingId = a.id;
        startedAt = System.currentTimeMillis();

        acquireWake();
        forceAlarmVolume();
        siren.start();
        startVibration();
        openRingScreen();
        handler.postDelayed(watchdog, WATCH_MS);

        return START_REDELIVER_INTENT;
    }

    // ------------------------------------------------------------ qismlar

    private Notification buildNotification(Alarm a) {
        PendingIntent ring = PendingIntent.getActivity(this, 900 + a.id,
                RingActivity.intentFor(this, a.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String task = a.missions.isEmpty()
                ? "Vazifa belgilanmagan"
                : a.missions.get(0).label;

        Notification.Builder b = new Notification.Builder(this, App.CHAN_RING)
                .setSmallIcon(R.drawable.ic_stat_ring)
                .setContentTitle("Signal " + a.timeText()
                        + (a.label.isEmpty() ? "" : " — " + a.label))
                .setContentText("Vazifa: " + task)
                .setOngoing(true)
                .setAutoCancel(false)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(ring)
                .setFullScreenIntent(ring, true);
        return b.build();
    }

    private void acquireWake() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm == null) {
            return;
        }
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "uygot:ring");
        wake.setReferenceCounted(false);
        wake.acquire(MAX_RING_MS + 60000);
    }

    /** Tovush balandligini doimiy ravishda eng yuqoriga qaytaradi. */
    private void forceAlarmVolume() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) {
            return;
        }
        try {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
                am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0);
            }
        } catch (SecurityException ignored) {
            // "Bezovta qilmang" yoqilgan bo'lsa tizim ruxsat bermaydi
        }
    }

    private void startVibration() {
        vibrator = getVibrator();
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        long[] pattern = {0, 600, 250, 600, 250, 1200, 450};
        try {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0),
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
        } catch (RuntimeException ignored) {
            // ba'zi qurilmalarda tebranish mavjud emas
        }
    }

    private Vibrator getVibrator() {
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager vm = (VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE);
            return vm != null ? vm.getDefaultVibrator() : null;
        }
        return (Vibrator) getSystemService(VIBRATOR_SERVICE);
    }

    private void openRingScreen() {
        try {
            startActivity(RingActivity.intentFor(this, ringingId));
        } catch (RuntimeException ignored) {
            // fon cheklovi — to'liq ekranli bildirishnoma zaxira yo'l bo'lib qoladi
        }
    }

    /** Har 0.8 soniyada: ovoz balandligini tiklaydi va ekranni qaytaradi. */
    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (!active) {
                return;
            }
            forceAlarmVolume();

            if (System.currentTimeMillis() - startedAt > MAX_RING_MS) {
                finishAlarm();
                return;
            }

            if (!RingActivity.isVisible()) {
                openRingScreen();
                NotificationManager nm =
                        (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null && alarm != null) {
                    nm.notify(NOTIF_ID, buildNotification(alarm));
                }
            }
            handler.postDelayed(this, WATCH_MS);
        }
    };

    // ------------------------------------------------------------ to'xtatish

    private void finishAlarm() {
        if (!active) {
            stopForegroundCompat();
            stopSelf();
            return;
        }
        active = false;
        ringingId = -1;
        instance = null;

        handler.removeCallbacks(watchdog);
        siren.stop();
        if (vibrator != null) {
            try {
                vibrator.cancel();
            } catch (RuntimeException ignored) {
                // e'tiborsiz
            }
            vibrator = null;
        }
        if (wake != null && wake.isHeld()) {
            wake.release();
        }
        wake = null;

        stopForegroundCompat();
        stopSelf();
    }

    @SuppressWarnings("deprecation")
    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
    }

    @Override
    public void onDestroy() {
        if (active) {
            finishAlarm();
        }
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }
}
