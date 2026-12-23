package com.shomer.launcher;

import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

/**
 * One screen (or overlay sheet) on {@link HomeActivity}'s stack. The pattern is thooton's Print app
 * (Shomer-TCL/print, print/print/android/app/src/main/java/com/print/xp3/Screen.java): the view is built once
 * when the screen opens and kept while screens above it come and go, so going back finds it as it was left,
 * focus included; the activity routes every key here first. Added for the launcher: named key hooks
 * (OK, soft keys, holds, digits, Call) so the activity decides press-versus-hold in one place.
 */
abstract class Screen {

    HomeActivity app;
    View view;
    private View lastFocus;
    private Integer previousAccessibility;

    /** An overlay draws over the screen below it (dimmed), which can't take focus while it is up. */
    boolean overlay() { return false; }

    abstract View build();

    /** What has the focus when the screen first opens (never null for a screen with focusable views). */
    abstract View first();

    void shown() {}
    void hidden() {}
    void closed() {}

    /** Soft-key labels: left, centre (OK), right. Empty string = nothing. */
    abstract String[] keys();

    /** A D-pad press (or repeat); true when handled. Unhandled moves go to Android's focus search. */
    boolean move(int keyCode, KeyEvent e) { return false; }

    /** The delayed OK action may act only on the target held on its down event. */
    Object releaseTarget(int keyCode) {
        return HomeActivity.isOk(keyCode) && view != null ? view.findFocus() : null;
    }

    void ok() {}
    boolean okHold() { return false; }
    void softLeft() {}
    boolean softLeftHold() { return false; }
    void softRight() {}
    boolean softRightHold() { return false; }
    /** Back: true when the screen dealt with it itself (deleted a digit, say); false closes the screen. */
    boolean back() { return false; }
    boolean backHold() { return false; }
    /** 0-9; true when used. */
    boolean digit(int d) { return false; }
    /** A held 0-9; true when used (then its release does nothing). */
    boolean digitHold(int d) { return false; }
    boolean star() { return false; }
    boolean pound() { return false; }
    boolean poundHold() { return false; }
    boolean call() { return false; }
    /** Any other key, raw, before the activity's own handling; true when handled. */
    boolean key(KeyEvent e) { return false; }

    void remember() {
        View f = view == null ? null : view.findFocus();
        if (f != null) lastFocus = f;
    }

    /** The view to focus when the screen comes back: the last focused one if it is still there. */
    View restore() {
        if (lastFocus != null && lastFocus.isAttachedToWindow() && lastFocus.getVisibility() == View.VISIBLE
                && within(lastFocus)) return lastFocus;
        return first();
    }

    void forget() { lastFocus = null; }

    View lastFocus() { return lastFocus; }

    void setLastFocus(View v) { lastFocus = v; }

    boolean within(View v) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == view) return true;
        return false;
    }

    /** Focuses `v` now if it can take it, else right after the next layout (thooton's post pattern). */
    static void focus(View v) {
        if (v == null) return;
        if (!v.requestFocus()) v.post(v::requestFocus);
    }

    void block(boolean blocked) {
        if (view == null) return;
        if (view instanceof ViewGroup) ((ViewGroup) view).setDescendantFocusability(
                blocked ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (blocked) {
            if (previousAccessibility == null) previousAccessibility = view.getImportantForAccessibility();
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        } else if (previousAccessibility != null) {
            view.setImportantForAccessibility(previousAccessibility);
            previousAccessibility = null;
        }
    }
}
