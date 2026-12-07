package uz.uygot.alarm;

import android.content.Context;
import android.view.TextureView;

/**
 * Kamera oqimining tomonlar nisbatini saqlaydigan TextureView.
 *
 * Shu tufayli tasvirni Matrix bilan burash shart emas: ko'rinishning o'zi
 * bufer nisbatiga moslashtiriladi va tasvir cho'zilmaydi.
 */
public class AspectTextureView extends TextureView {

    private int ratioW = 0;
    private int ratioH = 0;

    public AspectTextureView(Context ctx) {
        super(ctx);
    }

    public void setAspectRatio(int w, int h) {
        if (w < 0 || h < 0) {
            return;
        }
        ratioW = w;
        ratioH = h;
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);

        if (ratioW == 0 || ratioH == 0) {
            setMeasuredDimension(w, h);
            return;
        }

        // Berilgan joyga sig'adigan eng katta to'g'ri nisbatli to'rtburchak
        if (w * ratioH > h * ratioW) {
            setMeasuredDimension(h * ratioW / ratioH, h);
        } else {
            setMeasuredDimension(w, w * ratioH / ratioW);
        }
    }
}
