package com.shomer.launcher;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Home settings (mockup 8), two pages. Up/Down walk every row, turning the page at the ends and wrapping;
 * Left/Right change a value (the focused one shows chevrons); OK changes it forward or opens the row's list.
 * No footer or hint lines (owner, Dec 4).
 */
final class SettingsScreen extends Screen {

    static final String CLOCK_BOLD = "clockBold", THEME = "theme", SOFT_KEYS = "softKeysHidden";
    static final String[] THEMES = {"Follow system", "Shomer Light", "Shomer Dark", "Black"};
    /** What each of THEMES is stored as. */
    static final int[] THEME_STORED = {Look.FOLLOW, Look.LIGHT, Look.DARK, Look.BLACK};
    static final String[] SIZES = {"Normal", "Large", "Larger"};
    static final String[] VIEWS = {"Grid 3×3", "Big 2×3", "List"};

    /** One setting. `values` set = it cycles; else OK runs `open`. */
    final class Item {
        final char glyph;
        final String label;
        final String[] values;
        final Runnable open;
        final int page;
        String group;
        Item(int page, String group, char glyph, String label, String[] values, Runnable open) {
            this.page = page; this.group = group; this.glyph = glyph; this.label = label; this.values = values; this.open = open;
        }
    }

    final List<Item> all = new ArrayList<>();
    /** The row views of the page on screen, in order; tests read them. */
    final List<View> items = new ArrayList<>();
    int page, index;
    /** Reset asks once: the first OK arms it, the second resets. */
    boolean resetArmed;
    private Item resetItem;
    private LinearLayout body;
    private TextView meta;
    private final List<TextView> values = new ArrayList<>();
    private final List<TextView[]> chevrons = new ArrayList<>();

    @Override
    View build() {
        Context c = app;
        all.clear();
        all.add(new Item(0, "Home", Icon.SCHEDULE, "Clock style", new String[]{"Thin", "Bold"}, null));
        all.add(new Item(0, "Home", Icon.WB_TWILIGHT, "Home card", new String[]{"Next zman", "Off"}, null));
        all.add(new Item(0, "Home", Icon.WB_TWILIGHT, "Zmanim style", HomeScreen.CARD_STYLES, null));
        all.add(new Item(0, "Home", Icon.PUSH_PIN, "Home apps", null, () -> app.open(new ListScreen.Dock())));
        all.add(new Item(0, "Apps", Icon.APPS, "App pages", VIEWS, null));
        all.add(new Item(0, "Apps", Icon.VISIBILITY_OFF, "Hidden apps", null, () -> app.open(new ListScreen.Hidden())));
        all.add(new Item(0, "Apps", Icon.SORT_BY_ALPHA, "Sort A–Z", null, this::sortAz));
        all.add(new Item(0, "Apps", Icon.RESTART_ALT, "Loop to Home", new String[]{"Off", "On"}, null));
        all.add(new Item(1, "Look", Icon.DARK_MODE, "Theme", THEMES, null));
        all.add(new Item(1, "Look", Icon.FORMAT_SIZE, "Text size", SIZES, null));
        all.add(new Item(1, "Look", Icon.KEYBOARD, "Soft keys", new String[]{"Shown", "Hidden"}, null));
        resetItem = new Item(1, "Reset", Icon.RESTART_ALT, "Reset Home", null, this::reset);
        all.add(resetItem);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout hdr = new LinearLayout(c);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(Look.px(12), Look.px(2), Look.px(12), Look.px(6));
        hdr.addView(Look.text(c, "Home settings", 16, 600, Look.TX), new LinearLayout.LayoutParams(0, -2, 1));
        meta = Look.text(c, "", 11.5f, 400, Look.DIM);
        hdr.addView(meta);
        col.addView(hdr);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        render();
        return col;
    }

    // ---- values ---------------------------------------------------------------------------------------------

    int value(Item it) {
        Prefs p = app.prefs;
        switch (it.label) {
            case "Clock style": return p.getBool(CLOCK_BOLD, false) ? 1 : 0;
            case "Zmanim style": return HomeScreen.cardStyle(p);
            case "Home card": return p.getInt(HomeScreen.CARD_KEY, 0) == 0 ? 0 : 1;
            case "Loop to Home": return p.getBool(AppsScreen.LOOP_KEY, false) ? 1 : 0;
            case "App pages": return Math.max(0, Math.min(2, p.getInt(AppsScreen.VIEW_KEY, AppsScreen.GRID)));
            case "Theme":
                int stored = p.getInt(THEME, Look.FOLLOW);
                for (int i = 0; i < THEME_STORED.length; i++) if (THEME_STORED[i] == stored) return i;
                return 0;
            case "Text size": return Math.max(0, Math.min(2, p.getInt("textSize", 0)));
            case "Soft keys": return p.getBool(SOFT_KEYS, false) ? 1 : 0;
            default: return 0;
        }
    }

    String shown(Item it) {
        if (it.values != null) return it.values[value(it)];
        switch (it.label) {
            case "Home apps": return app.model.dock().size() + " · order, add";
            case "Hidden apps": return app.model.hidden().size() + " hidden";
            case "Reset Home": return resetArmed ? "OK again to reset" : "Press OK";
            default: return "Press OK";
        }
    }

    void change(Item it, int dir) {
        int n = it.values.length, v = ((value(it) + dir) % n + n) % n;
        Prefs p = app.prefs;
        switch (it.label) {
            case "Clock style": p.putBool(CLOCK_BOLD, v == 1); app.model.notifyChanged(); break;
            case "Zmanim style": p.putInt(HomeScreen.CARD_STYLE_KEY, v); break;
            case "Home card": p.putInt(HomeScreen.CARD_KEY, v); app.model.notifyChanged(); break;
            case "Loop to Home": p.putBool(AppsScreen.LOOP_KEY, v == 1); break;
            case "App pages": p.putInt(AppsScreen.VIEW_KEY, v); break;
            case "Theme": p.putInt(THEME, THEME_STORED[v]); app.restyle(); return;
            case "Text size": p.putInt("textSize", v); app.restyle(); return;
            case "Soft keys": p.putBool(SOFT_KEYS, v == 1); app.softKeysShown(v == 0); break;
        }
        paint();
    }

    private void sortAz() {
        List<String> keys = new ArrayList<>();
        for (App a : app.model.pages()) keys.add(a.key);
        app.model.arrange.sortAz(keys, app.model.labels());
        app.model.save();
        Launch.toast(app, "Apps sorted A–Z");
    }

    private void reset() {
        if (!resetArmed) {
            resetArmed = true;
            paint();
            return;
        }
        resetArmed = false;
        app.prefs.reset();
        app.prefs.load(app.model.arrange);
        // Recreation loads reset preferences and discovers apps on the new model.
        app.restyle();
    }

    // ---- drawing --------------------------------------------------------------------------------------------

    private boolean building;

    private void render() {
        Context c = app;
        building = true; // removing the focused row fires a focus change; don't paint half-built rows
        body.removeAllViews();
        items.clear();
        values.clear();
        chevrons.clear();
        meta.setText((page + 1) + " / 2");
        String group = null;
        LinearLayout grp = null;
        for (Item it : all) {
            if (it.page != page) continue;
            if (!it.group.equals(group)) {
                group = it.group;
                TextView cap = Look.text(c, group.toUpperCase(), 10, 700, Look.DIM);
                cap.setLetterSpacing(0.07f);
                cap.setPadding(Look.px(16), Look.px(2), Look.px(16), Look.px(3));
                body.addView(cap);
                grp = new LinearLayout(c);
                grp.setOrientation(LinearLayout.VERTICAL);
                grp.setBackground(Look.round(Look.CARD, 12));
                LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, -2);
                gp.setMargins(Look.px(8), 0, Look.px(8), Look.px(6));
                body.addView(grp, gp);
            }
            grp.addView(row(c, it), new LinearLayout.LayoutParams(-1, Look.px(page == 0 ? 23.5f : 25.5f)));
        }
        building = false;
        paint();
        if (view != null) Screen.focus(items.get(Math.min(index, items.size() - 1)));
    }

    private View row(Context c, Item it) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Look.px(9), 0, Look.px(9), 0);
        Look.stop(r, null, 12);
        TextView g = Look.icon(c, it.glyph, 15, Look.DIM);
        r.addView(g);
        TextView l = Look.text(c, it.label, 12.5f, 400, Look.TX);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = Look.px(8);
        r.addView(l, lp);
        TextView cl = Look.icon(c, Icon.CHEVRON_LEFT, 15, Look.CHEVRON);
        TextView v = Look.text(c, "", 11.5f, 400, Look.DIM);
        TextView cr = Look.icon(c, Icon.CHEVRON_RIGHT, 15, Look.CHEVRON);
        r.addView(cl);
        r.addView(v);
        r.addView(cr);
        Look.track(r);
        r.setOnFocusChangeListener((x, f) -> {
            g.setTextColor(f ? Look.FOCUS_ICON : Look.DIM);
            paint();
        });
        r.setOnClickListener(x -> activate(RenderedRow.currentIndex(items, x, app.top() == this)));
        items.add(r);
        values.add(v);
        chevrons.add(new TextView[]{cl, cr});
        return r;
    }

    private Item itemAt(int i) {
        int k = 0;
        for (Item it : all) if (it.page == page && k++ == i) return it;
        return null;
    }

    /** Values and chevrons for the current state; called after every change. */
    private void paint() {
        if (building) return;
        for (int i = 0; i < items.size(); i++) {
            Item it = itemAt(i);
            boolean f = items.get(i).isFocused();
            TextView v = values.get(i);
            String displayed = shown(it);
            v.setText(displayed);
            items.get(i).setContentDescription(RenderedRow.describe(it.label, displayed));
            v.setTextColor(f ? Look.FOCUS_TX : Look.DIM);
            v.setTypeface(Look.face(f ? 600 : 400));
            int vis = f && it.values != null ? View.VISIBLE : View.GONE;
            chevrons.get(i)[0].setVisibility(vis);
            chevrons.get(i)[1].setVisibility(vis);
        }
        if (app != null) app.refreshKeys();
    }

    Item focused() {
        int i = view == null ? -1 : items.indexOf(view.findFocus());
        return i < 0 ? null : itemAt(i);
    }

    // ---- keys -----------------------------------------------------------------------------------------------

    @Override
    View first() { return items.get(Math.min(index, items.size() - 1)); }

    @Override
    String[] keys() {
        Item it = focused();
        String centre = it == null ? "" : it.values != null ? "Change" : it.label.equals("Reset Home") ? "Reset" : "Open";
        if (it != null && it.label.equals("Sort A–Z")) centre = "Sort";
        return new String[]{"Close", centre, ""};
    }

    @Override
    boolean move(int code, KeyEvent e) {
        int i = items.indexOf(view.findFocus());
        if (i < 0) i = 0;
        Item it = itemAt(i);
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (it != null && it.values != null) change(it, code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            return true;
        }
        if (code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN) return false;
        if (resetArmed) { resetArmed = false; paint(); }
        int d = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
        int j = i + d;
        if (j < 0 || j >= items.size()) {
            page = 1 - page; // two pages: the walk goes on to the other one
            index = d > 0 ? 0 : count(page) - 1;
            render();
        } else {
            index = j;
            Screen.focus(items.get(j));
        }
        return true;
    }

    private int count(int p) {
        int n = 0;
        for (Item it : all) if (it.page == p) n++;
        return n;
    }

    @Override
    void ok() {
        activate(view == null ? -1 : items.indexOf(view.findFocus()));
    }

    private void activate(int at) {
        if (at < 0 || at >= items.size()) return;
        Item it = itemAt(at);
        index = at;
        if (it != resetItem && resetArmed) {
            resetArmed = false;
            paint();
        }
        if (it.values != null) change(it, 1);
        else it.open.run();
    }

    @Override
    void softLeft() { app.close(); }

    @Override
    boolean digit(int d) { return true; }

    @Override
    void shown() { if (view != null) paint(); }

    @Override
    void hidden() { resetArmed = false; }
}
