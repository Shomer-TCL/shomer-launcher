package com.shomer.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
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
    static volatile Runnable onChange;
    static volatile Runnable onRemoval;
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
        // The system unbinds listeners now and then (low memory, an update); ask to be bound again.
        rebind(this);
    }

    /** Asks the system to bind the listener again; harmless when it is bound or access is off. */
    static void rebind(Context c) {
        try {
            requestRebind(new ComponentName(c, NotifListener.class));
        } catch (RuntimeException ignored) {
            // SecurityException when access isn't granted; nothing to do until it is.
        }
    }

    /** Tests only: overrides the access check when set. */
    static Boolean fakeAccess;

    /** Whether the person (or the image) granted this launcher notification access. */
    static boolean hasAccess(Context c) {
        if (fakeAccess != null) return fakeAccess;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            return nm != null && nm.isNotificationListenerAccessGranted(new ComponentName(c, NotifListener.class));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Opens what the notification opens (its contentIntent); false when it has none or it was cancelled. */
    static boolean open(Context c, StatusBarNotification s) {
        Notification n = s.getNotification();
        PendingIntent pi = n == null ? null : n.contentIntent;
        if (pi == null) return false;
        try {
            pi.send();
        } catch (PendingIntent.CanceledException e) {
            return false;
        }
        if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0 && s.isClearable()) dismiss(s.getKey());
        return true;
    }

    /** The notification's buttons (Mark as read, Reply, Call back ...), without ones that carry no intent. */
    static java.util.List<Notification.Action> actions(StatusBarNotification s) {
        java.util.List<Notification.Action> out = new ArrayList<>();
        Notification n = s.getNotification();
        if (n != null && n.actions != null) for (Notification.Action a : n.actions) {
            if (a != null && a.actionIntent != null && a.title != null) out.add(a);
        }
        return out;
    }

    /** The free-text reply box of an action, or null (a reply action has one RemoteInput that takes text). */
    static RemoteInput replyInput(Notification.Action a) {
        RemoteInput[] r = a.getRemoteInputs();
        if (r != null) for (RemoteInput i : r) if (i.getAllowFreeFormInput()) return i;
        return null;
    }

    /** Runs an action; with `reply` set, fills the action's reply box first (RemoteInput). */
    static boolean act(Context c, Notification.Action a, String reply) {
        try {
            RemoteInput in = reply == null ? null : replyInput(a);
            if (in == null) {
                a.actionIntent.send();
            } else {
                Intent fill = new Intent();
                Bundle b = new Bundle();
                b.putCharSequence(in.getResultKey(), reply);
                RemoteInput.addResultsToIntent(a.getRemoteInputs(), fill, b);
                a.actionIntent.send(c, 0, fill);
            }
            return true;
        } catch (PendingIntent.CanceledException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        changed();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        removed();
    }

    private static void removed() {
        Runnable r = onRemoval;
        if (r != null) r.run();
    }

    private static void changed() {
        Runnable r = onChange;
        if (r != null) r.run();
    }

    /** The current clearable or visible notifications, newest first; empty without access. */
    static List<StatusBarNotification> current() {
        List<StatusBarNotification> notifications = snapshot();
        return notifications == null ? Collections.emptyList() : notifications;
    }

    /** Null means the listener could not read the list, not that the list was empty. */
    static List<StatusBarNotification> snapshot() {
        List<StatusBarNotification> out = badgeSnapshot();
        if (out == null) return null;
        out.removeIf(s -> (s.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0);
        return out;
    }

    /** Unlike Alerts, badges need both children and summaries to interpret publisher counts. */
    static List<StatusBarNotification> badgeSnapshot() {
        if (fake != null) return new ArrayList<>(fake);
        NotifListener l = live;
        if (l == null) return null;
        try {
            StatusBarNotification[] a = l.getActiveNotifications();
            if (a == null) return null;
            List<StatusBarNotification> out = new ArrayList<>();
            for (StatusBarNotification s : a) {
                if (s.getNotification() == null) continue;
                out.add(s);
            }
            out.sort((x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
            return out;
        } catch (SecurityException e) {
            return null;
        }
    }

    static void dismiss(String key) {
        if (fake != null) {
            if (fake.removeIf(x -> x.getKey().equals(key) && x.isClearable())) removed();
            return;
        }
        NotifListener l = live;
        if (l != null) try { l.cancelNotification(key); } catch (SecurityException ignored) {}
    }

    static void dismissAll() {
        if (fake != null) {
            if (fake.removeIf(StatusBarNotification::isClearable)) removed();
            return;
        }
        NotifListener l = live;
        if (l != null) try { l.cancelAllNotifications(); } catch (SecurityException ignored) {}
    }

    static void snooze(String key, long ms) {
        if (fake != null) {
            if (fake.removeIf(x -> x.getKey().equals(key))) removed();
            return;
        }
        NotifListener l = live;
        if (l != null) try { l.snoozeNotification(key, ms); } catch (SecurityException ignored) {}
    }
}
