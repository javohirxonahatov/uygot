package uz.uygot.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.List;

/** Signallarni tizim soatiga yozish va o'chirish. */
public final class Scheduler {

    public static final String ACTION_FIRE = "uz.uygot.alarm.FIRE";
    public static final String EXTRA_ID = "alarmId";

    private Scheduler() {
    }

    private static AlarmManager am(Context ctx) {
        return (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
    }

    private static PendingIntent firePi(Context ctx, int alarmId) {
        Intent i = new Intent(ctx, AlarmReceiver.class);
        i.setAction(ACTION_FIRE);
        i.putExtra(EXTRA_ID, alarmId);
        // Har bir signal uchun alohida requestCode — aks holda bir-birini bosadi
        return PendingIntent.getBroadcast(ctx, alarmId, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Signalning keyingi ishga tushish vaqtini hisoblaydi.
     * Takrorlanmaydigan signal uchun — bugun yoki ertangi shu vaqt.
     */
    public static long nextTrigger(Alarm a, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, a.hour);
        c.set(Calendar.MINUTE, a.minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);

        if (c.getTimeInMillis() <= now) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }

        if (a.days == 0) {
            return c.getTimeInMillis();
        }

        for (int k = 0; k < 8; k++) {
            int dow = c.get(Calendar.DAY_OF_WEEK);
            for (int i = 0; i < 7; i++) {
                if (Alarm.DAY_CAL[i] == dow && a.dayOn(i)) {
                    return c.getTimeInMillis();
                }
            }
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        // bu yerga yetib kelmasligi kerak
        return c.getTimeInMillis();
    }

    public static void schedule(Context ctx, Alarm a) {
        AlarmManager m = am(ctx);
        if (m == null) {
            return;
        }
        PendingIntent pi = firePi(ctx, a.id);
        if (!a.enabled) {
            m.cancel(pi);
            return;
        }

        long at = nextTrigger(a, System.currentTimeMillis());

        Intent show = new Intent(ctx, MainActivity.class);
        PendingIntent showPi = PendingIntent.getActivity(ctx, 10000 + a.id, show,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        boolean exactAllowed = true;
        if (Build.VERSION.SDK_INT >= 31) {
            exactAllowed = m.canScheduleExactAlarms();
        }

        if (exactAllowed) {
            // setAlarmClock — eng ishonchlisi: Doze rejimi ham to'xtata olmaydi
            m.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPi), pi);
        } else {
            m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    public static void cancel(Context ctx, Alarm a) {
        AlarmManager m = am(ctx);
        if (m != null) {
            m.cancel(firePi(ctx, a.id));
        }
    }

    /** Barcha signallarni qaytadan yozadi (yuklanish, vaqt o'zgarishi, tahrirlashdan keyin). */
    public static void rescheduleAll(Context ctx) {
        List<Alarm> list = Store.load(ctx);
        for (int i = 0; i < list.size(); i++) {
            schedule(ctx, list.get(i));
        }
    }

    /** Eng yaqin yoqilgan signalgacha qancha qolganini matn qilib qaytaradi. */
    public static String nextSummary(Context ctx) {
        List<Alarm> list = Store.load(ctx);
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE;
        for (int i = 0; i < list.size(); i++) {
            Alarm a = list.get(i);
            if (!a.enabled) {
                continue;
            }
            long t = nextTrigger(a, now);
            if (t < best) {
                best = t;
            }
        }
        if (best == Long.MAX_VALUE) {
            return "Yoqilgan signal yo'q";
        }
        long mins = (best - now + 59999) / 60000;
        long h = mins / 60;
        long m = mins % 60;
        if (h <= 0) {
            return m + " daqiqadan keyin";
        }
        if (m == 0) {
            return h + " soatdan keyin";
        }
        return h + " soat " + m + " daqiqadan keyin";
    }
}
