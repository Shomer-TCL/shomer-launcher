package com.shomer.launcher;

import android.app.Notification;
import android.content.Context;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class BadgeCountsTest {
    private static final String PKG = "com.synthetic.mail";
    private Notification.Builder builder() {
        Context c = org.robolectric.RuntimeEnvironment.getApplication();
        return new Notification.Builder(c, "fixture").setSmallIcon(android.R.drawable.sym_def_app_icon);
    }
    private StatusBarNotification n(int id, Notification.Builder b) {
        return new StatusBarNotification(PKG, PKG, id, null, 10000, 0, 0,
                b.build(), Process.myUserHandle(), 1000L);
    }
    private int count(StatusBarNotification... n) {
        return BadgeCounts.count(Arrays.asList(n), p -> false).getOrDefault(PKG, 0);
    }
    @Test public void publisherCountAndGroupedChildrenDoNotMultiply() {
        StatusBarNotification summary = n(1,builder().setGroup("mail").setGroupSummary(true).setNumber(7));
        StatusBarNotification a = n(2,builder().setGroup("mail"));
        StatusBarNotification b = n(3,builder().setGroup("mail"));
        assertEquals(7,count(summary,a,b));
        assertEquals(7,count(summary,a,a,b));
        assertEquals(2,count(a,b));
        assertEquals(1,count(a));
        assertEquals(0,count());
        assertEquals(5,count(n(1,builder().setNumber(5))));
    }
    @Test public void inboxAndUnknownSummaries() {
        assertEquals(3,count(n(1,builder().setStyle(new Notification.InboxStyle()
                .addLine("one").addLine("two").addLine("three")))));
        StatusBarNotification unknown = n(2,builder().setGroup("mail").setGroupSummary(true));
        assertEquals(BadgeCounts.UNKNOWN,count(unknown));
        assertEquals(1,count(unknown,n(3,builder().setGroup("mail"))));
        assertEquals(BadgeCounts.UNKNOWN,count(unknown,n(4,builder().setNumber(4))));
    }
    @Test public void boundsAndExclusions() {
        assertEquals(100,count(n(1,builder().setNumber(Integer.MAX_VALUE)),n(2,builder())));
        assertEquals(0,count(n(1,builder().setOngoing(true))));
        assertEquals(Collections.emptyMap(),BadgeCounts.count(Arrays.asList(n(1,builder())),p -> true));
    }
}
