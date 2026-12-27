package com.shomer.launcher;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * A plain full-screen list in the settings look: a header (title, meta), rows of icon + text + value.
 * Up/Down walk the rows and wrap; OK runs the focused row. Used for Home apps, Hidden apps and the app picker.
 * `fill()` builds the rows and runs again whenever the screen comes back or `refill()` is called.
 */
abstract class ListScreen extends Screen implements Model.Listener {

    enum Action { ADD_APP }

    static final class Row {
        final Object key;
        final App app;
        final char glyph;
        final String text, value;
        final Runnable run;
        Row(Object key, App app, char glyph, String text, String value, Runnable run) {
            this.key = key;
            this.app = app; this.glyph = glyph; this.text = text; this.value = value; this.run = run;
        }
    }

    final List<Row> rows = new ArrayList<>();
    final List<View> items = new ArrayList<>();
    private LinearLayout box;
    private TextView titleV, metaV;
    private int at;

    abstract String title();
    String meta() { return ""; }
    abstract void fill();
    String okLabel() { return "Select"; }
    String empty() { return "Nothing here"; }

    void add(App a, String text, String value, Runnable run) { rows.add(new Row(a.key, a, (char) 0, text, value, run)); }
    void add(Action action, char glyph, String text, String value, Runnable run) {
        rows.add(new Row(action, null, glyph, text, value, run));
    }

    @Override
    View build() {
        Context c = app;
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout hdr = new LinearLayout(c);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(Look.px(12), Look.px(2), Look.px(12), Look.px(6));
        titleV = Look.text(c, "", 16, 600, Look.TX);
        hdr.addView(titleV, new LinearLayout.LayoutParams(0, -2, 1));
        metaV = Look.text(c, "", 11.5f, 400, Look.DIM);
        hdr.addView(metaV);
        col.addView(hdr);
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, Look.px(6));
        sv.addView(box, new FrameLayout.LayoutParams(-1, -2));
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        app.model.listen(this);
        refill();
        return col;
    }

    /** Builds the rows again, keeping the same app or action focused when it remains in the list. */
    void refill() {
        View f = view == null ? null : view.findFocus();
        int fi = items.indexOf(f);
        if (fi >= 0) at = fi;
        Object selected = at >= 0 && at < rows.size() ? rows.get(at).key : null;
        rows.clear();
        fill();
        if (selected != null) {
            for (int i = 0; i < rows.size(); i++) {
                if (selected.equals(rows.get(i).key)) {
                    at = i;
                    break;
                }
            }
        }
        titleV.setText(title());
        metaV.setText(meta());
        box.removeAllViews();
        items.clear();
        Context c = app;
        if (rows.isEmpty()) {
            TextView e = Look.text(c, empty(), 12.5f, 400, Look.DIM);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, Look.px(16), 0, 0);
            box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        }
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            LinearLayout v = new LinearLayout(c);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setPadding(Look.px(8), 0, Look.px(9), 0);
            v.setClipChildren(false);
            Look.stop(v, Look.round(Look.CARD, 12), 12);
            View ic;
            if (r.app != null) {
                FrameLayout t = Tiles.icon(c, r.app, 24);
                Tiles.setBadge(t, 0);
                ic = t;
            } else {
                ic = Look.icon(c, r.glyph, 17, Look.DIM);
            }
            v.addView(ic, new LinearLayout.LayoutParams(Look.px(24), Look.px(24)));
            TextView t = Look.text(c, r.text, 13, 400, Look.TX);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
            tp.leftMargin = Look.px(9);
            v.addView(t, tp);
            TextView val = Look.text(c, r.value == null ? "" : r.value, 11.5f, 400, Look.DIM);
            v.addView(val);
            Look.track(v);
            v.setOnFocusChangeListener((x, fo) -> {
                t.setTypeface(Look.face(fo ? 500 : 400));
                val.setTextColor(fo ? Look.FOCUS_TX : Look.DIM);
            });
            v.setContentDescription(RenderedRow.describe(r.text, r.value));
            v.setOnClickListener(x -> {
                int at = RenderedRow.currentIndex(items, x, app.top() == this);
                if (at >= 0) run(at);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Look.px(34));
            lp.setMargins(Look.px(8), 0, Look.px(8), Look.px(4));
            box.addView(v, lp);
            items.add(v);
        }
        if (view != null && !items.isEmpty() && (fi >= 0 || view.findFocus() == null)) {
            Screen.focus(items.get(Math.min(at, items.size() - 1)));
        }
        if (app != null) app.refreshKeys();
    }

    void run(int i) {
        at = i;
        Row r = rows.get(i);
        if (r.run != null) r.run.run();
    }

    @Override
    View first() { return items.isEmpty() ? null : items.get(Math.min(at, items.size() - 1)); }

    @Override
    String[] keys() { return new String[]{"Back", items.isEmpty() ? "" : okLabel(), ""}; }

    @Override
    boolean move(int code, KeyEvent e) {
        if (items.isEmpty()) return true;
        int i = items.indexOf(view.findFocus());
        if (i < 0) i = 0;
        if (code == KeyEvent.KEYCODE_DPAD_UP) i = (i - 1 + items.size()) % items.size();
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) i = (i + 1) % items.size();
        else return true;
        at = i;
        Screen.focus(items.get(i));
        return true;
    }

    @Override
    void ok() {
        int i = items.indexOf(view.findFocus());
        if (i >= 0) run(i);
    }

    @Override
    void softLeft() { app.close(); }

    @Override
    boolean digit(int d) { return true; }

    @Override
    public void changed() { if (view != null) refill(); }

    @Override
    void shown() { refill(); }

    @Override
    void closed() { app.model.unlisten(this); }

    // ---- the three lists -------------------------------------------------------------------------------------

    /** Settings › Home apps: the dock in order; OK gives Move up/down and Remove; the last row adds an app. */
    static final class Dock extends ListScreen {
        @Override String title() { return "Home apps"; }
        @Override String meta() { return app.model.dock().size() + " of " + Arrange.DOCK_MAX; }
        @Override
        void fill() {
            List<App> d = app.model.dock();
            for (int i = 0; i < d.size(); i++) {
                App a = d.get(i);
                final int place = i;
                add(a, a.label, "" + (i + 1), () -> options(d, place));
            }
            if (d.size() < Arrange.DOCK_MAX) add(Action.ADD_APP, Icon.PUSH_PIN, "Add an app", "", () -> app.open(new Pick()));
        }

        /** Swaps two dock apps by key (the dock may also hold apps not installed now). */
        private void swap(String x, String y) {
            List<String> k = app.model.arrange.dock;
            int i = k.indexOf(x), j = k.indexOf(y);
            if (i < 0 || j < 0) return;
            k.set(i, y);
            k.set(j, x);
            app.model.save();
        }

        private void options(List<App> d, int place) {
            App a = d.get(place);
            int n = d.size();
            Sheet s = new Sheet();
            s.icon = a;
            s.title = a.label;
            s.meta = "Home · place " + (place + 1);
            if (place > 0) s.add(Icon.KEYBOARD_ARROW_UP, "Move up", () -> swap(a.key, d.get(place - 1).key));
            if (place < n - 1) s.add(Icon.KEYBOARD_ARROW_DOWN, "Move down", () -> swap(a.key, d.get(place + 1).key));
            if (n > 1) s.add(Icon.CLOSE, "Remove from home", () -> {
                if (!app.model.removeFromDock(a.key)) Launch.toast(app, "That shortcut can’t be removed now");
            });
            s.add(Icon.EDIT, "Rename", () -> app.open(new TextEntry("Rename", a.label, "Save", name -> app.model.rename(a, name))));
            app.open(s);
        }
    }

    /** Picks an app to pin to Home. */
    static final class Pick extends ListScreen {
        @Override String title() { return "Add to home"; }
        @Override String empty() { return "Every app is on Home"; }
        @Override String okLabel() { return "Add"; }
        @Override
        void fill() {
            for (App a : app.model.reachable()) {
                if (app.model.arrange.dockHas(a.key)) continue;
                add(a, a.label, "", () -> {
                    if (app.model.arrange.pin(a.key)) {
                        app.model.save();
                        app.close();
                    } else {
                        Launch.toast(app, "Home is full");
                    }
                });
            }
        }
    }

    /** Settings › Hidden apps: OK shows the app in Apps again. */
    static final class Hidden extends ListScreen {
        @Override String title() { return "Hidden apps"; }
        @Override String empty() { return "No hidden apps"; }
        @Override String okLabel() { return "Show"; }
        @Override
        void fill() {
            for (App a : app.model.hidden()) add(a, a.label, "", () -> {
                app.model.arrange.unhide(a.key);
                app.model.save();
            });
        }
    }
}
