package uz.uygot.alarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

/** Signalni yaratish va tahrirlash. */
public class EditActivity extends Activity {

    private static final String EXTRA_ID = "id";
    private static final int REQ_CAPTURE = 21;

    private static final int[] FALLBACKS = {0, 5, 15, 30};
    private static final String[] FALLBACK_NAMES = {"Yo'q", "5 daq", "15 daq", "30 daq"};

    private Alarm alarm;
    private boolean isNew;

    private TextView timeView;
    private LinearLayout dayRow;
    private LinearLayout missionBox;
    private LinearLayout strictRow;
    private LinearLayout fallbackRow;

    public static Intent intentForNew(Context ctx) {
        return new Intent(ctx, EditActivity.class);
    }

    public static Intent intentForEdit(Context ctx, int id) {
        Intent i = new Intent(ctx, EditActivity.class);
        i.putExtra(EXTRA_ID, id);
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        int id = getIntent().getIntExtra(EXTRA_ID, -1);
        Alarm found = id >= 0 ? Store.byId(this, id) : null;
        if (found == null) {
            alarm = new Alarm();
            alarm.id = Store.nextId(this);
            alarm.days = 0x1F;  // ish kunlari
            isNew = true;
        } else {
            alarm = found;
        }

        setContentView(buildUi());
        refreshMissions();
    }

    // ---------------------------------------------------------------- UI

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(getColor(R.color.bg));

        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, Ui.dp(this, 28), pad, Ui.dp(this, 28));

        // ---- vaqt
        timeView = Ui.text(this, alarm.timeText(), 62f, R.color.ink, true);
        timeView.setGravity(Gravity.CENTER);
        timeView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime();
            }
        });
        root.addView(timeView, Ui.lpMatch());

        TextView tapHint = Ui.text(this, "vaqtni o'zgartirish uchun bosing",
                12.5f, R.color.ink_soft, false);
        tapHint.setGravity(Gravity.CENTER);
        root.addView(tapHint, Ui.lpMatch());

        // ---- kunlar
        root.addView(section("Takrorlash"));
        dayRow = Ui.row(this);
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            final TextView chip = Ui.chip(this, Alarm.DAY_SHORT[i], alarm.dayOn(i));
            LinearLayout.LayoutParams lp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.weight = 1f;
            lp.rightMargin = Ui.dp(this, i < 6 ? 6 : 0);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    alarm.toggleDay(idx);
                    Ui.setChipState(chip, alarm.dayOn(idx));
                }
            });
            dayRow.addView(chip, lp);
        }
        root.addView(dayRow, Ui.lpMatch());

        // ---- nom
        root.addView(section("Nomi (ixtiyoriy)"));
        EditText name = new EditText(this);
        name.setText(alarm.label);
        name.setHint("masalan: ishga");
        name.setSingleLine(true);
        name.setTextColor(getColor(R.color.ink));
        name.setHintTextColor(getColor(R.color.ink_soft));
        name.setTextSize(15f);
        name.setBackgroundResource(R.drawable.bg_field);
        name.setPadding(Ui.dp(this, 12), Ui.dp(this, 12),
                Ui.dp(this, 12), Ui.dp(this, 12));
        name.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                alarm.label = s.toString();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        root.addView(name, Ui.lpMatch());

        // ---- vazifalar
        root.addView(section("Vazifalar — tartib bilan bajariladi"));
        missionBox = Ui.column(this);
        root.addView(missionBox, Ui.lpMatch());

        Button addMission = Ui.ghost(this, "+  Vazifa qo'shish");
        Ui.margin(addMission, 0, 10, 0, 0);
        addMission.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickMission();
            }
        });
        root.addView(addMission);

        // ---- qattiqlik
        root.addView(section("Tanish qattiqligi"));
        strictRow = Ui.row(this);
        for (int i = 0; i < Alarm.STRICT_NAMES.length; i++) {
            final int idx = i;
            final TextView chip = Ui.chip(this, Alarm.STRICT_NAMES[i], alarm.strictness == i);
            LinearLayout.LayoutParams lp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.weight = 1f;
            lp.rightMargin = Ui.dp(this, i < Alarm.STRICT_NAMES.length - 1 ? 6 : 0);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    alarm.strictness = idx;
                    syncRow(strictRow, idx);
                }
            });
            strictRow.addView(chip, lp);
        }
        root.addView(strictRow, Ui.lpMatch());
        TextView strictHint = Ui.text(this,
                "Qattiqroq — aldash qiyinroq, lekin tanimay qolishi ham mumkin.",
                12.5f, R.color.ink_soft, false);
        Ui.margin(strictHint, 0, 6, 0, 0);
        root.addView(strictHint);

        // ---- zaxira chiqish
        root.addView(section("Zaxira chiqish"));
        fallbackRow = Ui.row(this);
        for (int i = 0; i < FALLBACKS.length; i++) {
            final int idx = i;
            final TextView chip = Ui.chip(this, FALLBACK_NAMES[i],
                    alarm.fallbackMin == FALLBACKS[i]);
            LinearLayout.LayoutParams lp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.weight = 1f;
            lp.rightMargin = Ui.dp(this, i < FALLBACKS.length - 1 ? 6 : 0);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    alarm.fallbackMin = FALLBACKS[idx];
                    syncRow(fallbackRow, idx);
                }
            });
            fallbackRow.addView(chip, lp);
        }
        root.addView(fallbackRow, Ui.lpMatch());
        TextView fbHint = Ui.text(this,
                "Kamera ishlamay qolsa, shuncha vaqtdan keyin uzun kodni qo'lda "
                        + "terib o'chirish imkoni ochiladi.",
                12.5f, R.color.ink_soft, false);
        Ui.margin(fbHint, 0, 6, 0, 0);
        root.addView(fbHint);

        // ---- tugmalar
        Button test = Ui.ghost(this, "Hozir sinab ko'rish");
        Ui.margin(test, 0, 22, 0, 0);
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testNow();
            }
        });
        root.addView(test);

        Button save = Ui.primary(this, "Saqlash");
        Ui.margin(save, 0, 10, 0, 0);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save(true);
            }
        });
        root.addView(save);

        if (!isNew) {
            Button del = Ui.ghost(this, "Signalni o'chirish");
            del.setTextColor(getColor(R.color.bad));
            Ui.margin(del, 0, 10, 0, 0);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Scheduler.cancel(EditActivity.this, alarm);
                    Store.delete(EditActivity.this, alarm);
                    setResult(RESULT_OK);
                    finish();
                }
            });
            root.addView(del);
        }

        sv.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    private View section(String s) {
        TextView t = Ui.sectionLabel(this, s);
        Ui.margin(t, 0, 22, 0, 8);
        return t;
    }

    private void syncRow(LinearLayout row, int selected) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (v instanceof TextView) {
                Ui.setChipState((TextView) v, i == selected);
            }
        }
    }

    private void pickTime() {
        TimePickerDialog d = new TimePickerDialog(this,
                new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker view, int h, int m) {
                        alarm.hour = h;
                        alarm.minute = m;
                        timeView.setText(alarm.timeText());
                    }
                }, alarm.hour, alarm.minute, true);
        d.show();
    }

    // ----------------------------------------------------------- vazifalar

    private void refreshMissions() {
        missionBox.removeAllViews();

        if (alarm.missions.isEmpty()) {
            TextView t = Ui.body(this,
                    "Vazifa qo'shilmagan. Kamida bitta vazifa kerak — aks holda "
                            + "signal faqat zaxira kod bilan o'chadi.");
            Ui.margin(t, 0, 4, 0, 0);
            missionBox.addView(t);
            return;
        }

        for (int i = 0; i < alarm.missions.size(); i++) {
            missionBox.addView(missionRow(i));
        }
    }

    private View missionRow(final int index) {
        final Mission m = alarm.missions.get(index);
        final boolean ready = m.hasRefs(this);

        LinearLayout card = Ui.card(this);
        Ui.margin(card, 0, 8, 0, 0);

        LinearLayout head = Ui.row(this);
        TextView num = Ui.text(this, (index + 1) + ".", 15f, R.color.accent, true);
        num.setLayoutParams(Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.margin(num, 0, 0, 8, 0);
        head.addView(num);
        TextView name = Ui.text(this, m.label, 16f, R.color.ink, true);
        LinearLayout.LayoutParams nlp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.weight = 1f;
        head.addView(name, nlp);
        card.addView(head, Ui.lpMatch());

        TextView st = Ui.text(this,
                ready ? "✓ " + m.refCount(this) + " ta namuna olingan"
                        : "✗ namuna olinmagan",
                13f, ready ? R.color.ok : R.color.bad, false);
        Ui.margin(st, 0, 6, 0, 0);
        card.addView(st);

        LinearLayout row = Ui.row(this);
        Ui.margin(row, 0, 10, 0, 0);

        Button shoot = Ui.ghost(this, ready ? "Qayta olish" : "Namuna olish");
        LinearLayout.LayoutParams lp1 = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.weight = 1f;
        lp1.rightMargin = Ui.dp(this, 8);
        shoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(CaptureActivity.intentFor(EditActivity.this, m,
                        CaptureActivity.MODE_CAPTURE, alarm.threshold()), REQ_CAPTURE);
            }
        });
        row.addView(shoot, lp1);

        Button test = Ui.ghost(this, "Sinash");
        LinearLayout.LayoutParams lp2 = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.weight = 1f;
        lp2.rightMargin = Ui.dp(this, 8);
        test.setEnabled(ready);
        test.setAlpha(ready ? 1f : 0.4f);
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(CaptureActivity.intentFor(EditActivity.this, m,
                        CaptureActivity.MODE_TEST, alarm.threshold()));
            }
        });
        row.addView(test, lp2);

        Button del = Ui.ghost(this, "✕");
        del.setTextColor(getColor(R.color.bad));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                java.io.File f = m.refFile(EditActivity.this);
                if (f.isFile()) {
                    f.delete();
                }
                alarm.missions.remove(index);
                refreshMissions();
            }
        });
        row.addView(del, Ui.lp(Ui.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(row);
        return card;
    }

    private void pickMission() {
        if (alarm.missions.size() >= 3) {
            toast("Ko'pi bilan 3 ta vazifa");
            return;
        }
        final String[] items = new String[Mission.PRESETS.length + 1];
        System.arraycopy(Mission.PRESETS, 0, items, 0, Mission.PRESETS.length);
        items[items.length - 1] = "Boshqa…";

        new AlertDialog.Builder(this)
                .setTitle("Qanday vazifa?")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == items.length - 1) {
                            askCustomMission();
                        } else {
                            addMission(items[which]);
                        }
                    }
                })
                .show();
    }

    private void askCustomMission() {
        final EditText in = new EditText(this);
        in.setHint("masalan: balkon eshigi");
        in.setSingleLine(true);
        int p = Ui.dp(this, 18);
        LinearLayout box = Ui.column(this);
        box.setPadding(p, p / 2, p, 0);
        box.addView(in, Ui.lpMatch());

        new AlertDialog.Builder(this)
                .setTitle("Vazifa nomi")
                .setView(box)
                .setNegativeButton("Bekor", null)
                .setPositiveButton("Qo'shish", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String s = in.getText().toString().trim();
                        if (!s.isEmpty()) {
                            addMission(s);
                        }
                    }
                })
                .show();
    }

    private void addMission(String label) {
        Mission m = Mission.create(label);
        alarm.missions.add(m);
        refreshMissions();
        // darhol namuna olishga o'tamiz — eng ko'p unutiladigan qadam shu
        startActivityForResult(CaptureActivity.intentFor(this, m,
                CaptureActivity.MODE_CAPTURE, alarm.threshold()), REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CAPTURE) {
            refreshMissions();
        }
    }

    // -------------------------------------------------------------- saqlash

    private void save(boolean close) {
        Store.put(this, alarm);
        Scheduler.schedule(this, alarm);
        if (close) {
            setResult(RESULT_OK);
            toast(alarm.enabled
                    ? "Saqlandi — " + Scheduler.nextSummary(this)
                    : "Saqlandi");
            finish();
        }
    }

    private void testNow() {
        if (alarm.missions.isEmpty()) {
            toast("Avval vazifa qo'shing");
            return;
        }
        save(false);

        Intent svc = new Intent(this, AlarmService.class);
        svc.setAction(AlarmService.ACTION_START);
        svc.putExtra(Scheduler.EXTRA_ID, alarm.id);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(svc);
        } else {
            startService(svc);
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
