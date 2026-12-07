package uz.uygot.alarm;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Bosh ekran: signallar ro'yxati va ruxsatlar tekshiruvi. */
public class MainActivity extends Activity {

    private static final int REQ_PERMS = 11;
    private static final int REQ_EDIT = 12;

    private LinearLayout listBox;
    private LinearLayout setupBox;
    private TextView nextLine;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(buildUi());
        askRuntimePermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_EDIT) {
            refresh();
        }
    }

    // ---------------------------------------------------------------- UI

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(getColor(R.color.bg));
        sv.setFillViewport(true);

        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, Ui.dp(this, 30), pad, Ui.dp(this, 26));

        LinearLayout head = Ui.row(this);
        TextView t = Ui.text(this, "Uyg'ot", 28f, R.color.ink, true);
        LinearLayout.LayoutParams hlp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.weight = 1f;
        head.addView(t, hlp);
        root.addView(head, Ui.lpMatch());

        nextLine = Ui.body(this, "");
        Ui.margin(nextLine, 0, 2, 0, 0);
        root.addView(nextLine);

        setupBox = Ui.column(this);
        Ui.margin(setupBox, 0, 16, 0, 0);
        root.addView(setupBox);

        listBox = Ui.column(this);
        Ui.margin(listBox, 0, 8, 0, 0);
        root.addView(listBox);

        Button add = Ui.primary(this, "+  Yangi signal");
        Ui.margin(add, 0, 18, 0, 0);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(EditActivity.intentForNew(MainActivity.this), REQ_EDIT);
            }
        });
        root.addView(add);

        sv.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    private void refresh() {
        nextLine.setText(Scheduler.nextSummary(this));
        buildSetupWarnings();
        buildList();
    }

    private void buildList() {
        listBox.removeAllViews();
        List<Alarm> list = Store.load(this);

        if (list.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            Ui.margin(empty, 0, 10, 0, 0);
            empty.addView(Ui.text(this, "Hali signal yo'q", 17f, R.color.ink, true),
                    Ui.lpMatch());
            empty.addView(Ui.body(this,
                    "Yangi signal qo'shing, unga vazifa biriktiring va o'sha joyning "
                            + "3 ta namuna rasmini oling. Ertalab signal faqat o'sha "
                            + "joyni kameraga ko'rsatganingizda o'chadi."));
            listBox.addView(empty);
            return;
        }

        for (int i = 0; i < list.size(); i++) {
            listBox.addView(alarmRow(list.get(i)));
        }
    }

    private View alarmRow(final Alarm a) {
        LinearLayout card = Ui.card(this);
        Ui.margin(card, 0, 10, 0, 0);

        LinearLayout top = Ui.row(this);

        LinearLayout left = Ui.column(this);
        TextView time = Ui.text(this, a.timeText(), 34f, R.color.ink, true);
        time.setAlpha(a.enabled ? 1f : 0.4f);
        left.addView(time, Ui.lpMatch());
        TextView days = Ui.text(this, a.daysText()
                + (a.label.isEmpty() ? "" : "  ·  " + a.label), 13.5f, R.color.ink_soft, false);
        left.addView(days);
        LinearLayout.LayoutParams llp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.weight = 1f;
        top.addView(left, llp);

        Switch sw = new Switch(this);
        sw.setChecked(a.enabled);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                a.enabled = on;
                Store.put(MainActivity.this, a);
                Scheduler.schedule(MainActivity.this, a);
                nextLine.setText(Scheduler.nextSummary(MainActivity.this));
            }
        });
        top.addView(sw);
        card.addView(top, Ui.lpMatch());

        TextView miss = Ui.text(this, a.missionsText(), 13.5f,
                missingRefs(a) ? R.color.bad : R.color.accent, false);
        Ui.margin(miss, 0, 10, 0, 0);
        card.addView(miss);

        if (missingRefs(a)) {
            TextView warn = Ui.text(this,
                    "Namuna rasm olinmagan — signalni o'chirib bo'lmaydi",
                    12.5f, R.color.bad, false);
            Ui.margin(warn, 0, 4, 0, 0);
            card.addView(warn);
        }

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(
                        EditActivity.intentForEdit(MainActivity.this, a.id), REQ_EDIT);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmDelete(a);
                return true;
            }
        });
        return card;
    }

    private boolean missingRefs(Alarm a) {
        if (a.missions.isEmpty()) {
            return true;
        }
        for (int i = 0; i < a.missions.size(); i++) {
            if (!a.missions.get(i).hasRefs(this)) {
                return true;
            }
        }
        return false;
    }

    private void confirmDelete(final Alarm a) {
        new AlertDialog.Builder(this)
                .setTitle("O'chirilsinmi?")
                .setMessage(a.timeText() + " — " + a.daysText())
                .setNegativeButton("Yo'q", null)
                .setPositiveButton("O'chirish", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Scheduler.cancel(MainActivity.this, a);
                        Store.delete(MainActivity.this, a);
                        refresh();
                    }
                })
                .show();
    }

    // -------------------------------------------------------- ruxsatlar

    private void askRuntimePermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        android.Manifest.permission.CAMERA,
                        android.Manifest.permission.POST_NOTIFICATIONS}, REQ_PERMS);
                return;
            }
        }
        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        refresh();
    }

    /** Ishlashi uchun zarur, lekin hali berilmagan ruxsatlarni ko'rsatadi. */
    private void buildSetupWarnings() {
        setupBox.removeAllViews();

        boolean any = false;

        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            any = true;
            setupBox.addView(warnCard("Kameraga ruxsat",
                    "Vazifani tekshirish uchun shart.", "Ruxsat berish",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            requestPermissions(new String[]{
                                    android.Manifest.permission.CAMERA}, REQ_PERMS);
                        }
                    }));
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            any = true;
            setupBox.addView(warnCard("Bildirishnomalarga ruxsat",
                    "Qulflangan ekranda signal oynasini ochish uchun kerak.",
                    "Ruxsat berish", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            requestPermissions(new String[]{
                                    android.Manifest.permission.POST_NOTIFICATIONS}, REQ_PERMS);
                        }
                    }));
        }

        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                any = true;
                setupBox.addView(warnCard("Aniq signallar",
                        "Busiz signal kechikib ishlashi mumkin.", "Sozlamalarni ochish",
                        openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, false)));
            }
        }

        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && !nm.canUseFullScreenIntent()) {
                any = true;
                setupBox.addView(warnCard("To'liq ekranli signal",
                        "Qulflangan ekranda signal oynasi o'z-o'zidan ochilishi uchun.",
                        "Sozlamalarni ochish",
                        openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, true)));
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            any = true;
            setupBox.addView(warnCard("Boshqa ilovalar ustida ko'rsatish",
                    "Signaldan \"qochib\" ketilganda ekranni qaytarish uchun kerak.",
                    "Sozlamalarni ochish",
                    openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true)));
        }

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            any = true;
            setupBox.addView(warnCard("Batareya cheklovi",
                    "Ilova uxlatib qo'yilsa signal ishlamay qolishi mumkin.",
                    "Cheklovni olib tashlash",
                    openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, true)));
        }

        setupBox.setVisibility(any ? View.VISIBLE : View.GONE);
    }

    private View.OnClickListener openSettings(final String action, final boolean withPackage) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(action);
                if (withPackage) {
                    i.setData(Uri.parse("package:" + getPackageName()));
                }
                try {
                    startActivity(i);
                } catch (RuntimeException e) {
                    Toast.makeText(MainActivity.this,
                            "Bu sozlama qurilmada topilmadi", Toast.LENGTH_SHORT).show();
                }
            }
        };
    }

    private View warnCard(String title, String body, String action,
                          View.OnClickListener onClick) {
        LinearLayout c = Ui.card(this);
        Ui.margin(c, 0, 8, 0, 0);
        c.addView(Ui.text(this, title, 15.5f, R.color.accent, true), Ui.lpMatch());
        TextView b = Ui.body(this, body);
        Ui.margin(b, 0, 3, 0, 0);
        c.addView(b);
        Button btn = Ui.ghost(this, action);
        Ui.margin(btn, 0, 10, 0, 0);
        btn.setGravity(Gravity.CENTER);
        btn.setOnClickListener(onClick);
        c.addView(btn);
        return c;
    }
}
