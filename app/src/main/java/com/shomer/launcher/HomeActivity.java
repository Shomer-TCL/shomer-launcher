package com.shomer.launcher;

import android.app.Activity;
import android.app.NotificationManager;
import android.media.AudioManager;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The launcher: one activity, a stack of {@link Screen}s, and every key decided here.
 *
 * D-pad model (from thooton's shared apps, Shomer-TCL/print MainActivity + common/ui BaseActivity):
 * one central dispatchKeyEvent; Back, soft keys, OK and digits act on release (never on a press that a hold
 * took, never on a cancelled key, never on a release whose press went elsewhere); D-pad acts on press and
 * repeats; overlays block focus to the screen below (FOCUS_BLOCK_DESCENDANTS); each screen remembers and
 * restores its focus. Added here: a hold (long press) is decided once for every hold key, and a focus
 * safety net: if a key ever leaves nothing focused, focus goes back where the screen keeps it and the
 * rescue is counted, so the tests fail on any focus loss.
 */
public class HomeActivity extends Activity {
    String drawerSelection; // session-local identity, not a durable or private record

    final List<Screen> stack = new ArrayList<>();
    FrameLayout content;
    private LinearLayout frame;
    private TextView parentalNotice;
    private View statusSpace;
    private TextView skLeft, skCenter, skRight;
    View skBar;
    /** Times focus was found lost and put back (must stay 0; the tests check it). */
    int focusRescues;
    Model model;
    Prefs prefs;
    private int externalRevision;
    private HomeWallpaper wallpaper = HomeWallpaper.original();
    private Boolean wallpaperLight;
    private final java.util.concurrent.ExecutorService wallpaperWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final android.os.Handler wallpaperMain = new android.os.Handler(android.os.Looper.getMainLooper());
    private int wallpaperGeneration;
    private boolean wallpaperLoading, wallpaperPending, wallpaperObserved, wallpaperClosed;
    private final android.database.ContentObserver wallpaperObserver = new android.database.ContentObserver(wallpaperMain) {
        @Override public void onChange(boolean self) { refreshWallpaper(); }
    };

    private final KeyReleases releases = new KeyReleases();
    private boolean bluetoothReceiverRegistered;
    private boolean resumeScreen;
    private boolean soundReceiverRegistered;
    private final BroadcastReceiver soundChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshSoundTiles();
        }
    };
    private final BroadcastReceiver bluetoothChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) refreshBluetoothTiles();
        }
    };
    private boolean wifiReceiverRegistered;
    private final BroadcastReceiver wifiChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshWifiTiles();
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (openedAsAnApp()) return;
        TclMenuBar.beforeContent(this);   // no TCL "dead" soft-key strip over our bar (see TclMenuBar)
        Look.init(this);
        prefs = new Prefs(this);
        Look.text = prefs.textSize();
        Look.use(Look.choose(prefs.getInt(SettingsScreen.THEME, Look.FOLLOW), this));
        model = new Model(this, prefs);
        HomeSettingsProvider.attach(model);
        externalRevision = prefs.getInt(HomeSettingsProvider.REV, 0);

        paintWindow();

        frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        statusSpace = new View(this);
        frame.addView(statusSpace, new LinearLayout.LayoutParams(-1, Look.px(20)));
        parentalNotice = Look.text(this, "Parental controls unavailable · reopen to retry", 10, 500, Look.TX);
        parentalNotice.setGravity(android.view.Gravity.CENTER);
        parentalNotice.setPadding(Look.px(4), Look.px(2), Look.px(4), Look.px(2));
        parentalNotice.setVisibility(model.parental.unavailableState() ? View.VISIBLE : View.GONE);
        frame.addView(parentalNotice, new LinearLayout.LayoutParams(-1, -2));
        model.listen(() -> {
            parentalNotice.setVisibility(model.parental.unavailableState() ? View.VISIBLE : View.GONE);
            Screen visible = top();
            if (visible instanceof Sheet && ((Sheet) visible).isPolicyBlocked()) close();
        });
        content = new FrameLayout(this);
        frame.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        frame.addView(skBar = softBar(), new LinearLayout.LayoutParams(-1, Look.px(30)));
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            ViewGroup.LayoutParams lp = statusSpace.getLayoutParams();
            lp.height = top > 0 ? top : Look.px(20);
            statusSpace.setLayoutParams(lp);
            return insets.consumeSystemWindowInsets();
        });
        setContentView(frame);
        TclMenuBar.afterContent(this);
        frame.getViewTreeObserver().addOnGlobalFocusChangeListener((a, b) -> refreshKeys());

        softKeysShown(!prefs.getBool(SettingsScreen.SOFT_KEYS, false));
        open(new HomeScreen());
        if (reopenSettings >= 0) {
            SettingsScreen st = new SettingsScreen();
            st.page = reopenSettings;
            st.index = reopenIndex;
            reopenSettings = -1;
            open(st);
        }
        model.start();
        try { getContentResolver().registerContentObserver(HomeWallpaper.URI, false, wallpaperObserver); wallpaperObserved = true; } catch (RuntimeException ignored) {}
        refreshWallpaper();
    }

    /** Settings page/row to open again after a restyle (theme, text size, reset). */
    static int reopenSettings = -1, reopenIndex;

    /** Builds the whole window again with the new look, landing back on Settings. */
    void restyle() {
        Screen t = top();
        if (t instanceof SettingsScreen) {
            reopenSettings = ((SettingsScreen) t).page;
            reopenIndex = ((SettingsScreen) t).index;
        }
        recreate();
    }

    /** The page color, and the status bar's icons dark on the light look. */
    private void paintWindow() {
        Window w = getWindow();
        int bars = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (Look.light()) bars |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        w.getDecorView().setSystemUiVisibility(bars);
        w.setBackgroundDrawable(new ColorDrawable(Look.BG));
    }

    @Override
    public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        if (model == null || stack.isEmpty()) return;   // see openedAsAnApp
        int look = Look.choose(prefs.getInt(SettingsScreen.THEME, Look.FOLLOW), this);
        if (look != Look.look) recolor(look);
        refreshWallpaper();
    }

    /**
     * The phone went light or dark while Home is up: every open screen is built again in the new look, where it
     * was. The screens themselves (typed text, an app being moved, an open sheet) stay.
     */
    private void recolor(int look) {
        Look.use(look);
        releases.clear();
        Screen top = top();
        int browse = top instanceof HomeScreen ? ((HomeScreen) top).browse : -1;
        for (Screen s : stack) s.rebuild(s == top);
        paintWindow();
        parentalNotice.setTextColor(Look.TX);
        int at = frame.indexOfChild(skBar), shown = skBar.getVisibility();
        ViewGroup.LayoutParams lp = skBar.getLayoutParams();
        frame.removeView(skBar);
        frame.addView(skBar = softBar(), at, lp);
        skBar.setVisibility(shown);
        attach();
        View f = top.lastFocus();
        Screen.focus(f != null ? f : top.first());
        if (browse >= 0) ((HomeScreen) top).browseTo(browse);
        refreshKeys();
    }

    void softKeysShown(boolean on) {
        skBar.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    /**
     * Opened like an ordinary app ("Open" on its page in Settings), Android would keep a second Home beside the real
     * one. This passes it on to the real one instead.
     */
    private boolean openedAsAnApp() {
        Intent i = getIntent();
        if (i == null || !Intent.ACTION_MAIN.equals(i.getAction()) || !i.hasCategory(Intent.CATEGORY_LAUNCHER)
            || i.hasCategory(Intent.CATEGORY_HOME)) return false;
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(getPackageName())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        if (model == null) {   // see openedAsAnApp
            super.onDestroy();
            return;
        }
        wallpaperClosed = true; wallpaperGeneration++;
        if (wallpaperObserved) try { getContentResolver().unregisterContentObserver(wallpaperObserver); } catch (RuntimeException ignored) {}
        wallpaperWorker.shutdownNow();
        HomeSettingsProvider.detach(model);
        model.stop();
        for (int i = stack.size() - 1; i >= 0; i--) stack.get(i).closed();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // The Home key (or another app's "go home"): back to Home, everything above it closed.
        if (Intent.ACTION_MAIN.equals(intent.getAction())) {
            model.refreshParental();
            home();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        try {
            // Bluetooth broadcasts can come from the privileged Bluetooth process, not system_server.
            // Read the adapter on notification rather than trusting any broadcast-supplied state.
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(bluetoothChanges, filter, Context.RECEIVER_EXPORTED);
            else registerReceiver(bluetoothChanges, filter);
            bluetoothReceiverRegistered = true;
        } catch (SecurityException ignored) {
            // The tile can still query on resume and after a local request.
        }
        registerReceiver(wifiChanges, new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION));   // protected broadcast
        wifiReceiverRegistered = true;
        IntentFilter sound = new IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION);
        sound.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        sound.addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(soundChanges, sound, Context.RECEIVER_EXPORTED);
            else registerReceiver(soundChanges, sound);
            soundReceiverRegistered = true;
        } catch (SecurityException ignored) {
            // Sound tiles can still read actual state on resume and after their own changes.
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) releases.clear();
        super.onWindowFocusChanged(hasFocus);
    }

    @Override
    protected void onStop() {
        model.homeHidden();
        releases.clear();
        Screen screenOnTop = top();
        if (screenOnTop != null) screenOnTop.hidden();
        resumeScreen = true;
        for (Screen screen : stack) {
            if (screen instanceof AlertsScreen) ((AlertsScreen) screen).pauseSwitches();
        }
        if (wifiReceiverRegistered) {
            unregisterReceiver(wifiChanges);
            wifiReceiverRegistered = false;
        }
        if (bluetoothReceiverRegistered) {
            unregisterReceiver(bluetoothChanges);
            bluetoothReceiverRegistered = false;
        }
        if (soundReceiverRegistered) {
            unregisterReceiver(soundChanges);
            soundReceiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (model == null) return;
        if (externalRevision != prefs.getInt(HomeSettingsProvider.REV, 0)) { recreate(); return; }
        model.homeShown();
        refreshWallpaper();
        if (resumeScreen) {
            resumeScreen = false;
            Screen screen = top();
            if (screen != null) screen.shown();
        }
        refreshBluetoothTiles();
        refreshWifiTiles();
        refreshSoundTiles();
    }

    private void refreshSoundTiles() {
        for (Screen screen : stack) {
            if (screen instanceof AlertsScreen) ((AlertsScreen) screen).refreshSoundTiles();
        }
    }

    private void refreshWifiTiles() {
        for (Screen screen : stack) {
            if (screen instanceof AlertsScreen) ((AlertsScreen) screen).refreshWifi();
        }
    }

    private void refreshBluetoothTiles() {
        for (Screen screen : stack) {
            if (screen instanceof AlertsScreen) ((AlertsScreen) screen).refreshBluetooth();
        }
    }

    // ---- the stack (thooton's open / close / replace / home) ----

    Screen top() {
        return stack.isEmpty() ? null : stack.get(stack.size() - 1);
    }

    /** The screen under the top overlays: what the window background follows. */
    Screen base() {
        for (int i = stack.size() - 1; i >= 0; i--) if (!stack.get(i).overlay()) return stack.get(i);
        return null;
    }

    void open(Screen s) {
        Screen below = top();
        if (below != null) {
            below.remember();
            below.hidden();
            below.block(true);
        }
        s.app = this;
        s.view = s.build();
        stack.add(s);
        show(s, s.first());
    }

    void close() {
        if (stack.size() <= 1) return; // Home is never closed.
        Screen gone = stack.remove(stack.size() - 1);
        gone.hidden();
        gone.closed();
        Screen back = top();
        back.block(false);
        show(back, null, true);
    }

    void replace(Screen s) {
        if (stack.size() > 1) {
            Screen gone = stack.remove(stack.size() - 1);
            gone.hidden();
            gone.closed();
            top().block(false);
        }
        open(s);
    }

    /** Back to Home with nothing above it; focus where Home keeps it. */
    void home() {
        while (stack.size() > 1) {
            Screen gone = stack.remove(stack.size() - 1);
            gone.hidden();
            gone.closed();
        }
        Screen h = top();
        if (h == null) return;
        h.block(false);
        show(h, h.first());
    }

    private void show(Screen s, View focus) {
        show(s, focus, false);
    }

    private void show(Screen s, View focus, boolean restore) {
        releases.clear(); // opening and closing a sheet still interrupts a held key
        attach();
        s.shown();
        // shown() may rebuild the rows: a remembered row that is gone gives way to what the screen keeps now
        // A full screen detaches the one underneath it. Restore only after reattaching.
        if (restore || (focus != null && !focus.isAttachedToWindow())) focus = s.restore();
        View target = focus != null ? focus : s.first();
        Screen.focus(target);
        refreshKeys();
    }

    /** Puts the screens that can be seen into the window. */
    private void attach() {
        content.removeAllViews();
        // An overlay keeps every screen below it down to the last full screen visible (dimmed by itself).
        int from = stack.size() - 1;
        while (from > 0 && stack.get(from).overlay()) from--;
        for (int i = from; i < stack.size(); i++) {
            View v = stack.get(i).view;
            if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
            content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        }
        paintBackdrop();
    }

    private void paintBackdrop() {
        if (frame == null || stack.isEmpty()) return;
        Screen b = base();
        // Only Home and Apps gain a picture. Keep status bar and softkeys on their theme surface.
        if ((b instanceof HomeScreen || b instanceof AppsScreen) && wallpaper.custom()) {
            frame.setBackground(wallpaper.drawable(Look.light()));
            statusSpace.setBackgroundColor(Look.BG);
        } else {
            frame.setBackground(b instanceof HomeScreen ? ((HomeScreen) b).backdrop() : null);
            statusSpace.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }
    }

    private void refreshWallpaper() {
        if (wallpaperClosed || model == null) return;
        wallpaperGeneration++;
        if (wallpaperLight != null && wallpaperLight != Look.light()) { wallpaper = HomeWallpaper.original(); paintBackdrop(); }
        if (wallpaperLoading) { wallpaperPending = true; return; }
        wallpaperLoading = true;
        wallpaperMain.postDelayed(() -> {
            if (!wallpaperClosed && wallpaperLoading) { wallpaper=HomeWallpaper.original(); paintBackdrop(); }
        }, 5_000);
        final int generation = wallpaperGeneration;
        final boolean light = Look.light();
        final Context app = getApplicationContext();
        wallpaperWorker.execute(() -> {
            HomeWallpaper next = HomeWallpaper.read(app, light);
            wallpaperMain.post(() -> {
                wallpaperLoading = false;
                if (wallpaperClosed) return;
                if (generation == wallpaperGeneration && light == Look.light()) { wallpaper=next; wallpaperLight=light; paintBackdrop(); }
                if (wallpaperPending) { wallpaperPending=false; refreshWallpaper(); }
            });
        });
    }

    // ---- soft-key bar ----

    private View softBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                new ColorDrawable(Look.LINE), inset(new ColorDrawable(Look.SOFT_BAR))}));
        skLeft = Look.text(this, "", 12.5f, 500, Look.TX);
        skLeft.setPadding(Look.px(10), 0, 0, 0);
        skLeft.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        skCenter = Look.text(this, "", 12f, 600, 0xFFFFFFFF);
        skCenter.setGravity(Gravity.CENTER);
        skCenter.setPadding(Look.px(12), Look.px(2), Look.px(12), Look.px(3));
        skCenter.setBackground(Look.round(Look.ACC, 99));
        skRight = Look.text(this, "", 12.5f, 500, Look.TX);
        skRight.setPadding(0, 0, Look.px(10), 0);
        skRight.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        bar.addView(skLeft, new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout mid = new FrameLayout(this);
        mid.addView(skCenter, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        bar.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(skRight, new LinearLayout.LayoutParams(0, -2, 1));
        return bar;
    }

    private android.graphics.drawable.Drawable inset(android.graphics.drawable.Drawable d) {
        return new android.graphics.drawable.InsetDrawable(d, 0, Math.max(1, Look.px(1)), 0, 0);
    }

    void refreshKeys() {
        Screen s = top();
        if (s == null || skLeft == null) return;
        String[] k = s.keys();
        skLeft.setText(k[0]);
        skCenter.setText(k[1]);
        skCenter.setVisibility(k[1].isEmpty() ? View.INVISIBLE : View.VISIBLE);
        skRight.setText(k[2]);
    }

    String[] softKeyLabels() {
        return new String[]{skLeft.getText().toString(), skCenter.getVisibility() == View.VISIBLE
                ? skCenter.getText().toString() : "", skRight.getText().toString()};
    }

    // ---- keys ----

    static boolean isOk(int code) {
        return code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    static boolean isDpad(int code) {
        return code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    static int digitOf(int code) {
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) return code - KeyEvent.KEYCODE_0;
        if (code >= KeyEvent.KEYCODE_NUMPAD_0 && code <= KeyEvent.KEYCODE_NUMPAD_9) return code - KeyEvent.KEYCODE_NUMPAD_0;
        return -1;
    }

    /** Keys that act on release and may have a hold. */
    private static boolean releaseKey(int code) {
        return isOk(code) || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_SOFT_LEFT
                || code == KeyEvent.KEYCODE_SOFT_RIGHT || code == KeyEvent.KEYCODE_MENU
                || code == KeyEvent.KEYCODE_STAR || code == KeyEvent.KEYCODE_POUND
                || code == KeyEvent.KEYCODE_CALL || code == KeyEvent.KEYCODE_ENDCALL || digitOf(code) >= 0
                || isMessagesKey(code);
    }

    /**
     * The Flip's Messages key: TCL's own key code MESSENGER (289, scan code 30 in matrix-keypad.kl), or ENVELOPE if
     * the ROM's keylayout maps it so. The stock framework mostly keeps both from apps (it opens the messages app
     * itself), so this only catches what it passes on.
     */
    static final int KEYCODE_MESSENGER = 289;

    static boolean isMessagesKey(int code) {
        return code == KEYCODE_MESSENGER || code == KeyEvent.KEYCODE_ENVELOPE;
    }

    void invalidateOk(Screen screen) {
        releases.invalidate(screen, HomeActivity::isOk);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        Screen s = top();
        if (s == null) return super.dispatchKeyEvent(e);
        int code = e.getKeyCode();
        if (s.key(e)) {
            releases.discard(code, e.getDeviceId(), e.getDownTime());
            after();
            return true;
        }
        if (isDpad(code)) {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (!s.move(code, e)) {
                View f = content.findFocus();
                View next = f == null ? null : f.focusSearch(direction(code));
                if (next != null && s.within(next)) next.requestFocus();
            }
            after();
            return true;
        }
        if (!releaseKey(code)) return super.dispatchKeyEvent(e);
        int device = e.getDeviceId();
        long downTime = e.getDownTime();
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.isCanceled()) {
                releases.discard(code, device, downTime);
            } else if (e.getRepeatCount() == 0) {
                releases.down(code, device, downTime, s, s.releaseTarget(code));
            } else if (e.isLongPress()) {
                KeyReleases.Press pending = releases.longPress(code, device, downTime, s, s.releaseTarget(code));
                if (pending != null) {
                    pending.handledHold(hold(s, code));
                    after();
                }
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (releases.up(code, device, downTime, s, s.releaseTarget(code), e.isCanceled())) press(s, code);
            after();
        }
        return true;
    }

    private static int direction(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return View.FOCUS_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return View.FOCUS_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return View.FOCUS_LEFT;
            default: return View.FOCUS_RIGHT;
        }
    }

    private boolean hold(Screen s, int code) {
        if (isOk(code)) return s.okHold();
        int d = digitOf(code);
        if (d >= 0) return s.digitHold(d);
        switch (code) {
            case KeyEvent.KEYCODE_BACK: return s.backHold();
            case KeyEvent.KEYCODE_SOFT_LEFT:
            case KeyEvent.KEYCODE_MENU: return s.softLeftHold();
            case KeyEvent.KEYCODE_SOFT_RIGHT: return s.softRightHold();
            case KeyEvent.KEYCODE_POUND: return s.poundHold();
            default: return false;
        }
    }

    private void press(Screen s, int code) {
        if (isOk(code)) { s.ok(); return; }
        int d = digitOf(code);
        if (d >= 0) { s.digit(d); return; }
        switch (code) {
            case KeyEvent.KEYCODE_BACK:
                if (!s.back()) close();
                return;
            case KeyEvent.KEYCODE_SOFT_LEFT:
            case KeyEvent.KEYCODE_MENU: s.softLeft(); return;
            case KeyEvent.KEYCODE_SOFT_RIGHT: s.softRight(); return;
            case KeyEvent.KEYCODE_STAR: s.star(); return;
            case KeyEvent.KEYCODE_POUND: s.pound(); return;
            case KeyEvent.KEYCODE_CALL:
                if (!s.call()) Launch.callButton(this);
                return;
            case KeyEvent.KEYCODE_ENDCALL: home(); return;
            case KEYCODE_MESSENGER:
            case KeyEvent.KEYCODE_ENVELOPE: Launch.messages(this); return;
            default:
        }
    }

    /** The focus safety net: after every key the top screen must hold the focus. */
    private void after() {
        Screen s = top();
        if (s == null) return;
        View f = content.findFocus();
        if (f == null || !s.within(f)) {
            View back = s.restore();
            if (back != null) {
                focusRescues++;
                back.requestFocus();
            }
        }
        refreshKeys();
    }
}
