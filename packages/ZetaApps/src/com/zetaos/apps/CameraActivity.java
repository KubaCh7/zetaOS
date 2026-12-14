package com.zetaos.apps;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Aparat: a live picture, a shutter that saves a photo to the gallery, and a switch between the cameras. */
public class CameraActivity extends Activity {
    private TextureView view;
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler bg;
    private String id;
    private boolean front;
    private CameraManager cm;
    private Size preview;
    private int sensor;
    private float dp;

    private int px(float v) { return Math.round(v * dp); }

    private FrameLayout vf;
    private boolean torch;
    private ImageView thumb;
    private CaptureRequest.Builder previewReq;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {Glass.page(this),
                new android.graphics.drawable.ColorDrawable(0xBD000000)}));
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setFitsSystemWindows(true);
        col.setPadding(px(16), px(12), px(16), px(24));
        // the live picture, rounded, with the three pills and the thirds grid
        vf = new FrameLayout(this);
        vf.setBackgroundColor(0xFF0A0A0C);
        vf.setClipToOutline(true);
        vf.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(30)); }
        });
        view = new TextureView(this);
        vf.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        final View g1 = new View(this), g2 = new View(this);
        g1.setBackgroundColor(0x24FFFFFF);
        g2.setBackgroundColor(0x24FFFFFF);
        vf.addView(g1, new FrameLayout.LayoutParams(1, -1));
        vf.addView(g2, new FrameLayout.LayoutParams(1, -1));
        vf.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            ((FrameLayout.LayoutParams) g1.getLayoutParams()).leftMargin = (r - l) / 3;
            ((FrameLayout.LayoutParams) g2.getLayoutParams()).leftMargin = (r - l) * 2 / 3;
            fitPreview();
        });
        LinearLayout pills = new LinearLayout(this);
        pills.addView(pill(R.drawable.g_flash, true, v -> { torch = !torch; v.setBackground(pillBg(torch)); setIconTint(v, torch); applyPreview(); }), pillLp());
        pills.addView(pill(R.drawable.g_rotate, false, v -> flip()), pillLp());
        pills.addView(pill(R.drawable.g_sun, false, v -> { boolean on = g1.getVisibility() == View.VISIBLE; g1.setVisibility(on ? View.GONE : View.VISIBLE); g2.setVisibility(on ? View.GONE : View.VISIBLE); }), pillLp());
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        pl.setMargins(px(16), px(16), 0, 0);
        vf.addView(pills, pl);
        col.addView(vf, new LinearLayout.LayoutParams(-1, 0, 1f));
        // modes
        Segmented modes = new Segmented(this, new String[] {L.t("Wideo", "Video"), L.t("Zdjęcie", "Photo"), L.t("Portret", "Portrait"), "Pro"}, 1, px(3), px(11), 13, 0xFF8E8E93);
        android.graphics.drawable.GradientDrawable mb = new android.graphics.drawable.GradientDrawable();
        mb.setColor(0x66000000);
        mb.setCornerRadius(px(14));
        modes.setBackground(mb);
        modes.setListener(i -> { if (i != 1) { Toast.makeText(this, L.t("Tylko zdjęcia na razie", "Photos only for now"), Toast.LENGTH_SHORT).show(); modes.postDelayed(() -> modes.select(1), 300); } });
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, px(42));
        ml.topMargin = px(12);
        col.addView(modes, ml);
        // controls: last photo, shutter, the other camera
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(18), px(16), px(18), 0);
        thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        android.graphics.drawable.GradientDrawable tg = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFFF0D79E, 0xFFA8844F});
        tg.setCornerRadius(px(16));
        thumb.setBackground(tg);
        thumb.setClipToOutline(true);
        thumb.setOnClickListener(x -> startActivity(new android.content.Intent(this, GalleryActivity.class)));
        bar.addView(thumb, new LinearLayout.LayoutParams(px(54), px(54)));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        bar.addView(shutter(), new LinearLayout.LayoutParams(px(80), px(80)));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        bar.addView(round(R.drawable.g_rotate, false, this::flip), new LinearLayout.LayoutParams(px(54), px(54)));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        setContentView(col);
        cm = getSystemService(CameraManager.class);
        pickCamera();
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { open(); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
        lastPhoto();
    }

    private LinearLayout.LayoutParams pillLp() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(44), px(36));
        l.rightMargin = px(10);
        return l;
    }

    private android.graphics.drawable.GradientDrawable pillBg(boolean gold) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                gold ? new int[] {0xFFF0D79E, 0xFFA8844F} : new int[] {0x66000000, 0x66000000});
        g.setCornerRadius(px(18));
        return g;
    }

    private void setIconTint(View v, boolean gold) { ((ImageView) v).getDrawable().mutate().setTint(gold ? 0xFF1F170A : 0xFFF2D18F); }

    private ImageView pill(int res, boolean gold, View.OnClickListener c) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(getDrawable(res).mutate());
        v.setBackground(pillBg(false));
        setIconTint(v, false);
        v.setPadding(px(12), px(8), px(12), px(8));
        v.setOnClickListener(c);
        return v;
    }

    private ImageView round(int res, boolean gold, Runnable r) {
        ImageView v = new ImageView(this);
        android.graphics.drawable.Drawable d = getDrawable(res).mutate();
        d.setTint(0xFFF2D18F);
        v.setImageDrawable(d);
        v.setPadding(px(15), px(15), px(15), px(15));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0x21FFFFFF);
        v.setBackground(bg);
        v.setOnClickListener(x -> r.run());
        return v;
    }

    private View shutter() {
        FrameLayout s = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        ring.setColor(0);
        ring.setStroke(px(3), 0xFFF2D18F);
        s.setBackground(ring);
        View in = new View(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFFF0D79E, 0xFFA8844F});
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        in.setBackground(g);
        s.addView(in, new FrameLayout.LayoutParams(px(62), px(62), Gravity.CENTER));
        s.setOnClickListener(v -> capture());
        return s;
    }

    /** The preview fills the rounded frame: scaled up and cropped, never stretched. */
    private void fitPreview() {
        if (preview == null || vf == null || vf.getWidth() == 0) return;
        float ratio = preview.getWidth() / (float) preview.getHeight(); // sensor long side / short side
        int w = vf.getWidth(), h = Math.round(w * ratio);
        if (h < vf.getHeight()) { float k = vf.getHeight() / (float) h; w = Math.round(w * k); h = vf.getHeight(); }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, Gravity.CENTER);
        view.setLayoutParams(lp);
    }

    private void lastPhoto() {
        new Thread(() -> {
            try (android.database.Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, new String[] {MediaStore.MediaColumns._ID},
                    null, null, MediaStore.MediaColumns.DATE_ADDED + " DESC LIMIT 1")) {
                if (c != null && c.moveToFirst()) {
                    Uri u = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0));
                    android.graphics.Bitmap bm = getContentResolver().loadThumbnail(u, new Size(200, 200), null);
                    runOnUiThread(() -> thumb.setImageBitmap(bm));
                }
            } catch (java.io.IOException | RuntimeException ignored) { }
        }).start();
    }

    private void pickCamera() {
        try {
            for (String c : cm.getCameraIdList()) {
                Integer face = cm.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (face != null && (face == CameraCharacteristics.LENS_FACING_FRONT) == front) { id = c; return; }
            }
            id = cm.getCameraIdList()[0];
        } catch (Exception e) {
            android.util.Log.w("ZetaApps", "No camera", e);
        }
    }

    private void flip() { front = !front; close(); pickCamera(); open(); }

    @Override
    protected void onResume() {
        super.onResume();
        thread = new HandlerThread("camera");
        thread.start();
        bg = new Handler(thread.getLooper());
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.CAMERA}, 1);
            return;
        }
        if (view.isAvailable()) open();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && view.isAvailable()) open(); }

    @Override
    protected void onPause() {
        close();
        if (thread != null) { thread.quitSafely(); thread = null; }
        super.onPause();
    }

    private void close() {
        if (session != null) { session.close(); session = null; }
        if (device != null) { device.close(); device = null; }
        if (reader != null) { reader.close(); reader = null; }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void open() {
        if (id == null || device != null || bg == null || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            CameraCharacteristics ch = cm.getCameraCharacteristics(id);
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            sensor = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            Size still = best(map.getOutputSizes(ImageFormat.JPEG), 4000 * 3000, 4f / 3f);
            preview = best(map.getOutputSizes(SurfaceTexture.class), 1920 * 1080, 4f / 3f);
            reader = ImageReader.newInstance(still.getWidth(), still.getHeight(), ImageFormat.JPEG, 2);
            runOnUiThread(this::fitPreview);
            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { device = d; start(); }
                @Override public void onDisconnected(CameraDevice d) { d.close(); device = null; }
                @Override public void onError(CameraDevice d, int e) { d.close(); device = null; }
            }, bg);
        } catch (Exception e) {
            android.util.Log.w("ZetaApps", "Cannot open the camera", e);
        }
    }

    private static Size best(Size[] all, int maxPixels, float ratio) {
        Size pick = all[0];
        for (Size s : all) {
            if (s.getWidth() * s.getHeight() > maxPixels) continue;
            boolean ok = Math.abs(s.getWidth() / (float) s.getHeight() - ratio) < 0.02f;
            boolean pickOk = Math.abs(pick.getWidth() / (float) pick.getHeight() - ratio) < 0.02f;
            if (pick.getWidth() * pick.getHeight() > maxPixels || (ok && !pickOk) || (ok == pickOk && s.getWidth() * s.getHeight() > pick.getWidth() * pick.getHeight())) pick = s;
        }
        return pick;
    }

    private void start() {
        try {
            SurfaceTexture t = view.getSurfaceTexture();
            t.setDefaultBufferSize(preview.getWidth(), preview.getHeight());
            Surface s = new Surface(t);
            previewReq = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewReq.addTarget(s);
            previewReq.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            device.createCaptureSession(Arrays.asList(s, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession c) {
                    session = c;
                    applyPreview();
                }
                @Override public void onConfigureFailed(CameraCaptureSession c) { }
            }, bg);
        } catch (Exception e) {
            android.util.Log.w("ZetaApps", "Cannot start the preview", e);
        }
    }

    private void applyPreview() {
        if (session == null || previewReq == null || bg == null) return;
        try {
            previewReq.set(CaptureRequest.FLASH_MODE, torch ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            session.setRepeatingRequest(previewReq.build(), null, bg);
        } catch (Exception e) {
            android.util.Log.w("ZetaApps", "preview", e);
        }
    }

    private void capture() {
        if (device == null || session == null) return;
        try {
            CaptureRequest.Builder b = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(reader.getSurface());
            b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            int rot = front ? (sensor + 360) % 360 : sensor;
            b.set(CaptureRequest.JPEG_ORIENTATION, rot);
            reader.setOnImageAvailableListener(r -> {
                try (Image img = r.acquireLatestImage()) {
                    if (img == null) return;
                    ByteBuffer buf = img.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buf.remaining()];
                    buf.get(bytes);
                    save(bytes);
                }
            }, bg);
            session.capture(b.build(), null, bg);
        } catch (Exception e) {
            android.util.Log.w("ZetaApps", "capture", e);
        }
    }

    private void save(byte[] jpeg) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "IMG_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.ROOT).format(new java.util.Date()) + ".jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera");
        Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        try (OutputStream o = u == null ? null : getContentResolver().openOutputStream(u)) {
            if (o != null) o.write(jpeg);
            runOnUiThread(() -> Toast.makeText(this, L.t("Zapisano w Galerii", "Saved to the Gallery"), Toast.LENGTH_SHORT).show());
        } catch (java.io.IOException e) {
            android.util.Log.w("ZetaApps", "save", e);
        }
    }
}
