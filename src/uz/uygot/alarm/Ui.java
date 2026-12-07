package uz.uygot.alarm;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Ko'rinishlarni kod orqali yasash uchun kichik yordamchilar.
 * XML layout fayllari ishlatilmaydi — ilova shunday ixchamroq.
 */
public final class Ui {

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpMatch() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackgroundResource(R.drawable.bg_card);
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static TextView text(Context c, String s, float sizeSp, int colorRes, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(c.getColor(colorRes));
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    public static TextView title(Context c, String s) {
        return text(c, s, 22f, R.color.ink, true);
    }

    public static TextView body(Context c, String s) {
        return text(c, s, 14.5f, R.color.ink_soft, false);
    }

    public static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 11.5f, R.color.ink_soft, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    public static Button primary(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFF10131A);
        b.setBackgroundResource(R.drawable.bg_btn_primary);
        b.setStateListAnimator(null);
        b.setElevation(0);
        int p = dp(c, 14);
        b.setPadding(p, p, p, p);
        return b;
    }

    public static Button ghost(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15f);
        b.setTextColor(c.getColor(R.color.ink));
        b.setBackgroundResource(R.drawable.bg_btn_ghost);
        b.setStateListAnimator(null);
        b.setElevation(0);
        int p = dp(c, 13);
        b.setPadding(p, p, p, p);
        return b;
    }

    public static TextView chip(Context c, String s, boolean on) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(13.5f);
        t.setGravity(Gravity.CENTER);
        setChipState(t, on);
        int px = dp(c, 14);
        int py = dp(c, 9);
        t.setPadding(px, py, px, py);
        return t;
    }

    public static void setChipState(TextView t, boolean on) {
        Context c = t.getContext();
        t.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip);
        t.setTextColor(on ? 0xFF10131A : c.getColor(R.color.ink));
        t.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    public static View spacer(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));
        return v;
    }

    /**
     * Ko'rinishga chekka qo'shadi. Mavjud o'lchamlar saqlanadi; hali
     * LayoutParams bo'lmasa, eni MATCH_PARENT qilib olinadi.
     *
     * Diqqat: shundan keyin addView'ga alohida LayoutParams bermaslik kerak —
     * aks holda chekka yo'qoladi.
     */
    public static void margin(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        LinearLayout.LayoutParams lp;
        if (p instanceof LinearLayout.LayoutParams) {
            lp = (LinearLayout.LayoutParams) p;
        } else if (p != null) {
            lp = new LinearLayout.LayoutParams(p.width, p.height);
        } else {
            lp = lpMatch();
        }
        Context c = v.getContext();
        lp.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        v.setLayoutParams(lp);
    }
}
