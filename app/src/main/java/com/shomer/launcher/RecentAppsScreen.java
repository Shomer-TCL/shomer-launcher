package com.shomer.launcher;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** No platform-provided all-task interface is available to this launcher.
 * Do not present click history or remove apps as though it were genuine Android Recents.
 */
final class RecentAppsScreen extends Screen {
    private TextView notice;

    @Override View build() {
        LinearLayout root = new LinearLayout(app);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.BG);
        root.setPadding(Look.px(12), Look.px(8), Look.px(12), Look.px(8));
        root.addView(Look.text(app, "Recent Apps", 17, 600, Look.TX));
        notice = Look.text(app, "Recent app tasks aren’t available on this launcher.", 14, 400, Look.DIM);
        notice.setGravity(Gravity.CENTER_VERTICAL);
        notice.setFocusable(true);
        notice.setFocusableInTouchMode(true);
        root.addView(notice, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    @Override View first() { return notice; }
    @Override String[] keys() { return new String[]{"", "", ""}; }
    @Override boolean softLeftHold() { return true; }
    @Override boolean softRightHold() { return true; }
    @Override boolean okHold() { return true; }
}
