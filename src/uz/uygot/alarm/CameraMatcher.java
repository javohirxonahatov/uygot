package uz.uygot.alarm;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Orqa kamerani ochadi, oqimni ekranga chiqaradi va har bir kadrdan
 * {@link Descriptor} hisoblaydi.
 *
 * Kadrlar tahlili alohida oqimda bajariladi — {@link Listener#onFrame}
 * UI oqimida EMAS chaqiriladi.
 */
public class CameraMatcher {

    public interface Listener {
        /** Fon oqimida chaqiriladi. */
        void onFrame(Descriptor d);

        /** UI oqimida chaqiriladi. */
        void onCameraError(String message);
    }

    /** Kadrlar orasidagi eng kichik oraliq — protsessorni ortiqcha qizdirmaslik uchun. */
    private static final long MIN_INTERVAL_MS = 110;

    private final Context ctx;
    private final AspectTextureView view;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());

    private HandlerThread bgThread;
    private Handler bg;
    private CameraDevice device;
    private CameraCaptureSession session;
    private CaptureRequest.Builder request;
    private ImageReader reader;
    private Surface previewSurface;

    private Size previewSize;
    private Size analysisSize;
    private int sensorOrientation = 90;
    private boolean flashAvailable;
    private boolean torchOn;
    private boolean opening;
    private boolean closed = true;
    private long lastFrameAt;

    public CameraMatcher(Context ctx, AspectTextureView view, Listener listener) {
        this.ctx = ctx;
        this.view = view;
        this.listener = listener;
    }

    public boolean hasTorch() {
        return flashAvailable;
    }

    public boolean isTorchOn() {
        return torchOn;
    }

    // --------------------------------------------------------------- ochish

    public void open() {
        if (!closed) {
            return;
        }
        closed = false;

        bgThread = new HandlerThread("uygot-cam");
        bgThread.start();
        bg = new Handler(bgThread.getLooper());

        if (view.isAvailable()) {
            openCamera();
        } else {
            view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                    openCamera();
                }

                @Override
                public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
                }

                @Override
                public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(SurfaceTexture st) {
                }
            });
        }
    }

    private void openCamera() {
        if (closed || opening || device != null) {
            return;
        }
        if (ctx.checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            fail("Kameraga ruxsat berilmagan");
            return;
        }

        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) {
            fail("Kamera xizmati topilmadi");
            return;
        }

        try {
            String id = pickCamera(cm);
            if (id == null) {
                fail("Orqa kamera topilmadi");
                return;
            }

            CameraCharacteristics cc = cm.getCameraCharacteristics(id);
            StreamConfigurationMap map =
                    cc.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                fail("Kamera formatlarini o'qib bo'lmadi");
                return;
            }

            Integer so = cc.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = so != null ? so : 90;
            Boolean fa = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            flashAvailable = fa != null && fa;

            analysisSize = chooseAnalysis(map.getOutputSizes(ImageFormat.YUV_420_888));
            previewSize = choosePreview(map.getOutputSizes(SurfaceTexture.class), analysisSize);
            if (analysisSize == null || previewSize == null) {
                fail("Kamera o'lchamlari mos kelmadi");
                return;
            }

            final int aw = previewSize.getWidth();
            final int ah = previewSize.getHeight();
            main.post(new Runnable() {
                @Override
                public void run() {
                    // Portret rejimida sensor gorizontal — nisbatni almashtiramiz
                    if (sensorOrientation == 90 || sensorOrientation == 270) {
                        view.setAspectRatio(ah, aw);
                    } else {
                        view.setAspectRatio(aw, ah);
                    }
                }
            });

            reader = ImageReader.newInstance(analysisSize.getWidth(),
                    analysisSize.getHeight(), ImageFormat.YUV_420_888, 2);
            reader.setOnImageAvailableListener(onImage, bg);

            opening = true;
            cm.openCamera(id, stateCallback, bg);
        } catch (CameraAccessException e) {
            fail("Kamerani ochib bo'lmadi: " + e.getMessage());
        } catch (SecurityException e) {
            fail("Kameraga ruxsat berilmagan");
        } catch (IllegalArgumentException e) {
            fail("Kamera xatosi: " + e.getMessage());
        }
    }

    private String pickCamera(CameraManager cm) throws CameraAccessException {
        String[] ids = cm.getCameraIdList();
        String fallback = null;
        for (int i = 0; i < ids.length; i++) {
            CameraCharacteristics cc = cm.getCameraCharacteristics(ids[i]);
            Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
            if (fallback == null) {
                fallback = ids[i];
            }
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                return ids[i];
            }
        }
        return fallback;
    }

    private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(CameraDevice cam) {
            opening = false;
            device = cam;
            if (closed) {
                cam.close();
                device = null;
                return;
            }
            startSession();
        }

        @Override
        public void onDisconnected(CameraDevice cam) {
            opening = false;
            cam.close();
            device = null;
        }

        @Override
        public void onError(CameraDevice cam, int error) {
            opening = false;
            cam.close();
            device = null;
            fail("Kamera xatosi (kod " + error + ")");
        }
    };

    @SuppressWarnings("deprecation")
    private void startSession() {
        SurfaceTexture st = view.getSurfaceTexture();
        if (st == null || device == null || reader == null) {
            return;
        }
        st.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
        previewSurface = new Surface(st);

        try {
            request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(previewSurface);
            request.addTarget(reader.getSurface());

            List<Surface> outputs = new ArrayList<Surface>();
            outputs.add(previewSurface);
            outputs.add(reader.getSurface());

            device.createCaptureSession(outputs, new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    if (closed) {
                        return;
                    }
                    session = s;
                    applyRequest();
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                    fail("Kamera seansini ochib bo'lmadi");
                }
            }, bg);
        } catch (CameraAccessException e) {
            fail("Kamera xatosi: " + e.getMessage());
        } catch (IllegalStateException e) {
            fail("Kamera band");
        }
    }

    private void applyRequest() {
        if (session == null || request == null) {
            return;
        }
        request.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
        request.set(CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        request.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
        request.set(CaptureRequest.FLASH_MODE,
                torchOn ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
        try {
            session.setRepeatingRequest(request.build(), null, bg);
        } catch (CameraAccessException e) {
            fail("Oqimni boshlab bo'lmadi");
        } catch (IllegalStateException ignored) {
            // seans yopilgan
        }
    }

    public void setTorch(boolean on) {
        torchOn = on && flashAvailable;
        if (bg != null) {
            bg.post(new Runnable() {
                @Override
                public void run() {
                    applyRequest();
                }
            });
        }
    }

    // --------------------------------------------------------------- kadrlar

    private final ImageReader.OnImageAvailableListener onImage =
            new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    Image img = null;
                    try {
                        img = r.acquireLatestImage();
                        if (img == null) {
                            return;
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastFrameAt < MIN_INTERVAL_MS) {
                            return;
                        }
                        lastFrameAt = now;

                        Descriptor d = fromImage(img);
                        if (d != null && listener != null && !closed) {
                            listener.onFrame(d);
                        }
                    } catch (IllegalStateException ignored) {
                        // bufer to'lgan — keyingi kadrni kutamiz
                    } finally {
                        if (img != null) {
                            img.close();
                        }
                    }
                }
            };

    /** YUV_420_888 kadridan zich massivlar ajratib, barmoq izini hisoblaydi. */
    private static Descriptor fromImage(Image img) {
        Image.Plane[] p = img.getPlanes();
        if (p.length < 3) {
            return null;
        }
        int w = img.getWidth();
        int h = img.getHeight();

        byte[] y = plane(p[0], w, h);
        int cw = w / 2;
        int ch = h / 2;
        byte[] u = plane(p[1], cw, ch);
        byte[] v = plane(p[2], cw, ch);

        return Descriptor.build(y, w, h, u, v, cw, ch);
    }

    /** Bitta tekislikni rowStride/pixelStride'ni hisobga olib zich massivga ko'chiradi. */
    private static byte[] plane(Image.Plane pl, int w, int h) {
        ByteBuffer buf = pl.getBuffer();
        int rowStride = pl.getRowStride();
        int pixStride = pl.getPixelStride();
        byte[] out = new byte[w * h];
        int limit = buf.limit();

        for (int row = 0; row < h; row++) {
            int base = row * rowStride;
            int dst = row * w;
            if (pixStride == 1) {
                int len = Math.min(w, limit - base);
                if (len <= 0) {
                    break;
                }
                int saved = buf.position();
                buf.position(base);
                buf.get(out, dst, len);
                buf.position(saved);
            } else {
                for (int col = 0; col < w; col++) {
                    int idx = base + col * pixStride;
                    if (idx >= limit) {
                        break;
                    }
                    out[dst + col] = buf.get(idx);
                }
            }
        }
        return out;
    }

    // --------------------------------------------------------------- o'lchamlar

    /** Tahlil uchun kichik kadr — 480x360 atrofida yetarli va tez. */
    private static Size chooseAnalysis(Size[] sizes) {
        if (sizes == null || sizes.length == 0) {
            return null;
        }
        Size best = null;
        long bestCost = Long.MAX_VALUE;
        for (int i = 0; i < sizes.length; i++) {
            Size s = sizes[i];
            if (s.getWidth() < 160 || s.getHeight() < 120) {
                continue;
            }
            if (s.getWidth() > 1300) {
                continue;
            }
            long area = (long) s.getWidth() * s.getHeight();
            long cost = Math.abs(area - 480L * 360);
            // 4:3 ga yaqinlikni rag'batlantiramiz
            double ar = (double) s.getWidth() / s.getHeight();
            cost += (long) (Math.abs(ar - 4.0 / 3.0) * 400000);
            if (cost < bestCost) {
                bestCost = cost;
                best = s;
            }
        }
        return best != null ? best : sizes[0];
    }

    /** Ko'rinish uchun: tahlil kadri bilan bir xil nisbatdagi, 1280 gacha eng kattasi. */
    private static Size choosePreview(Size[] sizes, Size analysis) {
        if (sizes == null || sizes.length == 0 || analysis == null) {
            return analysis;
        }
        double target = (double) analysis.getWidth() / analysis.getHeight();
        Size best = null;
        long bestArea = -1;
        for (int i = 0; i < sizes.length; i++) {
            Size s = sizes[i];
            if (s.getWidth() > 1280 || s.getHeight() > 1280) {
                continue;
            }
            double ar = (double) s.getWidth() / s.getHeight();
            if (Math.abs(ar - target) > 0.03) {
                continue;
            }
            long area = (long) s.getWidth() * s.getHeight();
            if (area > bestArea) {
                bestArea = area;
                best = s;
            }
        }
        return best != null ? best : analysis;
    }

    // --------------------------------------------------------------- yopish

    public void close() {
        if (closed) {
            return;
        }
        closed = true;

        if (session != null) {
            try {
                session.close();
            } catch (RuntimeException ignored) {
                // e'tiborsiz
            }
            session = null;
        }
        if (device != null) {
            device.close();
            device = null;
        }
        if (reader != null) {
            reader.close();
            reader = null;
        }
        if (previewSurface != null) {
            previewSurface.release();
            previewSurface = null;
        }
        request = null;
        torchOn = false;

        if (bgThread != null) {
            bgThread.quitSafely();
            bgThread = null;
            bg = null;
        }
    }

    private void fail(final String msg) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) {
                    listener.onCameraError(msg);
                }
            }
        });
    }
}
