package uz.uygot.alarm;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Signal ekrani. Vazifa kameraga ko'rsatilmaguncha yopilmaydi.
 *
 * Orqaga tugmasi, tovush tugmalari va "yopish" harakatlari bloklanadi.
 * Agar foydalanuvchi baribir ilovadan chiqib ketsa, {@link AlarmService}
 * ichidagi qo'riqchi ekranni qaytarib ochadi — ovoz esa umuman to'xtamaydi.
 */
public class RingActivity extends Activity implements CameraMatcher.Listener {

    /** Mos kelish shu qadar davom etsa, vazifa bajarilgan hisoblanadi. */
    private static final long SUSTAIN_MS = 900;
    /** Qorong'ida chiroqni avtomatik yoqish uchun kutish vaqti. */
    private static final long DARK_MS = 1500;
    private static final float DARK_LUM = 42f;

    private static volatile boolean visible;

    private final Handler ui = new Handler(Looper.getMainLooper());

    private Alarm alarm;
    private int step;
    private List<Descriptor> refs = new ArrayList<Descriptor>();

    private TextView clock;
    private TextView dateLine;
    private TextView missionText;
    private TextView stepText;
    private TextView scoreText;
    private TextView statusText;
    private View scoreBar;
    private View scoreTrack;
    private FrameLayout camHolder;
    private AspectTextureView preview;
    private Button torchBtn;
    private Button fallbackBtn;
    private LinearLayout root;

    private CameraMatcher cam;
    private long passStart;
    private long darkSince;
    private boolean advancing;
    private boolean finished;
    private String challenge;

    public static boolean isVisible() {
        return visible;
    }

    public static Intent intentFor(Context ctx, int alarmId) {
        Intent i = new Intent(ctx, RingActivity.class);
        i.putExtra(Scheduler.EXTRA_ID, alarmId);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        return i;
    }

    // ------------------------------------------------------------- hayot

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setupWindow();

        int id = getIntent().getIntExtra(Scheduler.EXTRA_ID, AlarmService.ringingAlarmId());
        alarm = Store.byId(this, id);
        if (alarm == null || !AlarmService.isRinging()) {
            finish();
            return;
        }

        setContentView(buildUi());
        loadStep();
        tick.run();

        if (alarm.fallbackMin > 0) {
            ui.postDelayed(showFallback, alarm.fallbackMin * 60000L);
        }

        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            statusText.setText("Kameraga ruxsat yo'q — zaxira chiqishdan foydalaning");
            openChallenge();
        }
    }

    @SuppressWarnings("deprecation")
    private void setupWindow() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km != null) {
                km.requestDismissKeyguard(this, null);
            }
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }
        // Ekranni to'liq yoritamiz — uyquda bo'lgan odam uchun muhim
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 1.0f;
        getWindow().setAttributes(lp);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (alarm == null || preview == null) {
            finish();
            return;
        }
        visible = true;
        if (!AlarmService.isRinging() && !finished) {
            finish();
            return;
        }
        openCamera();
    }

    @Override
    protected void onPause() {
        visible = false;
        closeCamera();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        visible = false;
        ui.removeCallbacksAndMessages(null);
        closeCamera();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- UI

    private View buildUi() {
        root = Ui.column(this);
        root.setBackgroundColor(getColor(R.color.ring_bg));
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, Ui.dp(this, 26), pad, pad);

        clock = Ui.text(this, "", 54f, R.color.ink, true);
        clock.setLetterSpacing(-0.02f);
        root.addView(clock, Ui.lpMatch());

        dateLine = Ui.text(this, "", 14f, R.color.ink_soft, false);
        Ui.margin(dateLine, 0, 2, 0, 0);
        root.addView(dateLine);

        LinearLayout taskCard = Ui.card(this);
        Ui.margin(taskCard, 0, 18, 0, 0);
        stepText = Ui.text(this, "", 11.5f, R.color.accent, true);
        stepText.setLetterSpacing(0.09f);
        taskCard.addView(stepText, Ui.lpMatch());
        missionText = Ui.text(this, "", 21f, R.color.ink, true);
        Ui.margin(missionText, 0, 6, 0, 0);
        taskCard.addView(missionText);
        statusText = Ui.text(this, "Kamerani o'sha joyga qarating", 13.5f,
                R.color.ink_soft, false);
        Ui.margin(statusText, 0, 6, 0, 0);
        taskCard.addView(statusText);
        root.addView(taskCard);

        camHolder = new FrameLayout(this);
        camHolder.setBackgroundColor(Color.BLACK);
        preview = new AspectTextureView(this);
        camHolder.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout.LayoutParams clp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        clp.weight = 1f;
        clp.topMargin = Ui.dp(this, 14);
        root.addView(camHolder, clp);

        LinearLayout info = Ui.row(this);
        Ui.margin(info, 0, 12, 0, 0);
        TextView lbl = Ui.text(this, "Mos kelishi", 13.5f, R.color.ink_soft, false);
        LinearLayout.LayoutParams ilp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.weight = 1f;
        info.addView(lbl, ilp);
        scoreText = Ui.text(this, "0%", 15f, R.color.ink, true);
        info.addView(scoreText);
        root.addView(info);

        FrameLayout barHolder = new FrameLayout(this);
        scoreTrack = new View(this);
        scoreTrack.setBackgroundColor(getColor(R.color.line));
        barHolder.addView(scoreTrack, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8)));
        scoreBar = new View(this);
        scoreBar.setBackgroundColor(getColor(R.color.accent));
        barHolder.addView(scoreBar, new FrameLayout.LayoutParams(0, Ui.dp(this, 8)));
        LinearLayout.LayoutParams blp = Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        blp.topMargin = Ui.dp(this, 8);
        root.addView(barHolder, blp);

        LinearLayout buttons = Ui.row(this);
        Ui.margin(buttons, 0, 14, 0, 0);

        torchBtn = Ui.ghost(this, "Chiroq");
        LinearLayout.LayoutParams tlp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.weight = 1f;
        tlp.rightMargin = Ui.dp(this, 10);
        torchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleTorch();
            }
        });
        buttons.addView(torchBtn, tlp);

        fallbackBtn = Ui.ghost(this, "Zaxira chiqish");
        fallbackBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams flp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.weight = 1f;
        fallbackBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChallenge();
            }
        });
        buttons.addView(fallbackBtn, flp);

        root.addView(buttons);
        return root;
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Date now = new Date();
            clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(now));
            dateLine.setText(new SimpleDateFormat("EEEE, d MMMM", new Locale("uz"))
                    .format(now)
                    + (alarm != null && !alarm.label.isEmpty() ? "  ·  " + alarm.label : ""));
            ui.postDelayed(this, 1000);
        }
    };

    private final Runnable showFallback = new Runnable() {
        @Override
        public void run() {
            if (!finished) {
                fallbackBtn.setVisibility(View.VISIBLE);
            }
        }
    };

    // ------------------------------------------------------------ vazifa

    private void loadStep() {
        if (alarm.missions.isEmpty()) {
            missionText.setText("Vazifa belgilanmagan");
            statusText.setText("Signalni o'chirish uchun zaxira chiqishdan foydalaning");
            stepText.setText("VAZIFA YO'Q");
            openChallenge();
            return;
        }

        Mission m = alarm.missions.get(step);
        stepText.setText("VAZIFA " + (step + 1) + " / " + alarm.missions.size());
        missionText.setText(m.label);
        refs = Descriptor.loadAll(m.refFile(this));
        passStart = 0;
        advancing = false;

        if (refs.isEmpty()) {
            statusText.setText("Bu vazifa uchun namuna olinmagan — zaxira chiqish ochildi");
            fallbackBtn.setVisibility(View.VISIBLE);
        } else {
            statusText.setText("Kamerani o'sha joyga qarating va ushlab turing");
        }
    }

    /** Fon oqimida chaqiriladi. */
    @Override
    public void onFrame(Descriptor d) {
        if (finished || advancing || refs.isEmpty()) {
            return;
        }

        final double s = Descriptor.bestScore(d, refs);
        final boolean blank = d.isBlank();
        final boolean pass = !blank && s >= alarm.threshold();
        long now = System.currentTimeMillis();

        if (pass) {
            if (passStart == 0) {
                passStart = now;
            }
        } else {
            passStart = 0;
        }
        final long held = passStart == 0 ? 0 : now - passStart;
        final boolean done = held >= SUSTAIN_MS;

        // qorong'ida chiroqni o'zi yoqadi
        if (d.meanLum < DARK_LUM) {
            if (darkSince == 0) {
                darkSince = now;
            } else if (now - darkSince > DARK_MS && cam != null
                    && cam.hasTorch() && !cam.isTorchOn()) {
                cam.setTorch(true);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        torchBtn.setText("Chiroq ‧ yoniq");
                    }
                });
            }
        } else {
            darkSince = 0;
        }

        if (done) {
            advancing = true;
        }

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                paint(s, blank, pass, held);
                if (done) {
                    nextStep();
                }
            }
        });
    }

    @Override
    public void onCameraError(String message) {
        statusText.setText(message);
        fallbackBtn.setVisibility(View.VISIBLE);
    }

    private void paint(double s, boolean blank, boolean pass, long held) {
        int pct = (int) Math.round(s * 100);
        scoreText.setText(blank ? "qorong'i" : pct + "%");
        scoreText.setTextColor(getColor(pass ? R.color.ok : R.color.ink));

        int full = scoreTrack.getWidth();
        if (full > 0) {
            ViewGroup.LayoutParams lp = scoreBar.getLayoutParams();
            lp.width = (int) (full * Math.max(0, Math.min(1, s)));
            scoreBar.setLayoutParams(lp);
        }
        scoreBar.setBackgroundColor(getColor(pass ? R.color.ok : R.color.accent));

        if (pass) {
            long left = SUSTAIN_MS - held;
            statusText.setText(left > 0 ? "Shunday ushlab turing…" : "Bajarildi");
        } else if (blank) {
            statusText.setText("Juda qorong'i — chiroqni yoqing");
        } else {
            statusText.setText("Kamerani o'sha joyga qarating va ushlab turing");
        }
    }

    private void nextStep() {
        if (finished) {
            return;
        }
        if (step + 1 < alarm.missions.size()) {
            step++;
            loadStep();
            return;
        }
        done();
    }

    private void done() {
        finished = true;
        visible = false;
        ui.removeCallbacksAndMessages(null);
        closeCamera();
        AlarmService.dismiss(this);
        finish();
    }

    // ------------------------------------------------------- zaxira chiqish

    /** Kamera ishlamay qolgan holat uchun: uzun kodni qo'lda terish. */
    private void openChallenge() {
        if (challenge != null) {
            return;
        }
        challenge = randomCode();

        camHolder.removeAllViews();
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));

        box.addView(Ui.text(this, "Quyidagi kodni xatosiz tering:", 14f,
                R.color.ink_soft, false), Ui.lpMatch());

        TextView code = Ui.text(this, challenge, 25f, R.color.accent, true);
        code.setLetterSpacing(0.14f);
        Ui.margin(code, 0, 10, 0, 10);
        box.addView(code);

        final EditText input = new EditText(this);
        input.setHint("kodni shu yerga yozing");
        input.setTextColor(getColor(R.color.ink));
        input.setHintTextColor(getColor(R.color.ink_soft));
        input.setTextSize(19f);
        input.setBackgroundResource(R.drawable.bg_field);
        input.setPadding(Ui.dp(this, 12), Ui.dp(this, 12),
                Ui.dp(this, 12), Ui.dp(this, 12));
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
        box.addView(input, Ui.lpMatch());

        Button ok = Ui.primary(this, "Tasdiqlash");
        Ui.margin(ok, 0, 12, 0, 0);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String typed = input.getText().toString()
                        .replace(" ", "").replace("-", "").toUpperCase(Locale.US);
                String want = challenge.replace(" ", "").replace("-", "");
                if (typed.equals(want)) {
                    done();
                } else {
                    statusText.setText("Kod mos kelmadi — qaytadan tering");
                    challenge = null;
                    camHolder.removeAllViews();
                    openChallenge();
                }
            }
        });
        box.addView(ok);

        camHolder.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        fallbackBtn.setVisibility(View.GONE);
    }

    private static String randomCode() {
        // Chalkashtiradigan belgilar (O/0, I/1) qasddan chiqarib tashlangan
        final String abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        Random r = new Random();
        StringBuilder sb = new StringBuilder();
        for (int g = 0; g < 6; g++) {
            if (g > 0) {
                sb.append('-');
            }
            for (int i = 0; i < 4; i++) {
                sb.append(abc.charAt(r.nextInt(abc.length())));
            }
        }
        return sb.toString();
    }

    // --------------------------------------------------------------- kamera

    private void openCamera() {
        if (finished || challenge != null) {
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (cam == null) {
            cam = new CameraMatcher(this, preview, this);
        }
        cam.open();
    }

    private void closeCamera() {
        if (cam != null) {
            cam.close();
            cam = null;
        }
    }

    private void toggleTorch() {
        if (cam == null) {
            return;
        }
        if (!cam.hasTorch()) {
            statusText.setText("Bu kamerada chiroq yo'q");
            return;
        }
        boolean on = !cam.isTorchOn();
        cam.setTorch(on);
        torchBtn.setText(on ? "Chiroq ‧ yoniq" : "Chiroq");
    }

    // ---------------------------------------------------- qochishni to'sish

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int k = event.getKeyCode();
        if (k == KeyEvent.KEYCODE_VOLUME_UP
                || k == KeyEvent.KEYCODE_VOLUME_DOWN
                || k == KeyEvent.KEYCODE_VOLUME_MUTE
                || k == KeyEvent.KEYCODE_BACK
                || k == KeyEvent.KEYCODE_CAMERA
                || k == KeyEvent.KEYCODE_HEADSETHOOK
                || k == KeyEvent.KEYCODE_MEDIA_STOP
                || k == KeyEvent.KEYCODE_MEDIA_PAUSE
                || k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            return true;  // yutib yuboramiz
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Orqaga tugmasi ishlamaydi
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();
        // "Home" bosilgan bo'lsa — qo'riqchi ekranni qaytaradi
    }
}
