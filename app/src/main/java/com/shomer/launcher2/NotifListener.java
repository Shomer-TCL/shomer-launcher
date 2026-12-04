package com.shomer.launcher2;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads notifications for the dock badges and the Alerts list. Needs listener approval, which the image
 * gives (see the build notes); without it the badges are just empty.
 */
public class NotifListener extends NotificationListenerService {
    static volatile NotifListener live;
    static Runnable onChange;
    /** Tests only: stands in for the live notification list when set. */
    static List<StatusBarNotification> fake;

    @Override
    public void onListenerConnected() {
        live = this;
        changed();
    }

    @Override
    public void onListenerDisconnected() {
        live = null;
        changed();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        changed();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        changed();
    }

    private static void changed() {
        Runnable r = onChange;
        if (r != null) r.run();
    }

    /** The current clearable or visible notifications, newest first; empty without access. */
    static List<StatusBarNotification> current() {
        if (fake != null) return new ArrayList<>(fake);
        NotifListener l = live;
        if (l == null) return Collections.emptyList();
        try {
            StatusBarNotification[] a = l.getActiveNotifications();
            List<StatusBarNotification> out = new ArrayList<>();
            if (a != null) for (StatusBarNotification s : a) {
                if (s.getNotification() == null) continue;
                if ((s.getNotification().flags & android.app.Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                out.add(s);
            }
            out.sort((x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
            return out;
        } catch (SecurityException e) {
            return Collections.emptyList();
        }
    }

    static void dismiss(String key) {
        NotifListener l = live;
        if (l != null) try { l.cancelNotification(key); } catch (SecurityException ignored) {}
    }

    static void dismissAll() {
        NotifListener l = live;
        if (l != null) try { l.cancelAllNotifications(); } catch (SecurityException ignored) {}
    }

    static void snooze(String key, long ms) {
        NotifListener l = live;
        if (l != null) try { l.snoozeNotification(key, ms); } catch (SecurityException ignored) {}
    }
}
