package uz.uygot.alarm;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.media.AudioAttributes;

/** Ilova darajasidagi bir martalik sozlamalar. */
public class App extends Application {

    public static final String CHAN_RING = "uygot.ring";

    @Override
    public void onCreate() {
        super.onCreate();

        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }

        NotificationChannel ch = new NotificationChannel(
                CHAN_RING,
                getString(R.string.chan_ring_name),
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(getString(R.string.chan_ring_desc));
        // Ovozni o'zimiz chalamiz — kanal jim bo'lsin, aks holda ikki xil
        // ovoz bir-birining ustiga tushadi.
        ch.setSound(null, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
        ch.enableVibration(false);
        ch.setBypassDnd(true);
        ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }
}
