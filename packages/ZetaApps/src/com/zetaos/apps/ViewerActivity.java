package com.zetaos.apps;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One photo, full screen: swipe sideways for the next, tap for the controls. Videos open in the player. */
public class ViewerActivity extends Activity {
    private int index;
    private ImageView image;
    private TextView counter;
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private float downX;
    private boolean destroyed;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        index = getIntent().getIntExtra("index", 0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        getWindow().setStatusBarColor(0);
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(Color.BLACK);
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        f.addView(image, new FrameLayout.LayoutParams(-1, -1));
        counter = new TextView(this);
        counter.setTextColor(0xFFF2D18F);
        counter.setTextSize(14);
        counter.setPadding(0, 80, 0, 0);
        f.addView(counter, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        f.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) downX = e.getX();
            if (e.getAction() == MotionEvent.ACTION_UP) {
                float dx = e.getX() - downX;
                if (Math.abs(dx) > 120) step(dx < 0 ? 1 : -1);
                else if (GalleryActivity.videos.size() > index && GalleryActivity.videos.get(index)) play();
                else finish();
            }
            return true;
        });
        setContentView(f);
        show();
    }

    private void step(int d) {
        int n = index + d;
        if (n < 0 || n >= GalleryActivity.items.size()) return;
        index = n;
        show();
    }

    private void play() {
        startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(GalleryActivity.items.get(index), "video/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    private void show() {
        if (GalleryActivity.items.isEmpty()) { finish(); return; }
        final Uri u = GalleryActivity.items.get(index);
        counter.setText((index + 1) + " / " + GalleryActivity.items.size());
        final int w = getResources().getDisplayMetrics().widthPixels, want = index;
        pool.execute(() -> {
            try {
                Bitmap bm;
                if (GalleryActivity.videos.get(want)) {
                    bm = getContentResolver().loadThumbnail(u, new android.util.Size(w, w), null);
                } else {
                    bm = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), u),
                            (dec, info, src) -> { dec.setTargetSampleSize(Math.max(1, info.getSize().getWidth() / (w * 2))); });
                }
                final Bitmap shown = bm;
                runOnUiThread(() -> { if (!destroyed && want == index) image.setImageBitmap(shown); });
            } catch (java.io.IOException | RuntimeException e) {
                android.util.Log.w("ZetaApps", "Cannot show " + u, e);
            }
        });
    }

    @Override protected void onDestroy() { destroyed = true; pool.shutdownNow(); super.onDestroy(); }
}
