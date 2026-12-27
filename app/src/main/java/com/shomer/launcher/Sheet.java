package com.shomer.launcher;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * A bottom sheet over the screen below (mockup 6): a header (icon, name, meta) and a short list of rows.
 * Up/Down walk the rows and wrap; OK runs the focused row; Close (left soft key) and Back close it.
 * Used for an app's options and for an alert's actions.
 */
class Sheet extends Screen {

    static final class Row {
        final char glyph;
        final String text;
        final Runnable run;
        Row(char glyph, String text, Runnable run) { this.glyph = glyph; this.text = text; this.run = run; }
    }

    final List<Row> rows = new ArrayList<>();
    /** The row views, in order; tests read them. */
    final List<View> items = new ArrayList<>();
    String title = "", meta = "";
    /** Header icon: an app's tile, or a glyph when there is no app. */
    App icon;
    String guardedPackage;

    boolean isPolicyBlocked() {
        String pkg = guardedPackage != null ? guardedPackage : icon == null ? null : icon.pkg;
        return app != null && app.model.blocked(pkg);
    }
    char glyph;
    int at;
    private boolean filled;

    @Override
    boolean overlay() { return true; }

    Sheet add(char glyph, String text, Runnable run) {
        rows.add(new Row(glyph, text, run));
        return this;
    }

    /** Fills `rows` (and the header) just before the sheet is built. */
    void fill() {}

    @Override
    View build() {
        Context c = app;
        if (!filled) fill();
        filled = true;
        items.clear();
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0x9E05070A); // rgba(5,7,10,.62): the dimmer over the screen below
        root.setClickable(true);

        LinearLayout sheet = new LinearLayout(c);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Look.round(Look.CARD, 16, Look.EDGE, 1));
        sheet.setPadding(Look.px(6), Look.px(8), Look.px(6), Look.px(6));

        LinearLayout hdr = new LinearLayout(c);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(Look.px(4), 0, Look.px(4), Look.px(7));
        View ic;
        if (icon != null) {
            ic = Tiles.icon(c, icon, 26);
        } else {
            TextView g = Look.icon(c, glyph, 15, 0xFFFFFFFF);
            g.setBackground(Look.round(Look.GLYPH_TILE, 8));
            ic = g;
        }
        hdr.addView(ic, new LinearLayout.LayoutParams(Look.px(26), Look.px(26)));
        TextView name = Look.text(c, title, 13.5f, 600, Look.TX);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = Look.px(8);
        hdr.addView(name, np);
        TextView m = Look.text(c, meta, 10.5f, 400, Look.DIM);
        hdr.addView(m);
        sheet.addView(hdr);
        View line = new View(c);
        line.setBackgroundColor(Look.EDGE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, Look.px(1)));
        lp.bottomMargin = Look.px(4);
        sheet.addView(line, lp);

        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            LinearLayout v = new LinearLayout(c);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setPadding(Look.px(8), 0, Look.px(8), 0);
            Look.stop(v, null, 10);
            TextView g = Look.icon(c, r.glyph, 17, Look.DIM);
            v.addView(g, new LinearLayout.LayoutParams(Look.px(20), -2));
            TextView t = Look.text(c, r.text, 13, 400, Look.TX);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
            tp.leftMargin = Look.px(9);
            v.addView(t, tp);
            Look.track(v);
            v.setOnFocusChangeListener((x, f) -> {
                g.setTextColor(f ? Look.FOCUS_ICON : Look.DIM);
                t.setTypeface(Look.face(f ? 500 : 400));
            });
            v.setContentDescription(r.text);
            final int idx = i;
            v.setOnClickListener(x -> run(idx));
            sheet.addView(v, new LinearLayout.LayoutParams(-1, Look.px(30)));
            items.add(v);
        }

        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        sp.setMargins(Look.px(6), 0, Look.px(6), Look.px(6));
        root.addView(sheet, sp);
        return root;
    }

    @Override
    View first() { return items.isEmpty() ? null : items.get(Math.min(at, items.size() - 1)); }

    @Override
    String[] keys() { return new String[]{"Close", items.isEmpty() ? "" : "Select", ""}; }

    @Override
    boolean move(int code, KeyEvent e) {
        if (items.isEmpty()) return true;
        int i = items.indexOf(view.findFocus());
        if (i < 0) i = 0;
        if (code == KeyEvent.KEYCODE_DPAD_UP) i = (i - 1 + items.size()) % items.size();
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) i = (i + 1) % items.size();
        else return true; // Left/Right stay put: nothing beside the rows
        at = i;
        Screen.focus(items.get(i));
        return true;
    }

    @Override
    void ok() {
        int i = items.indexOf(view.findFocus());
        if (i >= 0) run(i);
    }

    /** Closes the sheet, then runs the row (so a row may open its own screen on top). */
    void run(int i) {
        if (app.top() != this) return;
        if (isPolicyBlocked()) { app.close(); return; }
        Row r = rows.get(i);
        app.close();
        if (r.run != null) r.run.run();
    }

    @Override
    void softLeft() { app.close(); }

    @Override
    boolean digit(int d) { return true; }
}
