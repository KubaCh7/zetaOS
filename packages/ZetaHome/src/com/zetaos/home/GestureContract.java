package com.zetaos.home;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Message;
import android.os.RemoteException;
import android.os.UserHandle;
import android.view.SurfaceControl;

/**
 * Quickstep's "gesture nav contract" for launchers that are not Launcher3 (Android 11).
 * When the user swipes up to go home, Quickstep starts the HOME intent with a bundle that
 * names the closing app and carries a callback. Answering with the icon's place on the
 * screen makes Quickstep shrink the app window into that icon.
 *
 * HomeActivity is exported, so any app can send a fake bundle: nothing in here may throw.
 */
final class GestureContract {
    static final String EXTRA = "gesture_nav_contract_v1";
    private static final String KEY_POSITION = "gesture_nav_contract_icon_position";
    private static final String KEY_SURFACE = "gesture_nav_contract_surface_control";
    private static final String KEY_CALLBACK = "android.intent.extra.REMOTE_CALLBACK";

    final ComponentName component;
    final UserHandle user;
    private final Message callback;

    private GestureContract(ComponentName component, UserHandle user, Message callback) {
        this.component = component;
        this.user = user;
        this.callback = callback;
    }

    /** Reads the contract from a HOME intent and removes it. Null when absent or malformed. */
    static GestureContract take(Intent intent, String ownPackage) {
        try {
            if (intent == null) return null;
            Bundle b = intent.getBundleExtra(EXTRA);
            if (b == null) return null;
            intent.removeExtra(EXTRA);
            Object c = b.get(Intent.EXTRA_COMPONENT_NAME);
            Object u = b.get(Intent.EXTRA_USER);
            Object m = b.get(KEY_CALLBACK);
            if (!(c instanceof ComponentName) || !(u instanceof UserHandle) || !(m instanceof Message)) {
                return null;
            }
            if (((Message) m).replyTo == null) return null;
            if (((ComponentName) c).getPackageName().equals(ownPackage)) return null;
            return new GestureContract((ComponentName) c, (UserHandle) u, (Message) m);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Tells Quickstep where the closing window should land. May be sent more than once. */
    boolean send(RectF position, SurfaceControl surface) {
        if (position == null || position.isEmpty()) return false;
        try {
            Bundle data = new Bundle();
            data.putParcelable(KEY_POSITION, position);
            data.putParcelable(KEY_SURFACE, surface != null && surface.isValid() ? surface : null);
            Message m = Message.obtain();
            m.copyFrom(callback);
            m.setData(data);
            callback.replyTo.send(m);
            return true;
        } catch (RemoteException | RuntimeException e) {
            return false;
        }
    }
}
