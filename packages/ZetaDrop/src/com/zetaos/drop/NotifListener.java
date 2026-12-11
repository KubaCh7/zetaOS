package com.zetaos.drop;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Hands notifications (messages, calls, timers) to the drop. */
public class NotifListener extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        DropService s = DropService.instance;
        if (s != null) s.onNotificationPosted(sbn);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        DropService s = DropService.instance;
        if (s != null) s.onNotificationRemoved(sbn);
    }
}
