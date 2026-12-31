package com.shomer.launcher;

import android.app.Notification;
import android.service.notification.StatusBarNotification;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Recompute from the active snapshot, never increment from posted callbacks. */
final class BadgeCounts {
    private BadgeCounts() {}
    static final int UNKNOWN = -1;
    private static class Group {
        int children, summary;
        boolean hasSummary;
        int count() { return Math.max(children, summary); }
    }
    private static int add(int a, int b) { return (int)Math.min(100L, (long)a + b); }
    private static int number(Notification n) {
        if (n.number > 0) return Math.min(100, n.number);
        // InboxStyle uses EXTRA_TEXT_LINES for separate inbox items, not message history.
        if (n.extras != null) {
            CharSequence[] lines = n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null && lines.length > 0) return Math.min(100, lines.length);
        }
        return 0;
    }
    static Map<String,Integer> count(List<StatusBarNotification> list, Predicate<String> blocked) {
        Map<String,Integer> result = new HashMap<>();
        if (list == null) return result;
        Map<String,Group> groups = new HashMap<>();
        Map<String,String> packages = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (StatusBarNotification s : list) {
            if (s == null || s.getNotification() == null || !s.isClearable()
                    || blocked.test(s.getPackageName()) || !seen.add(s.getKey())) continue;
            Notification n = s.getNotification();
            String pkg = s.getPackageName();
            // Phone carrier voicemail belongs in Alerts and the status bar, not the missed-call tile.
            // This exact production package/channel is the only exception; ordinary Phone and other
            // publishers' notification counts and Alerts snapshots remain unchanged.
            if ("com.shomer.phone".equals(pkg) && "carrier_voicemail".equals(n.getChannelId())) continue;
            boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            String groupKey = s.isGroup() || summary
                    ? pkg + "|" + s.getGroupKey() : pkg + "|item|" + s.getKey();
            Group g = groups.computeIfAbsent(groupKey, key -> new Group());
            packages.put(groupKey,pkg);
            if (summary) {
                g.hasSummary = true;
                g.summary = Math.max(g.summary, number(n));
            } else {
                g.children = add(g.children, Math.max(1,number(n)));
            }
        }
        for (Map.Entry<String,Group> entry : groups.entrySet()) {
            Group g = entry.getValue();
            String pkg = packages.get(entry.getKey());
            int count = g.count();
            if (count == 0 && g.hasSummary) result.put(pkg, UNKNOWN);
            else if (count > 0) result.merge(pkg,count,(a,b) -> a == UNKNOWN ? UNKNOWN : add(a,b));
        }
        return result;
    }
}
