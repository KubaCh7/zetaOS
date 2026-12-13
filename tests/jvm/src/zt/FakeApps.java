package zt;

import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowPackageManager;

/** Puts launcher apps into the test package manager, so the home screen has something to show. */
public final class FakeApps {
    private FakeApps() {}

    /** A typical LineageOS set: package, label. */
    public static final String[][] LINEAGE = {
        {"com.android.dialer", "Phone"}, {"com.android.messaging", "Messaging"},
        {"org.lineageos.aperture", "Camera"}, {"com.android.gallery3d", "Gallery"},
        {"com.android.deskclock", "Clock"}, {"org.lineageos.eleven", "Music"},
        {"org.lineageos.etar", "Calendar"}, {"com.zetaos.drop", "Ustawienia"},
        {"com.android.calculator2", "Calculator"}, {"com.android.contacts", "Contacts"},
        {"org.lineageos.jelly", "Browser"}, {"com.android.documentsui", "Files"},
        {"org.lineageos.recorder", "Recorder"}, {"com.android.fmradio", "FM Radio"},
        {"com.android.email", "Email"}, {"com.example.notes", "Notatki"},
        {"com.example.weather", "Pogoda"}, {"com.example.wiadomosci", "Wiadomości"},
    };

    public static ComponentName main(String pkg) { return new ComponentName(pkg, pkg + ".Main"); }

    public static void install(String[][] apps) {
        ShadowPackageManager pm = Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        for (String[] a : apps) {
            ApplicationInfo app = new ApplicationInfo();
            app.packageName = a[0];
            app.nonLocalizedLabel = a[1];
            app.flags = ApplicationInfo.FLAG_INSTALLED;
            PackageInfo pi = new PackageInfo();
            pi.packageName = a[0];
            pi.applicationInfo = app;
            pm.installPackage(pi);
            ActivityInfo ai = new ActivityInfo();
            ai.packageName = a[0];
            ai.name = a[0] + ".Main";
            ai.applicationInfo = app;
            ai.nonLocalizedLabel = a[1];
            ai.exported = true;
            pm.addOrUpdateActivity(ai);
            IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_LAUNCHER);
            pm.addIntentFilterForActivity(main(a[0]), f);
        }
    }
}
