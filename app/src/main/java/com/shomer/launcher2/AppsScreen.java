package com.shomer.launcher2;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * All apps (mockups 2 and 3), in the layout the person picked in Settings ("appsView"): a 3×3 grid, a big
 * 2×3 grid, or a list with a keypad (T9) filter. D-pad: in a grid all four directions walk the tiles and
 * flow onto the next/previous page at the row's edge (GridNav); in the list Up/Down walk the rows across
 * pages and Left/Right turn the page. Every app is reachable; the focus is always on an app (or, when a
 * filter matches nothing, on the filter bar).
 */
final class AppsScreen extends Screen implements Model.Listener {

    static final String VIEW_KEY = "appsView";
    static final int GRID = 0, BIG = 1, LIST = 2;
    static final int LIST_ROWS = 4;

    int mode = -1;
    /** The apps shown, in order (the filtered list in list mode). */
    final List<App> shown = new ArrayList<>();
    /** The focused app's index in `shown`. */
    int index;
    int page;
    /** The keypad digits typed in list mode. */
    String filter = "";

    /** The stops on the current page, in order; tests read them. */
    final List<View> items = new ArrayList<>();
    TextView title, meta, hint, filterText;
    LinearLayout dots, body;
    View filterBar, cursor, filterHint;

    AppsScreen() {}

    AppsScreen(int mode) { this.mode = mode; }

    int cols() { return mode == BIG ? 2 : 3; }

    int perPage() { return mode == LIST ? LIST_ROWS : mode == BIG ? 6 : 9; }

    @Override
    View build() {
        Context c = app;
        if (mode < 0) mode = Math.max(0, Math.min(2, app.prefs.getInt(VIEW_KEY, GRID)));
        FrameLayout root = new FrameLayout(c);
        root.setClipChildren(false);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout hdr = new LinearLayout(c);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(Look.px(12), Look.px(2), Look.px(12), Look.px(6));
        title = Look.text(c, "Apps", 16, 600, Look.TX);
        hdr.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        meta = Look.text(c, "", 11.5f, 400, Look.DIM);
        hdr.addView(meta);
        dots = new LinearLayout(c);
        dots.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.leftMargin = Look.px(7);
        hdr.addView(dots, dp);
        col.addView(hdr);

        LinearLayout fb = new LinearLayout(c);
        fb.setGravity(Gravity.CENTER_VERTICAL);
        fb.setPadding(Look.px(8), 0, Look.px(8), 0);
        // The bar is a stop only when a filter matches nothing, so the focus always has a home.
        fb.setFocusable(false);
        fb.setDefaultFocusHighlightEnabled(false);
        fb.setBackground(Look.focusable(Look.round(Look.CARD, 10, Look.LINE, 1), 10));
        fb.addView(Look.icon(c, Icon.DIALPAD, 16, Look.DIM));
        filterText = Look.text(c, "", 14, 600, Look.TX);
        filterText.setLetterSpacing(2f / 14f);
        LinearLayout.LayoutParams ftp = new LinearLayout.LayoutParams(-2, -2);
        ftp.leftMargin = Look.px(6);
        fb.addView(filterText, ftp);
        cursor = new View(c);
        cursor.setBackgroundColor(Look.ACC);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Math.max(1, Look.px(1.5f)), Look.px(15));
        cp.leftMargin = Look.px(3);
        fb.addView(cursor, cp);
        fb.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
        TextView fh = Look.text(c, "Back deletes", 10.5f, 400, Look.DIM);
        fb.addView(fh);
        filterHint = fh;
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, Look.px(30));
        fp.setMargins(Look.px(8), 0, Look.px(8), Look.px(6));
        col.addView(fb, fp);
        filterBar = fb;

        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setClipChildren(false);
        body.setClipToPadding(false);
        col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));

        hint = Look.text(c, "", 10.5f, 400, Look.HINT);
        hint.setSingleLine(false);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(Look.px(2), 1f);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        hp.bottomMargin = Look.px(5);
        root.addView(hint, hp);

        app.model.listen(this);
        load(null);
        return root;
    }

    /** Re-reads the apps; keeps the focus on `keep` (an app key) when it is still shown. */
    private void load(String keep) {
        shown.clear();
        List<App> all = mode == LIST ? app.model.reachable() : app.model.pages();
        shown.addAll(mode == LIST ? T9.filter(all, filter) : all);
        int at = -1;
        if (keep != null) for (int i = 0; i < shown.size(); i++) if (shown.get(i).key.equals(keep)) at = i;
        index = at >= 0 ? at : Math.max(0, Math.min(index, shown.size() - 1));
        if (shown.isEmpty()) index = -1;
        page = index < 0 ? 0 : index / perPage();
        render();
    }

    private void render() {
        boolean list = mode == LIST;
        filterBar.setVisibility(list ? View.VISIBLE : View.GONE);
        filterText.setText(filter);
        filterHint.setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
        if (filter.isEmpty()) {
            filterText.setText("Type 2–9 to find");
            filterText.setTextColor(Look.HINT);
            filterText.setTypeface(Look.face(400));
            filterText.setLetterSpacing(0);
            filterText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Look.px(12) * Look.text);
        } else {
            filterText.setTextColor(Look.TX);
            filterText.setTypeface(Look.face(600));
            filterText.setLetterSpacing(2f / 14f);
            filterText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Look.px(14) * Look.text);
        }
        ((LinearLayout) filterBar).removeView(cursor);
        ((LinearLayout) filterBar).addView(cursor, filter.isEmpty() ? 1 : 2);
        boolean none = list && shown.isEmpty();
        filterBar.setFocusable(none);
        filterBar.setFocusableInTouchMode(none);

        body.removeAllViews();
        items.clear();
        int per = perPage(), from = page * per, n = GridNav.onPage(shown.size(), per, page);
        if (list) {
            for (int i = 0; i < n; i++) body.addView(row(shown.get(from + i), from + i), rowParams());
        } else {
            body.setPadding(Look.px(8), 0, Look.px(8), 0);
            int cols = cols(), rows = per / cols;
            for (int r = 0; r < rows; r++) {
                LinearLayout line = new LinearLayout(app);
                line.setClipChildren(false);
                for (int k = 0; k < cols; k++) {
                    int s = r * cols + k;
                    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, Look.px(mode == BIG ? 74 : 74), 1);
                    if (k > 0) tp.leftMargin = Look.px(4);
                    if (s < n) line.addView(tile(shown.get(from + s), s), tp);
                    else line.addView(new View(app), tp);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                if (r > 0) lp.topMargin = Look.px(4);
                body.addView(line, lp);
            }
        }
        if (list) body.setPadding(0, 0, 0, 0);

        int pages = GridNav.pages(shown.size(), per);
        if (list) {
            meta.setText(filter.isEmpty() ? "List · " + (page + 1) + " of " + pages
                    : "List · " + shown.size() + " match");
        } else {
            meta.setText((page + 1) + " of " + pages);
        }
        dots.removeAllViews();
        if (!list && pages > 1) {
            for (int p = 0; p < pages; p++) {
                View d = new View(app);
                d.setBackground(Look.round(p == page ? Look.ACC : Look.DOT, 3));
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Look.px(p == page ? 14 : 5), Look.px(5));
                if (p > 0) l.leftMargin = Look.px(5);
                dots.addView(d, l);
            }
        }
        dots.setVisibility(dots.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        // The hint shows only where it doesn't cover an app.
        if (list) {
            hint.setText(filter.isEmpty() ? "Keys 2–9 find an app (2 = ABC)\nLeft/Right turn the page"
                    : "Keys 2–9 type letters (2 = ABC)\nhold Back clears · Clear shows every app");
            hint.setVisibility(n < LIST_ROWS ? View.VISIBLE : View.GONE);
        } else {
            hint.setText(mode == BIG ? "1–6 open · hold OK for options" : "1–9 open · hold OK for options");
            int rowsUsed = (n + cols() - 1) / cols();
            hint.setVisibility(mode == BIG && rowsUsed >= 3 ? View.GONE : View.VISIBLE);
        }
        if (view != null) focusIndex();
        if (app != null) app.refreshKeys();
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Look.px(44));
        lp.setMargins(Look.px(8), 0, Look.px(8), Look.px(4));
        return lp;
    }

    private View tile(App a, int slot) {
        Context c = app;
        FrameLayout t = new FrameLayout(c);
        t.setClipChildren(false);
        Look.stop(t, null, 14);
        LinearLayout in = new LinearLayout(c);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER);
        in.setClipChildren(false);
        float size = mode == BIG ? 40 : 34;
        View icon = Tiles.icon(c, a, size);
        in.addView(icon, new LinearLayout.LayoutParams(Look.px(size), Look.px(size)));
        TextView name = Look.text(c, a.label, mode == BIG ? 12.5f : 11, 400, Look.LABEL);
        name.setGravity(Gravity.CENTER);
        name.setPadding(Look.px(3), 0, Look.px(3), 0);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = Look.px(5);
        in.addView(name, np);
        t.addView(in, new FrameLayout.LayoutParams(-1, -1));
        TextView num = Look.text(c, String.valueOf(slot + 1), 9, 600, Look.KEYNUM);
        FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        kp.topMargin = Look.px(4);
        kp.leftMargin = Look.px(7);
        t.addView(num, kp);
        t.setOnFocusChangeListener((v, f) -> {
            name.setTextColor(f ? Look.TX : Look.LABEL);
            name.setTypeface(Look.face(f ? 600 : 400));
            num.setTextColor(f ? Look.KEYNUM_F : Look.KEYNUM);
            icon.setScaleX(f ? 1.08f : 1f);
            icon.setScaleY(f ? 1.08f : 1f);
        });
        final int at = page * perPage() + slot;
        t.setOnClickListener(v -> open(at));
        t.setContentDescription(a.label);
        items.add(t);
        return t;
    }

    private View row(App a, int at) {
        Context c = app;
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setClipChildren(false); // the badge hangs over the icon's corner
        r.setPadding(Look.px(8), 0, Look.px(8), 0);
        Look.stop(r, Look.round(Look.CARD, 12), 12);
        r.addView(Tiles.icon(c, a, 30), new LinearLayout.LayoutParams(Look.px(30), Look.px(30)));
        TextView name = Look.text(c, label(a), 14, 500, Look.TX);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = Look.px(10);
        r.addView(name, np);
        r.setOnClickListener(v -> open(at));
        r.setContentDescription(a.label);
        items.add(r);
        return r;
    }

    /** The name with the typed letters picked out (mockup 3). */
    private CharSequence label(App a) {
        int[] m = T9.match(a.label, filter);
        if (m == null || m[1] == 0) return a.label;
        SpannableString s = new SpannableString(a.label);
        s.setSpan(new ForegroundColorSpan(Look.MATCH), m[0], m[0] + m[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), m[0], m[0] + m[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private void focusIndex() {
        View v = first();
        if (v != null) Screen.focus(v);
    }

    @Override
    View first() {
        if (index >= 0 && !items.isEmpty()) return items.get(Math.min(index - page * perPage(), items.size() - 1));
        return filterBar.isFocusable() ? filterBar : null;
    }

    @Override
    View restore() {
        return first(); // the views are rebuilt per page; the index is what is remembered
    }

    @Override
    String[] keys() {
        int pages = GridNav.pages(shown.size(), perPage());
        String open = shown.isEmpty() ? "" : "Open";
        if (mode == LIST) return new String[]{"Home", open, filter.isEmpty() ? "" : "Clear"};
        return new String[]{page == 0 ? "Home" : "Prev", open, pages > 1 ? "Next" : ""};
    }

    /** Moves the focus to app `i`, turning the page if needed. */
    void go(int i) {
        if (i < 0 || i >= shown.size()) return;
        index = i;
        int p = i / perPage();
        if (p != page) {
            page = p;
            render();
        } else {
            focusIndex();
        }
    }

    void turn(int delta) {
        int pages = GridNav.pages(shown.size(), perPage());
        if (pages <= 1 || index < 0) return;
        int p = ((page + delta) % pages + pages) % pages;
        int slot = index - page * perPage();
        go(p * perPage() + Math.min(slot, GridNav.onPage(shown.size(), perPage(), p) - 1));
    }

    @Override
    boolean move(int code, KeyEvent e) {
        if (shown.isEmpty()) return true;
        if (mode == LIST) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP: go((index - 1 + shown.size()) % shown.size()); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: go((index + 1) % shown.size()); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: turn(-1); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: turn(1); return true;
                default: return false;
            }
        }
        int dir;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: dir = GridNav.UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dir = GridNav.DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: dir = GridNav.LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dir = GridNav.RIGHT; break;
            default: return false;
        }
        go(GridNav.move(index, shown.size(), cols(), perPage(), dir));
        return true;
    }

    private void open(int i) {
        if (i >= 0 && i < shown.size()) Launch.app(app, shown.get(i));
    }

    @Override
    void ok() { open(index); }

    @Override
    void softLeft() {
        if (mode != LIST && page > 0) turn(-1);
        else app.home();
    }

    @Override
    void softRight() {
        if (mode == LIST) clear();
        else turn(1);
    }

    @Override
    boolean back() {
        if (mode == LIST && !filter.isEmpty()) {
            setFilter(filter.substring(0, filter.length() - 1));
            return true;
        }
        app.home();
        return true;
    }

    @Override
    boolean backHold() {
        if (mode == LIST && !filter.isEmpty()) {
            clear();
            return true;
        }
        app.home();
        return true;
    }

    void clear() { if (!filter.isEmpty()) setFilter(""); }

    private void setFilter(String f) {
        filter = f;
        index = 0;
        load(null);
    }

    @Override
    boolean digit(int d) {
        if (mode == LIST) {
            if (d >= 2) setFilter(filter + d);
            return true;
        }
        if (d >= 1 && d <= GridNav.onPage(shown.size(), perPage(), page)) {
            go(page * perPage() + d - 1);
            open(index);
        }
        return true;
    }

    /** # switches between the grid and the list, and remembers it. */
    @Override
    boolean pound() {
        String keep = index >= 0 && index < shown.size() ? shown.get(index).key : null;
        mode = mode == LIST ? GRID : LIST;
        filter = "";
        app.prefs.putInt(VIEW_KEY, mode);
        load(keep);
        return true;
    }

    @Override
    public void changed() {
        String keep = index >= 0 && index < shown.size() ? shown.get(index).key : null;
        load(keep);
    }

    @Override
    void closed() { app.model.unlisten(this); }
}
