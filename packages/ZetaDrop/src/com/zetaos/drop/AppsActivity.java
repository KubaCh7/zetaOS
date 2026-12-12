package com.zetaos.drop;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Aplikacje: defaults, then every installed app; tap one for its info page. */
public class AppsActivity extends ZetaPage {

    private LinearLayout list;
    private TextView count;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Aplikacje", "Apps"));

        LinearLayout g = group();
        linkRow(g, R.drawable.g_apps, L.t("Domyślne aplikacje", "Default apps"), null, null, false,
                () -> open(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        linkRow(g, R.drawable.g_gear, L.t("Wszystkie, także systemowe", "All, including system"), null, null, false,
                () -> open(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));

        section(L.t("Zainstalowane", "Installed"));
        list = group();
        count = text(L.t("Wczytywanie…", "Loading…"), 15, GRAY, body);
        count.setPadding(px(16), px(18), px(16), px(18));
        list.addView(count);

        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
            List<Object[]> apps = new ArrayList<>();
            HashSet<String> seen = new HashSet<>();
            for (ResolveInfo ri : ris) {
                String pkg = ri.activityInfo.packageName;
                if (!seen.add(pkg)) continue;
                apps.add(new Object[] {ri.loadLabel(pm).toString(), pkg, ri.loadIcon(pm)});
            }
            Collator col = Collator.getInstance(L.locale());
            apps.sort((a, b) -> col.compare((String) a[0], (String) b[0]));
            runOnUiThread(() -> fill(apps));
        }).start();
    }

    private void fill(List<Object[]> apps) {
        if (isDestroyed()) return;
        list.removeAllViews();
        for (Object[] a : apps) {
            String name = (String) a[0], pkg = (String) a[1];
            if (list.getChildCount() > 0) {
                View sep = new View(this);
                sep.setBackgroundColor(SEP);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                lp.leftMargin = px(64);
                list.addView(sep, lp);
            }
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(14), 0, px(14), 0);
            r.setMinimumHeight(px(58));
            r.setBackground(getDrawable(android.R.drawable.list_selector_background));
            ImageView ic = new ImageView(this);
            ic.setImageDrawable((Drawable) a[2]);
            r.addView(ic, new LinearLayout.LayoutParams(px(36), px(36)));
            TextView t = text(name, 16, Color.WHITE, medium);
            t.setSingleLine(true);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tl.leftMargin = px(14);
            r.addView(t, tl);
            r.addView(glyph(R.drawable.g_chev, CHEV), new LinearLayout.LayoutParams(px(18), px(18)));
            r.setOnClickListener(v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", pkg, null))));
            list.addView(r, fill());
        }
    }
}
