package uz.uygot.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Telefon o'chib-yonganda yoki vaqt o'zgarganda signallarni tiklaydi. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        Scheduler.rescheduleAll(ctx);
    }
}
