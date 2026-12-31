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
    @Test public void carrierVoicemailNeverAddsAPhoneDotButMissedCallStillCounts() {
        Context c = org.robolectric.RuntimeEnvironment.getApplication();
        String phone = "com.shomer.phone", voicemail = "carrier_voicemail";
        Notification vm = new Notification.Builder(c, voicemail).setSmallIcon(android.R.drawable.sym_def_app_icon)
                .setNumber(4).build();
        Notification missed = new Notification.Builder(c, "missed_calls")
                .setSmallIcon(android.R.drawable.sym_def_app_icon).setNumber(2).build();
        StatusBarNotification vmPhone = new StatusBarNotification(phone, phone, 47, "sim1", 10000, 0, 0,
                vm, Process.myUserHandle(), 1000L);
        StatusBarNotification missedPhone = new StatusBarNotification(phone, phone, 43, null, 10000, 0, 0,
                missed, Process.myUserHandle(), 1000L);
        StatusBarNotification otherPublisher = new StatusBarNotification(PKG, PKG, 47, "sim1", 10000, 0, 0,
                vm, Process.myUserHandle(), 1000L);
        assertEquals(Collections.emptyMap(), BadgeCounts.count(Arrays.asList(vmPhone), p -> false));
        assertEquals(Integer.valueOf(2), BadgeCounts.count(Arrays.asList(vmPhone, missedPhone), p -> false).get(phone));
        assertEquals(Integer.valueOf(4), BadgeCounts.count(Arrays.asList(otherPublisher), p -> false).get(PKG));
        // Badges and Alerts intentionally have separate projections of the same active notifications.
        try {
            NotifListener.fake = Arrays.asList(vmPhone, missedPhone, otherPublisher);
            assertEquals(Arrays.asList(vmPhone, missedPhone, otherPublisher), NotifListener.snapshot());
        } finally { NotifListener.fake = null; }
    }

    @Test public void boundsAndExclusions() {
        assertEquals(100,count(n(1,builder().setNumber(Integer.MAX_VALUE)),n(2,builder())));
        assertEquals(0,count(n(1,builder().setOngoing(true))));
        assertEquals(Collections.emptyMap(),BadgeCounts.count(Arrays.asList(n(1,builder())),p -> true));
    }
}
