package uz.uygot.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Tizim soati signal vaqtini bildirganda ishga tushadi. */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        int id = intent != null ? intent.getIntExtra(Scheduler.EXTRA_ID, -1) : -1;
        if (id < 0) {
            return;
        }

        Alarm a = Store.byId(ctx, id);
        if (a == null || !a.enabled) {
            return;
        }

        // Signalni darhol ishga tushiramiz. Aniq signal (setAlarmClock) orqali
        // kelgan broadcast fon cheklovlaridan ozod, shuning uchun bu yerdan
        // foreground xizmatni boshlash mumkin.
        Intent svc = new Intent(ctx, AlarmService.class);
        svc.setAction(AlarmService.ACTION_START);
        svc.putExtra(Scheduler.EXTRA_ID, id);
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.startForegroundService(svc);
        } else {
            ctx.startService(svc);
        }

        // Keyingi safarga yozib qo'yamiz
        if (a.days == 0) {
            a.enabled = false;
            Store.put(ctx, a);
        } else {
            Scheduler.schedule(ctx, a);
        }
    }
}
