package com.shomer.launcher;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * All apps (mockups 2 and 3), in the layout the person picked in Settings ("appsView"): a 3×3 grid, a big
 * 2×3 grid, or a list with a keypad (T9) filter. D-pad: in a grid Right/Left walk the tiles row by row and
 * Down/Up column by column, on over the pages (GridNav); in the list Up/Down walk the rows across pages and
 * Left/Right turn the page. Left on the grid's very first app, or on the list's first page, goes back to Home:
 * a fresh press only, so holding Left stops there. Optional Loop to Home also exits at the Up/Right/Down boundaries. Every app is reachable; the focus is always on an app (or, when a
 * filter matches nothing, on the filter bar). In a grid, keys 2-9 start the keypad search: the list opens
 * with that letter typed, and Back past the last letter goes back to the grid. Hold OK opens the app's options.
 * No hint lines (owner, Dec 4): only the soft-key labels say what keys do.
 */
final class AppsScreen extends Screen implements Model.Listener {

    static final String VIEW_KEY = "appsView";
    static final String LOOP_KEY = "appsLoopHome";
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
    /** The grid mode a keypad search was started from, or -1 (the list is the person's own choice). */
    int from = -1;
    private String fromKey;

    /** The stops on the current page, in order; tests read them. */
    final List<View> items = new ArrayList<>();
    TextView title, meta, filterText;
    LinearLayout dots, body;
    View filterBar, cursor;
    TextView emptyMessage;

    /** Move mode (mockup 7): the slot the app came from, or -1; `base` is the order before the move. */
    int moveFrom = -1;
    private List<App> base;

    boolean moving() { return moveFrom >= 0; }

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
        Look.track(fb);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, Look.px(30));
        fp.setMargins(Look.px(8), 0, Look.px(8), Look.px(6));
        col.addView(fb, fp);
        filterBar = fb;

        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setClipChildren(false);
        body.setClipToPadding(false);
        col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        // The tiles fit the real body height: the TCL screen leaves less room than three full tiles need.
        body.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) body.post(this::fitTiles);
        });

        app.model.listen(this);
        if (moving()) render(); // drawn again mid-move: the order being tried stays
        else load(null);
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
        filterText.setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
        boolean empty = shown.isEmpty();
        boolean none = list && empty;
        String emptyLabel = filter.isEmpty() ? "No apps available" : "No matching apps";
        filterBar.setContentDescription(none ? RenderedRow.describe(emptyLabel, filter) : null);
        filterBar.setFocusable(none);
        filterBar.setFocusableInTouchMode(none);

        body.removeAllViews();
        items.clear();
        int per = perPage(), from = page * per, n = GridNav.onPage(shown.size(), per, page);
        emptyMessage = null;
        if (empty) {
            emptyMessage = Look.text(app, emptyLabel, 13, 400, Look.DIM);
            emptyMessage.setGravity(Gravity.CENTER);
            emptyMessage.setPadding(Look.px(8), Look.px(10), Look.px(8), Look.px(10));
            if (!list) {
                Look.stop(emptyMessage, null, 10);
                Look.track(emptyMessage);
            }
            body.addView(emptyMessage, new LinearLayout.LayoutParams(-1, -2));
        } else if (list) {
            for (int i = 0; i < n; i++) body.addView(row(shown.get(from + i)), rowParams());
        } else {
            body.setPadding(Look.px(8), 0, Look.px(8), 0);
            int cols = cols(), rows = per / cols;
            for (int r = 0; r < rows; r++) {
                LinearLayout line = new LinearLayout(app);
                line.setClipChildren(false);
                for (int k = 0; k < cols; k++) {
                    int s = r * cols + k;
                    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, tileHeight(rows), 1);
                    if (k > 0) tp.leftMargin = Look.px(4);
                    if (s < n) line.addView(tile(shown.get(from + s), s), tp);
                    else line.addView(new View(app), tp);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                if (r > 0) lp.topMargin = Look.px(4);
                body.addView(line, lp);
            }
        }
        if (list || empty) body.setPadding(0, 0, 0, 0);

        int pages = GridNav.pages(shown.size(), per);
        if (empty) {
            meta.setText(list ? "List" : "");
        } else if (list) {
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
        title.setText(moving() ? "Move " + shown.get(index).label : "Apps");
        if (view != null) focusIndex();
        if (app != null) app.refreshKeys();
    }

    /**
     * One tile's height for `rows` rows: the full tile (74, or 68 while moving) when it fits, else what the
     * body really has, less the 4 px gaps between the rows. Before the first layout the full tile is used.
     */
    int tileHeight(int rows) {
        int full = Look.px(moving() ? 68 : 74);
        int h = body == null ? 0 : body.getHeight() - body.getPaddingTop() - body.getPaddingBottom();
        if (h <= 0 || rows <= 0) return full;
        return Math.max(1, Math.min(full, (h - Look.px(4) * (rows - 1)) / rows));
    }

    /** Sets every grid tile to {@link #tileHeight} for the body's current height. */
    void fitTiles() {
        if (body == null || mode == LIST || shown.isEmpty()) return;
        int rows = perPage() / cols(), h = tileHeight(rows);
        for (int r = 0; r < body.getChildCount(); r++) {
            if (!(body.getChildAt(r) instanceof LinearLayout)) continue;
            LinearLayout line = (LinearLayout) body.getChildAt(r);
            for (int k = 0; k < line.getChildCount(); k++) {
                View t = line.getChildAt(k);
                ViewGroup.LayoutParams lp = t.getLayoutParams();
                if (lp != null && lp.height != h) {
                    lp.height = h;
                    t.setLayoutParams(lp);
                }
            }
        }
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
        t.setOnFocusChangeListener((v, f) -> {
            name.setTextColor(f ? Look.light() ? Look.FOCUS_TX : Look.TX : Look.LABEL);
            name.setTypeface(Look.face(f ? 600 : 400));
            icon.setScaleX(f ? 1.08f : 1f);
            icon.setScaleY(f ? 1.08f : 1f);
        });
        final int at = page * perPage() + slot;
        if (moving() && at == index) {
            t.setSelected(true);
            t.setScaleX(1.06f);
            t.setScaleY(1.06f);
            t.setTranslationY(-Look.px(3));
            char[] g = {Icon.KEYBOARD_ARROW_UP, Icon.KEYBOARD_ARROW_DOWN, Icon.KEYBOARD_ARROW_LEFT, Icon.KEYBOARD_ARROW_RIGHT};
            int[] grav = {Gravity.TOP | Gravity.CENTER_HORIZONTAL, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
                    Gravity.START | Gravity.TOP, Gravity.END | Gravity.TOP};
            for (int k = 0; k < 4; k++) {
                TextView ar = Look.icon(c, g[k], 14, Look.CHEVRON);
                FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-2, -2, grav[k]);
                if (k == 0) ap.topMargin = -Look.px(1);
                if (k == 1) ap.bottomMargin = -Look.px(2);
                if (k >= 2) { ap.topMargin = Look.px(26); ap.leftMargin = Look.px(1); ap.rightMargin = Look.px(1); }
                t.addView(ar, ap);
            }
        } else if (moving() && at == moveFrom) {
            icon.setAlpha(0.45f);
            name.setAlpha(0.5f);
        }
        t.setOnClickListener(this::openRendered);
        t.setContentDescription(a.accessibilityLabel());
        items.add(t);
        return t;
    }

    private View row(App a) {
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
        Look.track(r);
        r.setOnClickListener(this::openRendered);
        r.setContentDescription(a.accessibilityLabel());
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
        return filterBar.isFocusable() ? filterBar : emptyMessage;
    }

    @Override
    View restore() {
        return first(); // the views are rebuilt per page; the index is what is remembered
    }

    @Override
    String[] keys() {
        int pages = GridNav.pages(shown.size(), perPage());
        if (moving()) return new String[]{pages > 1 ? "Prev" : "", "Place", pages > 1 ? "Next" : ""};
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
        int to = p * perPage() + Math.min(slot, GridNav.onPage(shown.size(), perPage(), p) - 1);
        if (moving()) moveTo(to); else go(to);
    }

    /** Starts moving the focused app (grids only). */
    void startMove() {
        if (mode == LIST || index < 0) return;
        base = new ArrayList<>(shown);
        moveFrom = index;
        render();
    }

    /** The preview: the moved app in slot `to`, the app that was there in the slot it came from. */
    void moveTo(int to) {
        if (to < 0 || to >= base.size()) return;
        shown.clear();
        shown.addAll(base);
        App a = shown.get(moveFrom);
        shown.set(moveFrom, shown.get(to));
        shown.set(to, a);
        index = to;
        page = to / perPage();
        render();
    }

    void place() {
        List<String> keys = new ArrayList<>();
        for (App a : base) keys.add(a.key);
        int from = moveFrom, to = index;
        moveFrom = -1;
        base = null;
        app.model.arrange.swap(keys, from, to);
        app.model.save(); // redraws through changed(), focus staying on the moved app
        if (from == to) render();
    }

    void cancelMove() {
        if (!moving()) return;
        shown.clear();
        shown.addAll(base);
        index = moveFrom;
        page = index / perPage();
        moveFrom = -1;
        base = null;
        render();
    }

    @Override
    boolean move(int code, KeyEvent e) {
        if (shown.isEmpty()) return true;
        int dir;
        // In a right-to-left language the page is drawn mirrored: the first app is at the right.
        boolean mirrored = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: dir = GridNav.UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dir = GridNav.DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: dir = mirrored ? GridNav.RIGHT : GridNav.LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dir = mirrored ? GridNav.LEFT : GridNav.RIGHT; break;
            default: return false;
        }
        boolean loop = app.prefs.getBool(LOOP_KEY, false);
        // Preserve the original row/column traversal and soft-key page cycle. Only
        // physical directional boundary movement uses the optional Home exit.
        int to = index;
        if (mode == LIST) {
            if (dir == GridNav.UP) to = Math.max(0, index - 1);
            else if (dir == GridNav.DOWN) to = Math.min(shown.size() - 1, index + 1);
            else {
                int pages = GridNav.pages(shown.size(), perPage());
                int nextPage = Math.max(0, Math.min(pages - 1, page + (dir == GridNav.LEFT ? -1 : 1)));
                if (nextPage != page) {
                    turn(dir == GridNav.LEFT ? -1 : 1);
                    return true;
                }
            }
        } else to = GridNav.move(index, shown.size(), cols(), perPage(), dir);
        if (to == index) {
            boolean goHome = dir == GridNav.LEFT && (mode == LIST ? page == 0 : index == 0)
                    || loop && ((dir == GridNav.UP && index == 0)
                            || dir == GridNav.RIGHT && (mode != LIST || index == shown.size() - 1)
                            || dir == GridNav.DOWN);
            if (goHome && !moving() && e.getRepeatCount() == 0) app.home();
            return true;
        }
        if (moving()) moveTo(to); else go(to);
        return true;
    }

    private void openRendered(View tapped) {
        int slot = RenderedRow.currentIndex(items, tapped, app.top() == this);
        if (slot >= 0 && !moving()) open(page * perPage() + slot);
    }

    private void open(int i) {
        if (i >= 0 && i < shown.size()) Launch.app(app, shown.get(i));
    }

    @Override
    void ok() {
        if (moving()) place();
        else open(index);
    }

    /** Hold OK: the focused app's options (move, rename, pin, hide). */
    @Override
    boolean okHold() {
        if (moving()) return true;
        App a = focusedApp();
        if (a != null) app.open(new OptionsSheet(a, mode == LIST ? -1 : index % perPage(), mode == LIST ? -1 : page,
                mode == LIST ? null : () -> {
                    App current = focusedApp();
                    if (current != null && a.key.equals(current.key)) startMove();
                    else Launch.toast(app, "App is no longer selected");
                }));
        return true;
    }

    App focusedApp() { return index >= 0 && index < shown.size() ? shown.get(index) : null; }

    @Override
    void softLeft() {
        if (moving()) turn(-1);
        else if (mode != LIST && page > 0) turn(-1);
        else app.home();
    }

    @Override
    void softRight() {
        if (moving()) turn(1);
        else if (mode == LIST) clear();
        else turn(1);
    }

    @Override
    boolean back() {
        if (moving()) {
            cancelMove();
            return true;
        }
        if (mode == LIST && !filter.isEmpty()) {
            if (filter.length() == 1 && from >= 0) backToGrid();
            else setFilter(filter.substring(0, filter.length() - 1));
            return true;
        }
        // Apps is pushed from Home. Pop it as Back so Home can restore its dock focus.
        app.close();
        return true;
    }

    @Override
    boolean backHold() {
        if (moving()) {
            cancelMove();
            return true;
        }
        if (mode == LIST && !filter.isEmpty()) {
            if (from >= 0) backToGrid();
            else clear();
            return true;
        }
        app.home();
        return true;
    }

    void clear() {
        if (from >= 0) backToGrid();
        else if (!filter.isEmpty()) setFilter("");
    }

    /** Ends a search started from a grid: back to that grid, on the app that had the focus. */
    private void backToGrid() {
        mode = from;
        from = -1;
        filter = "";
        String k = fromKey;
        fromKey = null;
        load(k);
    }

    private void setFilter(String f) {
        filter = f;
        index = 0;
        load(null);
    }

    @Override
    boolean digit(int d) {
        if (moving()) return true;
        if (d < 2) return true; // 0 and 1 carry no letters
        if (mode != LIST) {
            // A grid turns into the list for the search; the person's saved layout stays as it is.
            App a = focusedApp();
            fromKey = a == null ? null : a.key;
            from = mode;
            mode = LIST;
            filter = String.valueOf(d);
            index = 0;
            load(null);
            return true;
        }
        setFilter(filter + d);
        return true;
    }

    /** # switches between the grid and the list, and remembers it. */
    @Override
    boolean pound() {
        if (moving()) return true;
        String keep = index >= 0 && index < shown.size() ? shown.get(index).key : null;
        mode = mode == LIST ? (from >= 0 ? from : GRID) : LIST;
        from = -1;
        fromKey = null;
        filter = "";
        app.prefs.putInt(VIEW_KEY, mode);
        load(keep);
        return true;
    }

    @Override
    Object releaseTarget(int keyCode) {
        if (!HomeActivity.isOk(keyCode)) return super.releaseTarget(keyCode);
        App a = focusedApp();
        if (a == null) return null;
        // A rebuilt badge keeps the same Open target. A Move also owns its slot.
        return moving() ? "move:" + mode + ":" + index + ":" + a.key : "open:" + mode + ":" + a.key;
    }

    @Override
    public void changed() {
        Object previous = releaseTarget(KeyEvent.KEYCODE_DPAD_CENTER);
        if (moving()) {
            List<App> live = app.model.pages();
            boolean sameLayout = live.size() == base.size();
            for (int i = 0; sameLayout && i < live.size(); i++) {
                sameLayout = live.get(i).key.equals(base.get(i).key);
            }
            if (sameLayout) {
                // A badge/label refresh is not a grid change. Repaint without dropping the move.
                base = live;
                moveTo(index);
                return;
            }
            cancelMove(); // app availability or order changed; don't place against a stale grid
        }
        String keep = index >= 0 && index < shown.size() ? shown.get(index).key : null;
        load(keep);
        if (!java.util.Objects.equals(previous, releaseTarget(KeyEvent.KEYCODE_DPAD_CENTER))) {
            // Also reject an old OK if its app comes back before release.
            app.invalidateOk(this);
        }
    }

    @Override
    void closed() { app.model.unlisten(this); }
}
