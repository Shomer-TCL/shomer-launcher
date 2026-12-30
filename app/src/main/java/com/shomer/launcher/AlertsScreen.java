package com.shomer.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The panel (mockup 5): the date, four quick tiles, brightness, then the live notifications from
 * {@link NotifListener}. Up/Down walk tiles, brightness, each alert and Clear all, wrapping; Left/Right walk the
 * tiles (wrapping) and set the brightness. OK opens or switches; hold OK on an alert gives its actions, on a tile
 * that tile's page in Shomer Settings. No hint lines (owner, Dec 4).
 */
final class AlertsScreen extends Screen {

    static final int WIFI = 0, BT = 1, VIBRATE = 2, DND = 3;
    private static final String[] NAMES = {"Wi-Fi", "Bluetooth", "Vibrate", "DND"};
    private static final char[] GLYPHS = {Icon.WIFI, Icon.BLUETOOTH, Icon.VIBRATION, Icon.DO_NOT_DISTURB_ON};
    private static final Pattern CODE = Pattern.compile("(?<![\\d])(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\d])");

    /** The D-pad stops, in walk order; tests read them. */
    final List<View> tiles = new ArrayList<>();
    private int lastTile;
    View bright;
    final List<View> alerts = new ArrayList<>();
    /** Clear all, or the "turn on alerts" row when access is missing; null when there is neither. */
    View last;
    final List<StatusBarNotification> list = new ArrayList<>();
    boolean access;

    private final boolean[] on = new boolean[NAMES.length];
    private int dndFilter = NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    private final SwitchTile bluetooth = new SwitchTile();
    private final Runnable bluetoothTimeout = () -> {
        if (bluetooth.finishWait(bluetoothAdapter()) && app.top() == this) {
            Launch.toast(app, "Bluetooth change not confirmed");
        }
        syncBluetoothTile();
        paintTiles();
    };
    private final SwitchTile wifi = new SwitchTile();
    private final Runnable wifiTimeout = () -> {
        if (wifi.finishWait(wifiAdapter()) && app.top() == this) {
            Launch.toast(app, "Wi-Fi change not confirmed");
        }
        syncWifiTile();
        paintTiles();
    };
    private final List<TextView> tileNames = new ArrayList<>();
    private LinearLayout alertBox;
    private TextView count;
    private TextView civilDate;
    private TextView hebrewDate;
    private final Runnable headerTicker = this::refreshAndPlanHeader;
    private Bar bar;
    private ScrollView scroll;
    private final Runnable watcher = this::reload;

    @Override
    View build() {
        Context c = app;
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.BG);
        tiles.clear();
        tileNames.clear();

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.BOTTOM);
        top.setPadding(Look.px(12), 0, Look.px(12), Look.px(5));
        civilDate = Look.text(c, "", 14, 600, Look.TX);
        hebrewDate = Look.text(c, "", 11, 400, Look.DIM);
        top.addView(civilDate, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(hebrewDate);
        root.addView(top);
        refreshHeader(System.currentTimeMillis());

        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        LinearLayout main = new LinearLayout(c);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setClipChildren(false);
        main.setClipToPadding(false);
        main.setPadding(0, Look.px(3), 0, Look.px(6));

        LinearLayout tg = new LinearLayout(c);
        tg.setPadding(Look.px(8), 0, Look.px(8), 0);
        tg.setClipChildren(false);
        for (int i = 0; i < NAMES.length; i++) {
            LinearLayout q = new LinearLayout(c);
            q.setOrientation(LinearLayout.VERTICAL);
            q.setGravity(Gravity.CENTER_HORIZONTAL);
            q.setClipChildren(false);
            FrameLayout b = new FrameLayout(c);
            b.setFocusable(true);
            b.setFocusableInTouchMode(true);
            b.setDefaultFocusHighlightEnabled(false);
            b.addView(Look.icon(c, GLYPHS[i], 19, Look.LABEL), new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            b.setContentDescription(NAMES[i]);
            final int k = i;
            b.setOnClickListener(v -> tile(k));
            b.setOnLongClickListener(v -> tilePage(k));
            q.addView(b, new LinearLayout.LayoutParams(Look.px(40), Look.px(34)));
            TextView n = Look.text(c, NAMES[i], 9.5f, 400, Look.DIM);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
            np.topMargin = Look.px(3);
            q.addView(n, np);
            b.setOnFocusChangeListener((v, f) -> paintTiles());
            tiles.add(b);
            tileNames.add(n);
            tg.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
        }
        main.addView(tg);

        LinearLayout br = new LinearLayout(c);
        br.setGravity(Gravity.CENTER_VERTICAL);
        br.setPadding(Look.px(9), 0, Look.px(9), 0);
        Look.stop(br, Look.round(Look.CARD, 12), 12);
        br.addView(Look.icon(c, Icon.BRIGHTNESS_LOW, 15, Look.DIM));
        bar = new Bar(c);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Look.px(11), 1);
        bp.leftMargin = Look.px(8);
        bp.rightMargin = Look.px(8);
        br.addView(bar, bp);
        br.addView(Look.icon(c, Icon.BRIGHTNESS_HIGH, 15, Look.DIM));
        br.setContentDescription("Brightness unavailable");
        Look.track(br);
        bright = br;
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(-1, Look.px(24));
        brp.setMargins(Look.px(8), Look.px(7), Look.px(8), 0);
        main.addView(br, brp);

        LinearLayout sec = new LinearLayout(c);
        sec.setPadding(Look.px(14), Look.px(8), Look.px(14), Look.px(3));
        TextView st = Look.text(c, "ALERTS", 10, 700, Look.DIM);
        st.setLetterSpacing(0.07f);
        sec.addView(st, new LinearLayout.LayoutParams(0, -2, 1));
        count = Look.text(c, "", 10, 500, Look.DIM);
        sec.addView(count);
        main.addView(sec);

        alertBox = new LinearLayout(c);
        alertBox.setOrientation(LinearLayout.VERTICAL);
        alertBox.setClipChildren(false);
        main.addView(alertBox);

        scroll.addView(main, new FrameLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        readTiles();
        reload();
        return root;
    }

    // ---- quick tiles ------------------------------------------------------------------------------------------

    private void readTiles() {
        Context c = app;
        wifi.refresh(wifiAdapter());
        syncWifiTile();
        bluetooth.refresh(bluetoothAdapter());
        syncBluetoothTile();
        readSoundTiles();
        if (bar != null) showBrightness(brightness());
        paintTiles();
    }

    boolean isOn(int k) { return on[k]; }

    static boolean dndKnown(int filter) {
        return filter == NotificationManager.INTERRUPTION_FILTER_ALL
                || filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
                || filter == NotificationManager.INTERRUPTION_FILTER_NONE
                || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS;
    }

    static boolean dndOn(int filter) {
        return dndKnown(filter) && filter != NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    private void readSoundTiles() {
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        int ringer = am == null ? -1 : am.getRingerMode();
        on[VIBRATE] = ringer == AudioManager.RINGER_MODE_VIBRATE;
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        dndFilter = nm == null ? NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                : nm.getCurrentInterruptionFilter();
        on[DND] = dndOn(dndFilter);
        tiles.get(VIBRATE).setContentDescription("Vibrate, " + (ringer < 0 ? "Unavailable" : on[VIBRATE] ? "On" : "Off"));
        tiles.get(DND).setContentDescription("DND, " + (!dndKnown(dndFilter) ? "Unavailable" : on[DND] ? "On" : "Off"));
    }

    void refreshSoundTiles() {
        readSoundTiles();
        paintTiles();
    }

    void refreshBluetooth() {
        bluetooth.refresh(bluetoothAdapter());
        syncBluetoothTile();
        paintTiles();
    }

    void refreshWifi() {
        wifi.refresh(wifiAdapter());
        syncWifiTile();
        paintTiles();
    }

    void pauseSwitches() {
        if (view != null) view.removeCallbacks(wifiTimeout);
        wifi.finishWait(wifiAdapter());
        if (view != null) view.removeCallbacks(bluetoothTimeout);
        bluetooth.finishWait(bluetoothAdapter());
    }

    private void syncBluetoothTile() {
        on[BT] = bluetooth.on();
        tiles.get(BT).setContentDescription("Bluetooth, " + bluetooth.stateLabel());
    }

    private void syncWifiTile() {
        on[WIFI] = wifi.on();
        tiles.get(WIFI).setContentDescription("Wi-Fi, " + wifi.stateLabel());
    }

    /** Android 10 and later let only system apps switch Wi-Fi; Home is one on the phone, elsewhere this says no. */
    private SwitchTile.Adapter wifiAdapter() {
        WifiManager platform = (WifiManager) app.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (platform == null) return null;
        return new SwitchTile.Adapter() {
            @Override public SwitchTile.State state() {
                switch (platform.getWifiState()) {
                    case WifiManager.WIFI_STATE_ENABLED: return SwitchTile.State.ON;
                    case WifiManager.WIFI_STATE_DISABLED: return SwitchTile.State.OFF;
                    case WifiManager.WIFI_STATE_ENABLING: return SwitchTile.State.TURNING_ON;
                    case WifiManager.WIFI_STATE_DISABLING: return SwitchTile.State.TURNING_OFF;
                    default: return SwitchTile.State.UNAVAILABLE;
                }
            }

            @Override public boolean requestEnabled(boolean enabled) {
                return platform.setWifiEnabled(enabled);
            }
        };
    }

    private boolean airplaneMode() {
        return Settings.Global.getInt(app.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
    }

    private static SwitchTile.Adapter bluetoothAdapter() {
        BluetoothAdapter platform;
        try {
            platform = BluetoothAdapter.getDefaultAdapter();
        } catch (RuntimeException e) {
            return null;
        }
        if (platform == null) return null;
        return new SwitchTile.Adapter() {
            @Override public SwitchTile.State state() {
                switch (platform.getState()) {
                    case BluetoothAdapter.STATE_ON: return SwitchTile.State.ON;
                    case BluetoothAdapter.STATE_OFF: return SwitchTile.State.OFF;
                    case BluetoothAdapter.STATE_TURNING_ON: return SwitchTile.State.TURNING_ON;
                    case BluetoothAdapter.STATE_TURNING_OFF: return SwitchTile.State.TURNING_OFF;
                    default: return SwitchTile.State.UNAVAILABLE;
                }
            }

            @Override public boolean requestEnabled(boolean enabled) {
                return enabled ? platform.enable() : platform.disable();
            }
        };
    }

    /** The focused tile's ring; in the light look a switched-on (blue) tile keeps a light gap inside its blue ring. */
    private static Drawable focusedTile(boolean on) {
        if (!Look.light()) return Look.round(on ? Look.ACC : Look.FOCUS_FILL, 12, 0xFF9CC2FF, 2);
        if (!on) return Look.round(Look.FOCUS_FILL, 12, Look.ACC, 2);
        LayerDrawable d = new LayerDrawable(new Drawable[]{Look.round(Look.CARD, 12, Look.FOCUS_TX, 2), Look.round(Look.ACC, 8)});
        int gap = Look.px(4);
        d.setLayerInset(1, gap, gap, gap, gap);
        return d;
    }

    private void paintTiles() {
        for (int i = 0; i < tiles.size(); i++) {
            View b = tiles.get(i);
            int fill = on[i] ? Look.ACC : Look.CARD, line = on[i] ? Look.ACC : Look.LINE;
            StateListDrawable s = new StateListDrawable();
            s.addState(new int[]{android.R.attr.state_focused}, focusedTile(on[i]));
            s.addState(new int[]{}, Look.round(fill, 12, line, 1));
            b.setBackground(s);
            ((TextView) ((FrameLayout) b).getChildAt(0)).setTextColor(on[i] ? 0xFFFFFFFF : b.isFocused() && Look.light() ? Look.FOCUS_TX : Look.LABEL);
            TextView n = tileNames.get(i);
            n.setTextColor(on[i] || b.isFocused() ? Look.TX : Look.DIM);
            n.setTypeface(Look.face(b.isFocused() ? 600 : 400));
        }
        if (app != null) app.refreshKeys();
    }

    void tile(int k) {
        HomeActivity a = app;
        switch (k) {
            case WIFI:
                switch (wifi.press(wifiAdapter())) {
                    case UNAVAILABLE:
                        Launch.toast(a, "Wi-Fi isn’t available");
                        break;
                    case REJECTED:
                        Launch.toast(a, airplaneMode() ? "Turn off airplane mode first" : "Wi-Fi can’t be switched here");
                        break;
                    case REQUESTED:
                        view.removeCallbacks(wifiTimeout);
                        if (wifi.busy()) view.postDelayed(wifiTimeout, 8_000);
                        break;
                    case BUSY:
                        break;
                }
                syncWifiTile();
                break;
            case BT:
                switch (bluetooth.press(bluetoothAdapter())) {
                    case UNAVAILABLE:
                        Launch.toast(a, "Bluetooth isn’t available");
                        break;
                    case REJECTED:
                        Launch.toast(a, "Bluetooth can’t be switched here");
                        break;
                    case REQUESTED:
                        view.removeCallbacks(bluetoothTimeout);
                        if (bluetooth.busy()) view.postDelayed(bluetoothTimeout, 6_000);
                        break;
                    case BUSY:
                        break;
                }
                syncBluetoothTile();
                break;
            case VIBRATE:
                AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
                if (am == null) { Launch.toast(a, "Sound controls aren’t available"); break; }
                readSoundTiles();
                try {
                    int current = am.getRingerMode();
                    // Silent may be imposed by the active interruption filter. A ringer change
                    // from silent can toggle DND on Android; don't silently change both settings.
                    if (on[DND] && current == AudioManager.RINGER_MODE_SILENT) {
                        Launch.toast(a, "Change Vibrate after turning off DND");
                    } else {
                        am.setRingerMode(current == AudioManager.RINGER_MODE_VIBRATE
                                ? AudioManager.RINGER_MODE_NORMAL : AudioManager.RINGER_MODE_VIBRATE);
                    }
                } catch (SecurityException e) {
                    Launch.toast(a, "Vibrate can’t be switched here");
                }
                readSoundTiles();
                break;
            case DND:
                NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null || !nm.isNotificationPolicyAccessGranted()) {
                    Launch.settingsPage(a, "android.settings.ZEN_MODE_SETTINGS"); // Shomer Settings' Do not disturb
                    return;
                }
                try {
                    int current = nm.getCurrentInterruptionFilter();
                    if (!dndKnown(current)) {
                        Launch.toast(a, "DND isn’t available");
                    } else {
                        // Do not rewrite ringer mode to simulate DND; Android owns the sound
                        // suppression and restoration for the selected interruption filter.
                        nm.setInterruptionFilter(dndOn(current) ? NotificationManager.INTERRUPTION_FILTER_ALL
                                : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                    }
                    readSoundTiles();
                } catch (SecurityException denied) {
                    Launch.settingsPage(a, "android.settings.ZEN_MODE_SETTINGS");
                    return;
                }
                break;
        }
        paintTiles();
    }

    // ---- brightness -------------------------------------------------------------------------------------------

    /** 0..1 when Android reported a level; NaN when the level is unavailable. */
    float brightness() {
        try {
            int level = Settings.System.getInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            return level >= 0 && level <= 255 ? level / 255f : Float.NaN;
        } catch (Settings.SettingNotFoundException | SecurityException e) {
            return Float.NaN;
        }
    }

    private void showBrightness(float level) {
        bar.level = level;
        bright.setContentDescription(Float.isNaN(level) ? "Brightness unavailable" : "Brightness, " + Math.round(level * 100) + "%");
        bar.invalidate();
    }

    /** One step (10%) up or down; needs WRITE_SETTINGS (the image grants it; see the build notes). */
    void stepBrightness(int dir) {
        if (!Settings.System.canWrite(app)) {
            Launch.toast(app, "Brightness needs settings access");
            return;
        }
        float level = brightness();
        if (Float.isNaN(level)) {
            showBrightness(level);
            Launch.toast(app, "Brightness unavailable");
            return;
        }
        int now = Math.round(level * 255);
        int next = Math.max(5, Math.min(255, now + dir * 26));
        boolean written;
        try {
            written = Settings.System.putInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    && Settings.System.putInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, next);
        } catch (SecurityException denied) {
            written = false;
        }
        showBrightness(brightness());
        if (!written) Launch.toast(app, "Couldn’t change brightness");
    }

    /** The brightness track of the mockup: a thin bar, a pale fill and a white knob. */
    static final class Bar extends View {
        float level = Float.NaN;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Bar(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas cv) {
            float h = Look.px(5), y = (getHeight() - h) / 2f, w = getWidth(), k = Look.px(11);
            p.setColor(Look.TRACK);
            r.set(0, y, w, y + h);
            cv.drawRoundRect(r, h / 2, h / 2, p);
            if (Float.isNaN(level)) return;
            float x = Math.max(0, Math.min(1, level)) * (w - k / 2);
            p.setColor(Look.LABEL);
            r.set(0, y, x, y + h);
            cv.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(Look.KNOB);
            cv.drawCircle(Math.max(k / 2, x), getHeight() / 2f, k / 2, p);
        }
    }

    // ---- alerts -----------------------------------------------------------------------------------------------

    /** Reads the notifications again and redraws the list, keeping the focus on the same alert when it is still there. */
    void reload() {
        if (alertBox == null) return;
        View f = view == null ? null : view.findFocus();
        // a sheet on top holds the focus: go by what this screen had last
        boolean ours = f != null && within(f);
        if (!ours) f = lastFocus();
        int fi = alerts.indexOf(f);
        String keep = fi >= 0 ? list.get(fi).getKey() : null;
        boolean onLast = f != null && f == last;
        boolean hadAccess = access;

        access = NotifListener.hasAccess(app);
        List<StatusBarNotification> snapshot = access ? NotifListener.snapshot() : null;
        list.clear();
        if (snapshot != null) for (StatusBarNotification item : snapshot) {
            if (!app.model.blocked(item.getPackageName())) list.add(item);
        }
        alertBox.removeAllViews();
        alerts.clear();
        last = null;
        Context c = app;
        for (StatusBarNotification s : list) {
            View r = alertRow(c, s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(Look.px(8), 0, Look.px(8), Look.px(3));
            alertBox.addView(r, lp);
            alerts.add(r);
        }
        if (!access) {
            last = plainRow(c, Icon.NOTIFICATIONS_OFF, "Alerts are off", "Turn on in Shomer Settings");
            last.setOnClickListener(v -> Launch.settings(app));
        } else if (list.isEmpty()) {
            TextView none = Look.text(c, snapshot == null ? "Alerts are unavailable" : "No alerts", 12, 400, Look.DIM);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, Look.px(10), 0, Look.px(10));
            alertBox.addView(none, new LinearLayout.LayoutParams(-1, -2));
        } else if (anyClearable()) {
            last = plainRow(c, Icon.DELETE_SWEEP, "Clear all", null);
            last.setOnClickListener(v -> NotifListener.dismissAll());
        }
        if (last != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(Look.px(8), Look.px(2), Look.px(8), Look.px(3));
            alertBox.addView(last, lp);
        }
        count.setText(!access ? "" : list.isEmpty() ? "" : list.size() + " new");

        if (view == null) return;
        // put the focus back where it was, or on the alert that took the removed one's place
        View to = null;
        if (keep != null) for (int i = 0; i < list.size(); i++) if (list.get(i).getKey().equals(keep)) to = alerts.get(i);
        if (to == null && fi >= 0) to = !alerts.isEmpty() ? alerts.get(Math.min(fi, alerts.size() - 1)) : last;
        // The same slot can change from Settings to Clear all (or back). Do not focus a different action.
        if (to == null && onLast) {
            if (access != hadAccess) to = bright;
            else to = last != null ? last : alerts.isEmpty() ? bright : alerts.get(alerts.size() - 1);
        }
        if (to == null && (fi >= 0 || onLast)) to = bright;
        if (to != null) {
            setLastFocus(to);
            if (ours) Screen.focus(to);
        }
        app.refreshKeys();
    }

    private boolean anyClearable() {
        for (StatusBarNotification s : list) if (s.isClearable()) return true;
        return false;
    }

    private View plainRow(Context c, char glyph, String a, String b) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Look.px(8), Look.px(5), Look.px(8), Look.px(5));
        Look.stop(r, Look.round(Look.CARD, 12), 12);
        r.addView(Look.icon(c, glyph, 16, Look.DIM), new LinearLayout.LayoutParams(Look.px(24), -2));
        LinearLayout tx = new LinearLayout(c);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Look.text(c, a, 12, 600, Look.TX));
        if (b != null) tx.addView(Look.text(c, b, 11, 400, Look.BODY));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
        tp.leftMargin = Look.px(8);
        r.addView(tx, tp);
        Look.track(r);
        r.setContentDescription(a);
        return r;
    }

    static CharSequence title(StatusBarNotification s) {
        Bundle x = s.getNotification().extras;
        CharSequence t = x == null ? null : x.getCharSequence(Notification.EXTRA_TITLE);
        return t != null ? t : "";
    }

    static CharSequence body(StatusBarNotification s) {
        Bundle x = s.getNotification().extras;
        if (x == null) return "";
        CharSequence t = x.getCharSequence(Notification.EXTRA_TEXT);
        if (t == null) t = x.getCharSequence(Notification.EXTRA_BIG_TEXT);
        return t != null ? t : "";
    }

    /** A one-time code in a notification that says "code", spaced as the mockup shows it; else null. */
    static String code(CharSequence title, CharSequence body) {
        String all = (title + " " + body).toLowerCase(Locale.US);
        if (!all.contains("code")) return null;
        Matcher m = CODE.matcher(body);
        if (!m.find()) m = CODE.matcher(title);
        else return space(m.group(1));
        return m.find() ? space(m.group(1)) : null;
    }

    private static String space(String d) {
        d = d.replace(" ", "").replace("-", "");
        return d.length() == 6 ? d.substring(0, 3) + " " + d.substring(3) : d;
    }

    private View alertRow(Context c, StatusBarNotification s) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Look.px(8), Look.px(5), Look.px(8), Look.px(5));
        r.setClipChildren(false);
        Look.stop(r, Look.round(Look.CARD, 12), 12);

        App a = app.model.byPkg(s.getPackageName());
        View ic;
        if (a != null) {
            FrameLayout t = Tiles.icon(c, a, 24);
            Tiles.setBadge(t, 0);
            ic = t;
        } else {
            TextView g = Look.icon(c, Icon.NOTIFICATIONS, 14, 0xFFFFFFFF);
            g.setTag(Look.KEEP);
            g.setBackground(Look.round(0xFF5E6B7E, 7));
            ic = g;
        }
        r.addView(ic, new LinearLayout.LayoutParams(Look.px(24), Look.px(24)));

        LinearLayout tx = new LinearLayout(c);
        tx.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(c);
        line.setGravity(Gravity.CENTER_VERTICAL);
        CharSequence title = title(s), body = body(s);
        if (title.length() == 0) title = a != null ? a.label : s.getPackageName();
        line.addView(Look.text(c, title, 12, 600, Look.TX), new LinearLayout.LayoutParams(0, -2, 1));
        SimpleDateFormat hm = new SimpleDateFormat(android.text.format.DateFormat.is24HourFormat(c) ? "H:mm" : "h:mm", Locale.US);
        TextView when = Look.text(c, hm.format(new Date(s.getPostTime())), 10, 400, Look.DIM);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.leftMargin = Look.px(6);
        line.addView(when, wp);
        tx.addView(line);
        String code = code(title, body);
        if (code != null) {
            TextView ct = Look.text(c, code, 13, 700, Look.TX);
            ct.setLetterSpacing(0.11f);
            ct.setTag("code");
            tx.addView(ct);
        } else if (body.length() > 0) {
            tx.addView(Look.text(c, body, 11, 400, Look.BODY));
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
        tp.leftMargin = Look.px(8);
        r.addView(tx, tp);
        Look.track(r);
        r.setContentDescription(title);
        r.setOnClickListener(v -> openAlert(s));
        return r;
    }

    private static AlertTarget targetOf(StatusBarNotification alert) {
        return new AlertTarget(alert.getKey(), alert.getPostTime());
    }

    /** Read the current permitted list, not the list behind an open sheet. */
    private StatusBarNotification currentAlert(AlertTarget target) {
        if (NotifListener.hasAccess(app)) {
            for (StatusBarNotification alert : NotifListener.current()) {
                if (target.equals(targetOf(alert))) {
                    if (Launch.permitted(app, alert.getPackageName())) return alert;
                    return null;
                }
            }
        }
        Launch.toast(app, "This alert is no longer available");
        return null;
    }

    void openAlert(StatusBarNotification shown) {
        StatusBarNotification s = currentAlert(targetOf(shown));
        if (s == null) return;
        if (s.getNotification() != null && s.getNotification().contentIntent != null
                && !Launch.permitted(app, s.getNotification().contentIntent.getCreatorPackage())) return;
        if (NotifListener.open(app, s)) {
            app.home();
        } else {
            App a = app.model.byPkg(s.getPackageName());
            if (a == null) Launch.toast(app, "This alert can’t be opened");
            else if (Launch.app(app, a)) app.home();
        }
    }

    /** Hold OK on an alert: its own buttons (a reply opens the keypad), then Snooze and Dismiss. */
    void actions(StatusBarNotification shown) {
        AlertTarget target = targetOf(shown);
        StatusBarNotification s = currentAlert(target);
        if (s == null) return;
        Sheet sh = new Sheet();
        sh.icon = app.model.byPkg(s.getPackageName());
        sh.guardedPackage = s.getPackageName();
        sh.glyph = Icon.NOTIFICATIONS;
        sh.title = title(s).length() > 0 ? title(s).toString() : sh.icon != null ? sh.icon.label : "Alert";
        sh.meta = "";
        for (Notification.Action ac : NotifListener.actions(s)) {
            if (NotifListener.replyInput(ac) != null) {
                sh.add(Icon.MESSAGE, ac.title.toString(), () -> {
                    if (currentAlert(target) == null || !Launch.permitted(app, ac.actionIntent.getCreatorPackage())) return;
                    app.open(new TextEntry(ac.title.toString(), "", "Send", text -> {
                        if (currentAlert(target) != null && Launch.permitted(app, ac.actionIntent.getCreatorPackage()) && !NotifListener.act(app, ac, text)) {
                            Launch.toast(app, "Couldn't send");
                        }
                    }));
                });
            } else {
                sh.add(Icon.CHECK, ac.title.toString(), () -> {
                    if (currentAlert(target) != null && Launch.permitted(app, ac.actionIntent.getCreatorPackage()) && !NotifListener.act(app, ac, null)) {
                        Launch.toast(app, "That didn't work");
                    }
                });
            }
        }
        sh.add(Icon.SNOOZE, "Snooze 1 hour", () -> {
            if (currentAlert(target) != null) NotifListener.snooze(target.key, 60 * 60 * 1000L);
        });
        if (s.isClearable()) sh.add(Icon.CLOSE, "Dismiss", () -> dismiss(target));
        app.open(sh);
    }

    private void dismiss(AlertTarget target) {
        StatusBarNotification current = currentAlert(target);
        if (current != null && current.isClearable()) NotifListener.dismiss(target.key);
    }

    // ---- keys -------------------------------------------------------------------------------------------------

    /** All stops in walk order, as groups: tiles, brightness, each alert, the last row. */
    private List<View> column() {
        List<View> c = new ArrayList<>();
        c.add(tiles.get(0)); // stands for the tile row
        c.add(bright);
        c.addAll(alerts);
        if (last != null) c.add(last);
        return c;
    }

    @Override
    View first() { return tiles.get(0); }

    @Override
    String[] keys() {
        View f = view == null ? null : view.findFocus();
        int ti = tiles.indexOf(f);
        String left = "";
        String centre;
        if (ti == WIFI) centre = wifi.actionLabel();
        else if (ti == BT) centre = bluetooth.actionLabel();
        else if (ti == DND && !dndKnown(dndFilter)) centre = "";
        else if (ti >= 0) centre = on[ti] ? "Off" : "On";
        else if (f == bright) centre = "";
        else if (f != null && f == last) centre = access ? "Clear" : "Open";
        else centre = "Open";
        return new String[]{left, centre, "Home"};
    }

    @Override
    boolean move(int code, KeyEvent e) {
        View f = view.findFocus();
        int ti = tiles.indexOf(f);
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int d = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            if (ti >= 0) Screen.focus(tiles.get((ti + d + tiles.size()) % tiles.size()));
            else if (f == bright) stepBrightness(d);
            app.refreshKeys();
            return true; // alerts have nothing beside them
        }
        if (code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN) return false;
        int d = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
        List<View> col = column();
        if (ti >= 0) lastTile = ti;
        int i = ti >= 0 ? 0 : col.indexOf(f);
        if (i < 0) i = 0;
        int n = (i + d + col.size()) % col.size();
        View to = col.get(n);
        if (n == 0) {
            to = tiles.get(lastTile);
            scroll.smoothScrollTo(0, 0);
        }
        Screen.focus(to);
        app.refreshKeys();
        return true;
    }

    @Override
    void ok() {
        View f = view.findFocus();
        if (f != null && f != bright) f.performClick();
    }

    @Override
    boolean okHold() {
        View f = view.findFocus();
        int ai = alerts.indexOf(f);
        if (ai >= 0) actions(list.get(ai));
        else if (tiles.contains(f)) tilePage(tiles.indexOf(f));
        return true;
    }

    /** Hold OK (or a finger) on a tile: its own page in Shomer Settings. */
    private boolean tilePage(int k) {
        Launch.settingsPage(app, PAGES[k]);
        return true;
    }

    private static final String[] PAGES = {
            "android.settings.WIFI_SETTINGS", "android.settings.BLUETOOTH_SETTINGS",
            "android.settings.SOUND_SETTINGS", "android.settings.ZEN_MODE_SETTINGS"};

    @Override
    void softLeft() { /* No notification-center action or label. */ }

    @Override
    boolean softLeftHold() {
        // No all-task interface is currently authorized/available. Consume without opening a fake history.
        return true;
    }

    @Override
    void softRight() { app.close(); }

    @Override
    boolean digit(int d) { return true; }

    void refreshHeader(long timeMs) {
        TimeZone tz = TimeZone.getDefault();
        SimpleDateFormat d = new SimpleDateFormat("EEE, MMM d", Locale.US);
        d.setTimeZone(tz);
        Date now = new Date(timeMs);
        String civil = d.format(now);
        String hebrew = Hebrew.english(Hebrew.of(now, tz));
        if (!civil.contentEquals(civilDate.getText())) civilDate.setText(civil);
        if (!hebrew.contentEquals(hebrewDate.getText())) hebrewDate.setText(hebrew);
    }

    private void refreshAndPlanHeader() {
        long now = System.currentTimeMillis();
        refreshHeader(now);
        if (view != null) view.postDelayed(headerTicker, 60_000L - Math.floorMod(now, 60_000L) + 50L);
    }

    @Override
    void shown() {
        if (view != null) view.removeCallbacks(headerTicker);
        refreshAndPlanHeader();
        app.model.watchAlerts(watcher);
        if (!NotifListener.hasAccess(app)) NotifListener.rebind(app);
        readTiles();
        reload();
    }

    @Override
    void hidden() {
        if (view != null) view.removeCallbacks(headerTicker);
        app.model.unwatchAlerts(watcher);
        pauseSwitches();
    }

    @Override
    void closed() { hidden(); }
}
