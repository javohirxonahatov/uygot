package uz.uygot.alarm;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Vazifa uchun namuna rasmlarni olish (MODE_CAPTURE) yoki tanilishini
 * tekshirib ko'rish (MODE_TEST).
 *
 * Signal yonmasdan oldin sinab ko'rish — eng muhim qism: ertalab
 * "tanimayapti" degan holatga tushmaslik uchun.
 */
public class CaptureActivity extends Activity implements CameraMatcher.Listener {

    public static final String EXTRA_MISSION_ID = "missionId";
    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_THRESHOLD = "threshold";

    public static final int MODE_CAPTURE = 0;
    public static final int MODE_TEST = 1;

    private static final int NEED_REFS = 3;
    private static final int REQ_CAM = 41;

    private long missionId;
    private String label;
    private int mode;
    private double threshold = 0.62;

    private AspectTextureView preview;
    private TextView hint;
    private TextView counter;
    private TextView scoreText;
    private View scoreBar;
    private View scoreTrack;
    private Button shoot;
    private Button torch;

    private CameraMatcher cam;
    private volatile Descriptor latest;
    private final List<Descriptor> taken = new ArrayList<Descriptor>();
    private List<Descriptor> refs = new ArrayList<Descriptor>();
    private boolean saved;

    public static Intent intentFor(Context ctx, Mission m, int mode, double threshold) {
        Intent i = new Intent(ctx, CaptureActivity.class);
        i.putExtra(EXTRA_MISSION_ID, m.id);
        i.putExtra(EXTRA_LABEL, m.label);
        i.putExtra(EXTRA_MODE, mode);
        i.putExtra(EXTRA_THRESHOLD, threshold);
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        missionId = getIntent().getLongExtra(EXTRA_MISSION_ID, 0);
        label = getIntent().getStringExtra(EXTRA_LABEL);
        if (label == null) {
            label = "Vazifa";
        }
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_CAPTURE);
        threshold = getIntent().getDoubleExtra(EXTRA_THRESHOLD, 0.62);

        if (mode == MODE_TEST) {
            refs = Descriptor.loadAll(refFile());
        }

        setContentView(buildUi());
        updateCounter();

        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_CAM);
        }
    }

    private File refFile() {
        return new File(new File(getFilesDir(), "refs"), "m" + missionId + ".bin");
    }

    // ------------------------------------------------------------------ UI

    private View buildUi() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(getColor(R.color.bg));
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, Ui.dp(this, 28), pad, pad);

        TextView t = Ui.title(this, label);
        root.addView(t, Ui.lpMatch());

        hint = Ui.body(this, mode == MODE_CAPTURE
                ? "Telefonni o'sha joyga qarating va 3 ta namuna oling — "
                + "har safar biroz boshqacha burchakdan."
                : "Signal paytidagidek qaratib ko'ring. Ko'rsatkich yashil "
                + "bo'lsa, ertalab ham taniydi.");
        Ui.margin(hint, 0, 6, 0, 14);
        root.addView(hint);

        // kamera oynasi
        FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(Color.BLACK);
        preview = new AspectTextureView(this);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        holder.addView(preview, flp);
        LinearLayout.LayoutParams hlp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        hlp.weight = 1f;
        root.addView(holder, hlp);

        // o'xshashlik ko'rsatkichi
        LinearLayout info = Ui.row(this);
        Ui.margin(info, 0, 14, 0, 0);
        counter = Ui.text(this, "", 15f, R.color.ink, true);
        info.addView(counter, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) counter.getLayoutParams()).weight = 1f;
        scoreText = Ui.text(this, "", 15f, R.color.ink_soft, true);
        info.addView(scoreText);
        root.addView(info);

        scoreTrack = new View(this);
        scoreTrack.setBackgroundColor(getColor(R.color.line));
        LinearLayout.LayoutParams tlp = Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 6));
        tlp.setMargins(0, Ui.dp(this, 8), 0, 0);
        FrameLayout barHolder = new FrameLayout(this);
        barHolder.addView(scoreTrack, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 6)));
        scoreBar = new View(this);
        scoreBar.setBackgroundColor(getColor(R.color.accent));
        barHolder.addView(scoreBar, new FrameLayout.LayoutParams(0, Ui.dp(this, 6)));
        root.addView(barHolder, tlp);
        if (mode == MODE_CAPTURE) {
            barHolder.setVisibility(View.GONE);
        }

        // tugmalar
        LinearLayout buttons = Ui.row(this);
        Ui.margin(buttons, 0, 16, 0, 0);

        torch = Ui.ghost(this, "Chiroq");
        LinearLayout.LayoutParams blp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.weight = 1f;
        blp.rightMargin = Ui.dp(this, 10);
        torch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cam == null) {
                    return;
                }
                if (!cam.hasTorch()) {
                    toast("Bu kamerada chiroq yo'q");
                    return;
                }
                boolean on = !cam.isTorchOn();
                cam.setTorch(on);
                torch.setText(on ? "Chiroq ‧ yoniq" : "Chiroq");
            }
        });
        buttons.addView(torch, blp);

        shoot = Ui.primary(this, mode == MODE_CAPTURE ? "Olish" : "Tayyor");
        LinearLayout.LayoutParams slp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.weight = 1.4f;
        shoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mode == MODE_TEST) {
                    finish();
                } else {
                    capture();
                }
            }
        });
        buttons.addView(shoot, slp);
        root.addView(buttons);

        return root;
    }

    private void updateCounter() {
        if (mode == MODE_CAPTURE) {
            counter.setText("Olingan: " + taken.size() + " / " + NEED_REFS);
        } else {
            counter.setText(refs.isEmpty() ? "Namuna yo'q" : "Namuna: " + refs.size() + " ta");
        }
    }

    // -------------------------------------------------------------- kamera

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            if (cam == null) {
                cam = new CameraMatcher(this, preview, this);
            }
            cam.open();
        }
    }

    @Override
    protected void onPause() {
        if (cam != null) {
            cam.close();
            cam = null;
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_CAM) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                if (cam == null) {
                    cam = new CameraMatcher(this, preview, this);
                }
                cam.open();
            } else {
                toast("Kamerasiz vazifani tekshirib bo'lmaydi");
                finish();
            }
        }
    }

    /** Fon oqimida chaqiriladi. */
    @Override
    public void onFrame(Descriptor d) {
        latest = d;
        if (mode != MODE_TEST || refs.isEmpty()) {
            return;
        }
        final double s = Descriptor.bestScore(d, refs);
        final boolean blank = d.isBlank();
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                showScore(s, blank);
            }
        });
    }

    @Override
    public void onCameraError(String message) {
        toast(message);
    }

    private void showScore(double s, boolean blank) {
        int pct = (int) Math.round(s * 100);
        boolean pass = !blank && s >= threshold;
        scoreText.setText(blank ? "Juda qorong'i" : pct + "%  (kerak "
                + (int) Math.round(threshold * 100) + "%)");
        scoreText.setTextColor(getColor(pass ? R.color.ok : R.color.ink_soft));

        int full = scoreTrack.getWidth();
        if (full > 0) {
            ViewGroup.LayoutParams lp = scoreBar.getLayoutParams();
            lp.width = (int) (full * Math.max(0, Math.min(1, s)));
            scoreBar.setLayoutParams(lp);
        }
        scoreBar.setBackgroundColor(getColor(pass ? R.color.ok : R.color.accent));
    }

    // ------------------------------------------------------------- olish

    private void capture() {
        Descriptor d = latest;
        if (d == null) {
            toast("Kamera hali tayyor emas");
            return;
        }
        if (d.isBlank()) {
            toast("Kadr juda qorong'i yoki tekis — chiroqni yoqing");
            return;
        }
        taken.add(d);
        updateCounter();

        if (taken.size() >= NEED_REFS) {
            save();
        } else {
            hint.setText("Yaxshi. Endi biroz boshqa burchakdan yana oling ("
                    + (NEED_REFS - taken.size()) + " ta qoldi).");
        }
    }

    private void save() {
        try {
            Descriptor.saveAll(refFile(), taken);
            saved = true;
            setResult(RESULT_OK);
            toast("Namunalar saqlandi");
            finish();
        } catch (IOException e) {
            toast("Saqlab bo'lmadi: " + e.getMessage());
        }
    }

    @Override
    public void finish() {
        if (mode == MODE_CAPTURE && !saved) {
            setResult(RESULT_CANCELED);
        }
        super.finish();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
