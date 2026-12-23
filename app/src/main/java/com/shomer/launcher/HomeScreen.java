package com.shomer.launcher;

import android.app.AlarmManager;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Home (mockup launcher-1-home): clock, date, Hebrew date, the next-zman card and the dock.
 * Keys: Left/Right walk the dock (Left past the first item opens Alerts, Right past the last opens Apps),
 * Up goes to the card, Down back to the dock; soft keys Alerts / Open / Apps, hold right = Home settings;
 * digits, * and # open the phone's dial pad with that key typed; hold 1-9 = that speed dial (1 voicemail),
 * hold # = ring / vibrate, both done by the phone app as in its dialer; Call opens the phone;
 * End comes back here with the focus on the first favorite.
 */
final class HomeScreen extends Screen implements Model.Listener {
    static final String CARD_KEY = "homeCard"; // 0 zmanim, 1 off
    TextView time, ampm, alarm, date, hdEn, hdHe, cardTitle, cardSub, cardAt, cardIn, cardIcon;
    View card, alarmRow;
    LinearLayout dock;
    final List<View> dockItems = new ArrayList<>();
    final List<App> dockApps = new ArrayList<>();
    /** The clock source; tests set it. */
    static long fixedNow = 0;
    /** Clock row spacing in mock px, tuned against mockup 1. */
    static final float CLOCK_TOP = -1, DATE_TOP = 0, LIFT = 1;

    static long now() { return fixedNow != 0 ? fixedNow : System.currentTimeMillis(); }

    @Override
    View build() {
        Context c = app;
        FrameLayout root = new FrameLayout(c);
        root.setClipChildren(false);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout clock = new LinearLayout(c);
        clock.setOrientation(LinearLayout.HORIZONTAL);
        clock.setBaselineAligned(true);
        clock.setPadding(Look.px(14), 0, Look.px(14), 0);
        time = Look.text(c, "", 60, app.prefs.getBool(SettingsScreen.CLOCK_BOLD, false) ? 600 : 250, Look.TX);
        time.setLetterSpacing(-2f / 60f);
        time.setIncludeFontPadding(false);
        clock.addView(time);
        ampm = Look.text(c, "", 13, 500, Look.DIM);
        ampm.setIncludeFontPadding(false);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2);
        ap.leftMargin = Look.px(6);
        clock.addView(ampm, ap);
        // The alarm shares the AM baseline, at the right edge (mockup 1).
        LinearLayout al = new LinearLayout(c);
        al.setGravity(Gravity.CENTER_VERTICAL);
        al.setBaselineAligned(true);
        al.addView(Look.icon(c, Icon.ALARM, 13, Look.DIM));
        alarm = Look.text(c, "", 11, 400, Look.DIM);
        alarm.setIncludeFontPadding(false);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.leftMargin = Look.px(2);
        al.addView(alarm, alp);
        al.setBaselineAlignedChildIndex(1);
        LinearLayout.LayoutParams alr = new LinearLayout.LayoutParams(-2, -2);
        clock.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
        clock.addView(al, alr);
        alarmRow = al;
        ampm.setTranslationY(-Look.px(LIFT));
        al.setTranslationY(-Look.px(LIFT));
        // Android's text box carries more space above the digits than the mockup's line-height .95.
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = Look.px(CLOCK_TOP);
        col.addView(clock, clp);

        date = Look.text(c, "", 13.5f, 500, Look.TX);
        date.setPadding(Look.px(14), Look.px(DATE_TOP), Look.px(14), 0);
        col.addView(date);

        LinearLayout hd = new LinearLayout(c);
        hd.setPadding(Look.px(14), Look.px(1), Look.px(14), 0);
        hdEn = Look.text(c, "", 12, 400, Look.DIM);
        hd.addView(hdEn, new LinearLayout.LayoutParams(0, -2, 1));
        hdHe = Look.text(c, "", 12.5f, 400, Look.PALE);
        hdHe.setTextDirection(View.TEXT_DIRECTION_RTL);
        hd.addView(hdHe);
        col.addView(hd);

        LinearLayout k = new LinearLayout(c);
        k.setGravity(Gravity.CENTER_VERTICAL);
        k.setPadding(Look.px(10), Look.px(8), Look.px(10), Look.px(8));
        Look.stop(k, Look.round(Look.DOCK_BG, 14, Look.LINE, 1), 14);
        FrameLayout ic = new FrameLayout(c);
        ic.setBackground(Look.round(0x24FFB040, 9));
        cardIcon = Look.icon(c, Icon.LOCAL_FIRE_DEPARTMENT, 18, NextCard.FIRE);
        ic.addView(cardIcon, new FrameLayout.LayoutParams(-1, -1));
        k.addView(ic, new LinearLayout.LayoutParams(Look.px(30), Look.px(30)));
        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        cardTitle = Look.text(c, "", 13, 600, Look.TX);
        cardSub = Look.text(c, "", 11, 400, Look.DIM);
        cardSub.setPadding(0, Look.px(1), 0, 0);
        mid.addView(cardTitle);
        mid.addView(cardSub);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1);
        mp.leftMargin = Look.px(9);
        k.addView(mid, mp);
        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        cardAt = Look.text(c, "", 13, 600, Look.TX);
        cardIn = Look.text(c, "", 11, 400, Look.DIM);
        right.addView(cardAt);
        right.addView(cardIn);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
        rp.leftMargin = Look.px(9);
        k.addView(right, rp);
        card = k;
        card.setOnClickListener(v -> { if (dockMove == null) Launch.calendar(app); });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.setMargins(Look.px(10), Look.px(12), Look.px(10), 0);
        col.addView(card, cp);

        dock = new LinearLayout(c);
        dock.setClipChildren(false);
        dock.setClipToPadding(false);
        dock.setPadding(Look.px(5), Look.px(5), Look.px(5), Look.px(5));
        dock.setBackground(Look.round(Look.DOCK_BG, 16, Look.LINE, 1));
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        dp.setMargins(Look.px(8), 0, Look.px(8), Look.px(6));
        root.addView(dock, dp);

        app.model.listen(this);
        fillDock();
        tick();
        return root;
    }

    /** The window background behind Home: the mockup's radial glow. */
    Drawable backdrop() {
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{0xFF15203A, Look.BG});
        g.setGradientCenter(0.5f, 0f);
        g.setGradientRadius(Look.px(240 * 0.62f * 1.2f));
        return g;
    }

    private void fillDock() {
        View had = view == null ? null : view.findFocus();
        int hadIndex = dockItems.indexOf(had);
        String hadKey = hadIndex >= 0 ? dockApps.get(hadIndex).key : rememberedDockKey;
        List<App> live = app.model.dock();
        List<String> liveKeys = dockKeys(live);
        if (dockMove != null && !dockMove.stillMatches(app.model.arrange.dock, liveKeys)) {
            dockMove = null;
            app.invalidateOk(this);
        }
        List<App> apps = live;
        if (dockMove != null) {
            apps = new ArrayList<>();
            for (String key : dockMove.shown()) apps.add(app.model.apps.get(key));
        }
        moving = dockMove == null ? -1 : dockMove.shown().indexOf(dockMove.key);
        dock.removeAllViews();
        dockItems.clear();
        dockApps.clear();
        boolean spread = apps.size() > 1;
        for (int i = 0; i < apps.size(); i++) {
            App a = apps.get(i);
            LinearLayout it = new LinearLayout(app);
            it.setOrientation(LinearLayout.VERTICAL);
            it.setGravity(Gravity.CENTER_HORIZONTAL);
            it.setClipChildren(false);
            it.setClipToPadding(false);
            it.setPadding(0, Look.px(5), 0, Look.px(4));
            Look.stop(it, null, 12);
            it.addView(Tiles.icon(app, a, 32), new LinearLayout.LayoutParams(Look.px(32), Look.px(32)));
            TextView n = Look.text(app, a.label, 10, 400, Look.DIM);
            n.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
            np.topMargin = Look.px(3);
            it.addView(n, np);
            it.setOnFocusChangeListener((v, f) -> {
                n.setTextColor(f ? Look.TX : Look.DIM);
                n.setTypeface(Look.face(f ? 600 : 400));
            });
            if (i == moving) {
                it.setSelected(true);
                it.setScaleX(1.06f);
                it.setScaleY(1.06f);
                it.setTranslationY(-Look.px(3));
            }
            it.setContentDescription(a.accessibilityLabel());
            it.setOnClickListener(v -> {
                if (dockMove != null) return;
                App current = app.model.apps.get(a.key);
                if (current != null && app.model.arrange.dockHas(a.key)) Launch.app(app, current);
            });
            dock.addView(it, new LinearLayout.LayoutParams(Look.px(53), -2));
            if (spread && i < apps.size() - 1) dock.addView(new View(app), new LinearLayout.LayoutParams(0, 1, 1));
            dockItems.add(it);
            dockApps.add(a);
        }
        dock.setGravity(Gravity.CENTER_HORIZONTAL);
        int keep = dockIndex(dockMove == null ? hadKey : dockMove.key);
        if (hadIndex >= 0 && app.top() == this) {
            if (keep < 0) app.invalidateOk(this);
            if (keep >= 0) Screen.focus(dockItems.get(keep));
            else if (!dockItems.isEmpty()) Screen.focus(dockItems.get(Math.min(hadIndex, dockItems.size() - 1)));
            else Screen.focus(first());
        }
    }

    private static List<String> dockKeys(List<App> apps) {
        List<String> keys = new ArrayList<>();
        for (App a : apps) keys.add(a.key);
        return keys;
    }

    private int dockIndex(String key) {
        for (int i = 0; i < dockApps.size(); i++) if (dockApps.get(i).key.equals(key)) return i;
        return -1;
    }

    private String rememberedDockKey;

    @Override
    void remember() {
        super.remember();
        int i = dockItems.indexOf(view.findFocus());
        rememberedDockKey = i < 0 ? null : dockApps.get(i).key;
    }

    @Override
    View restore() {
        int i = dockIndex(rememberedDockKey);
        if (i >= 0 && app.top() == this) return dockItems.get(i);
        return super.restore();
    }

    private void openDock(int i) {
        if (i >= 0 && i < dockApps.size()) Launch.app(app, dockApps.get(i));
    }

    @Override
    public void changed() {
        fillDock();
        app.refreshKeys();
    }

    private final Runnable ticker = this::tickAndPlan;

    private void tickAndPlan() {
        tick();
        if (view != null && fixedNow == 0) {
            long n = System.currentTimeMillis();
            view.postDelayed(ticker, 60_000 - n % 60_000 + 50);
        }
    }

    @Override
    void shown() {
        if (moving >= 0) endMove(false); // End or Home pressed mid-move: put it back
        time.setTypeface(Look.face(app.prefs.getBool(SettingsScreen.CLOCK_BOLD, false) ? 600 : 250));
        view.removeCallbacks(ticker);
        tickAndPlan();
    }

    @Override
    void hidden() {
        if (view != null) view.removeCallbacks(ticker);
    }

    /** Clock, dates, alarm and the card, for now. */
    void tick() {
        long now = now();
        TimeZone tz = TimeZone.getDefault();
        boolean h24 = android.text.format.DateFormat.is24HourFormat(app);
        SimpleDateFormat t = new SimpleDateFormat(h24 ? "H:mm" : "h:mm", Locale.US);
        t.setTimeZone(tz);
        time.setText(t.format(new Date(now)));
        SimpleDateFormat a = new SimpleDateFormat("a", Locale.US);
        a.setTimeZone(tz);
        ampm.setText(h24 ? "" : a.format(new Date(now)));
        ampm.setVisibility(h24 ? View.GONE : View.VISIBLE);
        SimpleDateFormat d = new SimpleDateFormat("EEEE, MMMM d", Locale.US);
        d.setTimeZone(tz);
        date.setText(d.format(new Date(now)));
        Hebrew.Day hd = Hebrew.of(new Date(now), tz);
        hdEn.setText(Hebrew.english(hd));
        hdHe.setText(Hebrew.hebrew(hd));

        long next = nextAlarm();
        alarmRow.setVisibility(next > 0 ? View.VISIBLE : View.GONE);
        if (next > 0) {
            SimpleDateFormat at = new SimpleDateFormat(h24 ? "H:mm" : "h:mm", Locale.US);
            at.setTimeZone(tz);
            alarm.setText(at.format(new Date(next)));
        }

        boolean show = app.prefs.getInt(CARD_KEY, 0) == 0;
        card.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            Zmanim.City city = city();
            NextCard nc = NextCard.compute(now, city);
            cardIcon.setText(String.valueOf(nc.glyph));
            cardIcon.setTextColor(nc.color);
            cardTitle.setText(nc.title);
            cardSub.setText(nc.sub);
            SimpleDateFormat at = new SimpleDateFormat(h24 ? "H:mm" : "h:mm a", Locale.US);
            at.setTimeZone(tz);
            cardAt.setText(nc.at > 0 ? at.format(new Date(nc.at)) : "—");
            cardIn.setText(nc.at > 0 ? NextCard.until(now, nc.at) : "");
        }
    }

    Zmanim.City city() {
        int i = app.prefs.getInt("city", -1);
        if (i < 0 || i >= Zmanim.CITIES.length) i = Zmanim.guessCity(TimeZone.getDefault().getID());
        return Zmanim.CITIES[i];
    }

    private long nextAlarm() {
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return 0;
        AlarmManager.AlarmClockInfo i = am.getNextAlarmClock();
        if (i == null) return 0;
        long t = i.getTriggerTime();
        long until = t - now();
        return until > 0 && until < 24 * 3_600_000L ? t : 0; // only an alarm within a day, as on the mockup
    }

    @Override
    View first() {
        // Focus starts (and End comes back) on the first favorite on the dock; else the card.
        if (!dockItems.isEmpty()) return dockItems.get(0);
        return card.getVisibility() == View.VISIBLE ? card : null;
    }

    @Override
    String[] keys() {
        if (moving >= 0) return new String[]{"Cancel", "Place", ""};
        String center = dockItems.isEmpty() && card.getVisibility() != View.VISIBLE ? "" : "Open";
        return new String[]{"Alerts", center, "Apps"};
    }

    private int lastDock = 0;
    private String lastDockKey;

    /** The dock place being moved (hold OK, Move), or -1. Left/Right carry it; OK places; Back cancels. */
    int moving = -1;
    private Arrange.DockPreview dockMove;

    private void startMove(String key) {
        List<String> shown = dockKeys(app.model.dock());
        if (!shown.contains(key) || shown.size() < 2) {
            Launch.toast(app, "App is no longer on Home");
            return;
        }
        dockMove = new Arrange.DockPreview(app.model.arrange.dock, shown, key);
        fillDock();
        Screen.focus(firstMoveTarget(key));
        app.refreshKeys();
    }

    private View firstMoveTarget(String key) {
        int at = dockIndex(key);
        return at < 0 ? first() : dockItems.get(at);
    }

    private void stepMove(int delta) {
        if (dockMove == null) return;
        String key = dockMove.key;
        dockMove.step(delta);
        fillDock();
        Screen.focus(firstMoveTarget(key));
    }

    void endMove(boolean place) {
        if (dockMove == null) return;
        Arrange.DockPreview move = dockMove;
        dockMove = null;
        if (place && move.place(app.model.arrange.dock, dockKeys(app.model.dock()))) app.model.save();
        else fillDock();
        Screen.focus(firstMoveTarget(move.key));
        app.refreshKeys();
    }

    @Override
    Object releaseTarget(int keyCode) {
        if (!HomeActivity.isOk(keyCode)) return super.releaseTarget(keyCode);
        if (dockMove != null) return "move:" + dockMove.key + ":" + moving;
        View f = view == null ? null : view.findFocus();
        int i = dockItems.indexOf(f);
        return i < 0 ? f : "open:" + dockApps.get(i).key;
    }

    @Override
    boolean move(int code, KeyEvent e) {
        View f = view.findFocus();
        int i = dockItems.indexOf(f);
        if (moving >= 0) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) stepMove(-1);
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) stepMove(1);
            return true;
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (i > 0) Screen.focus(dockItems.get(i - 1));
                else if (e.getRepeatCount() == 0) alerts();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (i >= 0 && i < dockItems.size() - 1) Screen.focus(dockItems.get(i + 1));
                else if (e.getRepeatCount() == 0) apps();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (i >= 0) {
                    lastDock = i;
                    lastDockKey = dockApps.get(i).key;
                }
                if (card.getVisibility() == View.VISIBLE) Screen.focus(card);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (f == card && !dockItems.isEmpty()) {
                    int recalled = dockIndex(lastDockKey);
                    int target = recalled >= 0 ? recalled : Math.min(lastDock, dockItems.size() - 1);
                    Screen.focus(dockItems.get(target));
                }
                return true;
            default:
                return false;
        }
    }

    @Override
    void ok() {
        if (moving >= 0) { endMove(true); return; }
        View f = view.findFocus();
        int i = dockItems.indexOf(f);
        if (i >= 0) openDock(i);
        else if (f == card) Launch.calendar(app);
    }

    /** Hold OK on a dock app: its options (move, rename, remove from home). */
    @Override
    boolean okHold() {
        if (moving >= 0) return true;
        int i = dockItems.indexOf(view.findFocus());
        if (i < 0) return true;
        App a = dockApps.get(i);
        app.open(new OptionsSheet(a, i, dockApps.size() > 1 ? () -> startMove(a.key) : null, true));
        return true;
    }

    @Override
    void softLeft() {
        if (moving >= 0) endMove(false);
        else alerts();
    }

    @Override
    void softRight() {
        if (moving < 0) apps();
    }

    @Override
    boolean softRightHold() {
        if (moving < 0) settings();
        return true;
    }

    @Override
    boolean digit(int d) {
        if (moving >= 0) return true;
        Launch.dialer(app, String.valueOf(d));
        return true;
    }

    /** Hold 1-9: as in the phone's dialer, 1 calls voicemail and 2-9 call the speed dial saved on it. */
    @Override
    boolean digitHold(int d) {
        if (moving >= 0) return true;
        if (d < 1 || d > 9) return false; // hold 0: the release still opens the dialer with 0
        Launch.speedDial(app, d);
        return true;
    }

    @Override
    boolean star() {
        if (moving >= 0) return true;
        Launch.dialer(app, "*");
        return true;
    }

    @Override
    boolean pound() {
        if (moving >= 0) return true;
        Launch.dialer(app, "#");
        return true;
    }

    /** Hold #: ring / vibrate, as holding # in the phone's dialer. */
    @Override
    boolean poundHold() {
        if (moving >= 0) return true;
        Launch.toggleVibrate(app);
        return true;
    }

    @Override
    boolean back() {
        if (moving >= 0) endMove(false);
        return true; // Home stays; Back does nothing here.
    }

    // The screens Home opens; filled in as they are built.
    void alerts() { Nav.alerts(app); }
    void apps() { Nav.apps(app); }
    void settings() { Nav.settings(app); }

    @Override
    void closed() {
        app.model.unlisten(this);
    }
}
