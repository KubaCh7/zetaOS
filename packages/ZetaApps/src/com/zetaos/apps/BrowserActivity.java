package com.zetaos.apps;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

/** Przeglądarka: an address pill, the page and a glass bar with back, forward, reload and home. */
public class BrowserActivity extends Activity {
    private static final String HOME = "https://duckduckgo.com/";
    private WebView web;
    private EditText bar;
    private ProgressBar progress;
    private float dp;

    private int px(float v) { return Math.round(v * dp); }

    private ImageView lockIcon;
    private int tabSel;
    private final java.util.List<ImageView> tabIcons = new java.util.ArrayList<>();
    private final java.util.List<FrameLayout> tabCells = new java.util.ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        getWindow().setBackgroundDrawable(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {Glass.page(this),
                new android.graphics.drawable.ColorDrawable(0xBD000000)}));
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setFitsSystemWindows(true);

        // the address: lock, the address itself, and nothing else, as in the mockup
        LinearLayout addr = new LinearLayout(this);
        addr.setGravity(Gravity.CENTER_VERTICAL);
        addr.setBackground(pill(0x24FFFFFF, 24));
        addr.setPadding(px(16), 0, px(16), 0);
        lockIcon = new ImageView(this);
        android.graphics.drawable.Drawable ld = getDrawable(R.drawable.g_lock).mutate();
        ld.setTint(0xFFF2D18F);
        lockIcon.setImageDrawable(ld);
        addr.addView(lockIcon, new LinearLayout.LayoutParams(px(18), px(18)));
        bar = new EditText(this);
        bar.setSingleLine(true);
        bar.setHint(L.t("Szukaj lub wpisz adres", "Search or type an address"));
        bar.setHintTextColor(0xFF8E8E93);
        bar.setTextColor(Color.WHITE);
        bar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        bar.setBackground(null);
        bar.setPadding(px(10), 0, 0, 0);
        bar.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO);
        bar.setOnEditorActionListener((v, a, e) -> { go(bar.getText().toString()); return true; });
        addr.addView(bar, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, px(48));
        al.setMargins(px(16), px(12), px(16), px(8));
        col.addView(addr, al);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.getProgressDrawable().setTint(0xFFF2D18F);
        col.addView(progress, new LinearLayout.LayoutParams(-1, px(3)));

        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView v, String url, Bitmap f) { bar.setText(url == null ? "" : url.replaceFirst("^https?://", "")); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                if ("http".equals(sc) || "https".equals(sc)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (RuntimeException ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) { progress.setProgress(p); progress.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE); }
        });
        col.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));

        // the floating bar: start, search, pages, bookmarks
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(px(8), px(8), px(8), px(8));
        android.graphics.drawable.GradientDrawable tb = new android.graphics.drawable.GradientDrawable();
        tb.setColor(0xEB0E0E11);
        tb.setCornerRadius(px(32));
        tb.setStroke(Math.max(1, px(1)), 0x1FFFFFFF);
        tools.setBackground(tb);
        int[] icons = {R.drawable.g_apps, R.drawable.g_search, R.drawable.g_tabs, R.drawable.g_heart};
        Runnable[] acts = {() -> go(HOME), () -> { bar.requestFocus(); bar.selectAll(); ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(bar, 0); },
            this::history, this::bookmarks};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            FrameLayout cell = new FrameLayout(this);
            ImageView ic = new ImageView(this);
            ic.setImageDrawable(getDrawable(icons[i]).mutate());
            cell.addView(ic, new FrameLayout.LayoutParams(px(24), px(24), Gravity.CENTER));
            cell.setOnClickListener(v -> { select(idx); acts[idx].run(); });
            tools.addView(cell, new LinearLayout.LayoutParams(0, px(48), 1f));
            tabCells.add(cell);
            tabIcons.add(ic);
        }
        select(0);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, px(64));
        tl.setMargins(px(16), px(8), px(16), px(16));
        col.addView(tools, tl);
        setContentView(col);
        Uri d = getIntent().getData();
        go(d != null ? d.toString() : HOME);
    }

    private void select(int i) {
        tabSel = i;
        for (int k = 0; k < tabCells.size(); k++) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[] {0xFFF0D79E, 0xFFA8844F});
            g.setCornerRadius(px(24));
            tabCells.get(k).setBackground(k == i ? g : null);
            tabIcons.get(k).getDrawable().mutate().setTint(k == i ? 0xFF1F170A : 0xFFF2D18F);
        }
    }

    private void history() {
        android.webkit.WebBackForwardList h = web.copyBackForwardList();
        final String[] t = new String[h.getSize()];
        for (int i = 0; i < t.length; i++) t[i] = h.getItemAtIndex(i).getTitle() + "\n" + h.getItemAtIndex(i).getUrl();
        new android.app.AlertDialog.Builder(this).setTitle(L.t("Strony", "Pages")).setItems(t, (d, w) -> web.goBackOrForward(w - h.getCurrentIndex())).show();
    }

    private void bookmarks() {
        final android.content.SharedPreferences p = getSharedPreferences("browser", MODE_PRIVATE);
        final java.util.List<String> all = new java.util.ArrayList<>(p.getStringSet("marks", new java.util.HashSet<>()));
        java.util.Collections.sort(all);
        all.add(0, L.t("+ Dodaj tę stronę", "+ Add this page"));
        new android.app.AlertDialog.Builder(this).setTitle(L.t("Zakładki", "Bookmarks")).setItems(all.toArray(new String[0]), (d, w) -> {
            if (w == 0) {
                java.util.Set<String> n = new java.util.HashSet<>(p.getStringSet("marks", new java.util.HashSet<>()));
                if (web.getUrl() != null) n.add(web.getUrl());
                p.edit().putStringSet("marks", n).apply();
            } else go(all.get(w));
        }).show();
    }

    private android.graphics.drawable.GradientDrawable pill(int color, float r) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(r));
        g.setStroke(Math.max(1, px(1)), 0x1FFFFFFF);
        return g;
    }

    private ImageView tool(int res, Runnable r) {
        ImageView v = new ImageView(this);
        android.graphics.drawable.Drawable d = getDrawable(res).mutate();
        d.setTint(0xFFF2D18F);
        v.setImageDrawable(d);
        v.setPadding(px(14), px(14), px(14), px(14));
        v.setOnClickListener(x -> r.run());
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1f));
        return v;
    }

    /** An address, a bare word or a search: the right page for each. */
    private void go(String in) {
        String t = in == null ? "" : in.trim();
        if (t.isEmpty()) return;
        String url;
        if (t.contains(" ") || (!t.contains(".") && !t.startsWith("http"))) url = HOME + "?q=" + Uri.encode(t);
        else url = t.startsWith("http") ? t : "https://" + t;
        web.loadUrl(url);
        bar.clearFocus();
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(bar.getWindowToken(), 0);
    }

    @Override
    public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_BACK && web.canGoBack()) { web.goBack(); return true; }
        return super.onKeyDown(k, e);
    }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
