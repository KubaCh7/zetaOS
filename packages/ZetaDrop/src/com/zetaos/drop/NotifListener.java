package com.zetaos.drop;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Hands notifications (messages, calls, timers) to the drop. */
public class NotifListener extends NotificationListenerService {
    /** Connected listener, used by quick settings for notifications and Do Not Disturb. */
    static NotifListener instance;

    @Override
    public void onListenerConnected() {
        instance = this;
        BootReceiver.start(this); // the system holds us now, so the drop may start
    }

    @Override public void onListenerDisconnected() { instance = null; }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap ranking) {
        DropService s = DropService.instance;
        if (s != null && sbn != null) s.onNotificationPosted(sbn, ranking);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        DropService s = DropService.instance;
        if (s != null && sbn != null) s.onNotificationRemoved(sbn);
    }
}
