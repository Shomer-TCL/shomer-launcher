package com.shomer.launcher;

import android.app.AlarmManager;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Home (mockup launcher-1-home): clock, date, Hebrew date, the zmanim card and the dock.
 * The card shows the Calendar app's zmanim (its place and the zmanim it has on, see CalendarZmanim): the next one,
 * and on the card Left/Right step through the day's others; OK opens the Calendar's zmanim screen.
 * Keys: Left/Right walk the dock (Left past the first item opens Alerts, Right past the last opens Apps),
 * Up goes to the card, Down back to the dock; soft keys Alerts / Open / Apps, hold right = Home settings;
 * digits, * and # open the phone's dial pad with that key typed; hold 1-9 = that speed dial (1 voicemail),
 * hold # = ring / vibrate, both done by the phone app as in its dialer; Call opens the phone;
 * End comes back here with the focus on the first favorite.
 */
final class HomeScreen extends Screen implements Model.Listener {
    static final String CARD_KEY = "homeCard"; // 0 zmanim, 1 off
    static final String CARD_STYLE_KEY = "zmanimCardStyle";
    static final int BALANCED = 0, TIME_FIRST = 1, MINIMAL = 2;
    static final int MOCK_BALANCED = 3, MOCK_TIME = 4, MOCK_MINIMAL = 5;
    static final String[] CARD_STYLES = {"Balanced", "Time first", "Minimal", "Mockup 1", "Mockup 2", "Mockup 3"};
    private boolean mockStyle() { return cardStyle >= MOCK_BALANCED; }
    private boolean minimalLook() { return cardStyle == MINIMAL || cardStyle == MOCK_MINIMAL; }
    int cardStyle = -1;
    View cardTile, cardDivider, cardDetailsRow;
    static int cardStyle(Prefs prefs) {
        int style = prefs.getInt(CARD_STYLE_KEY, MINIMAL);
        return style >= BALANCED && style <= MOCK_MINIMAL ? style : MINIMAL;
    }
    TextView time, ampm, alarm, date, hdEn, hdHe, cardTitle, cardSub, cardAt, cardIn, cardIcon, cardMsg;
    View card, alarmRow, cardRight;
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
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        FrameLayout root = new FrameLayout(c) {
            String layoutKey = "";

            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(widthSpec, heightSpec);
                if (card == null || dock == null || card.getVisibility() != View.VISIBLE) return;
                // The dock is fixed to the bottom of Home. Fit only the card's text in its
                // remaining space, including long Hebrew names and larger text settings.
                // Re-fit on content/space changes, not on every clock refresh.
                String key = getMeasuredWidth() + ":" + getMeasuredHeight() + ":" +
                        availableForCard() + ":" + cardStyle + ":" + Look.text + ":" + cardTitle.getText() + ":" +
                        cardSub.getText() + ":" + cardAt.getText() + ":" + cardIn.getText() + ":" + cardMsg.getText();
                if (key.equals(layoutKey)) return;
                layoutKey = key;
                compactCard(false);
                scaleCardText(1f);
                super.onMeasure(widthSpec, heightSpec);
                if (card.getMeasuredHeight() > availableForCard()) {
                    compactCard(true);
                    super.onMeasure(widthSpec, heightSpec);
                }
                for (float factor = .95f; card.getMeasuredHeight() > availableForCard() && factor >= .44f; factor -= .05f) {
                    scaleCardText(factor);
                    super.onMeasure(widthSpec, heightSpec);
                }
            }

            private int availableForCard() {
                FrameLayout.LayoutParams dockParams = (FrameLayout.LayoutParams) dock.getLayoutParams();
                return Math.max(0, getMeasuredHeight() - dock.getMeasuredHeight() -
                        dockParams.bottomMargin - Look.px(3) - (col.getMeasuredHeight() - card.getMeasuredHeight()));
            }
        };
        root.setClipChildren(false);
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
        hdHe = Look.text(c, "", 12.5f, 400, Look.HEBREW);
        hdHe.setTextDirection(View.TEXT_DIRECTION_RTL);
        hd.addView(hdHe);
        col.addView(hd);

        LinearLayout k = new LinearLayout(c);
        k.setOrientation(LinearLayout.VERTICAL);
        card = k;
        configureCard(cardStyle(app.prefs));
        card.setOnClickListener(v -> { if (dockMove == null) openCard(); });
        card.setOnFocusChangeListener((v, f) -> {
            if (!f && browse >= 0) { browse = -1; paintCard(now()); }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.setMargins(Look.px(10), Look.px(8), Look.px(10), 0);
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
        observe();
        tick();
        return root;
    }

    /** Rebuild only the card's contents when the style changes; keep the actual focus stop. */
    private void configureCard(int style) {
        cardStyle = style;
        Context c = app;
        LinearLayout k = (LinearLayout) card;
        k.removeAllViews();
        if (mockStyle()) { configureMockCard(c, k); return; }
        k.setMinimumHeight(0);
        float radius = style == MINIMAL ? 7 : 10;
        Look.stop(k, style == MINIMAL ? Look.round(Look.DOCK_BG, radius)
                : Look.round(Look.DOCK_BG, radius, Look.LINE, 1), radius);
        cardTitle = cardLabel(c, 13, 600, Look.TX);
        cardAt = cardLabel(c, timeSize(), 600, Look.TX);
        cardAt.setTextDirection(View.TEXT_DIRECTION_LTR);
        cardAt.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        cardIn = cardLabel(c, 11, 400, style == MINIMAL ? Look.HEBREW : Look.DIM);
        cardSub = cardLabel(c, 11, 400, Look.DIM);
        cardSub.setGravity(Gravity.CENTER);
        cardMsg = cardLabel(c, 12, 500, Look.TX);
        cardMsg.setGravity(Gravity.CENTER);
        cardMsg.setVisibility(View.GONE);
        cardIcon = Look.icon(c, Icon.LOCAL_FIRE_DEPARTMENT, 14, Look.FIRE);
        FrameLayout tile = new FrameLayout(c);
        tile.setTag(Look.KEEP);
        tile.addView(cardIcon, new FrameLayout.LayoutParams(-1, -1));
        cardTile = tile;
        // The data container disappears in its entirety when Calendar has no data.
        LinearLayout data = new LinearLayout(c);
        data.setOrientation(LinearLayout.VERTICAL);
        data.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cardRight = data;
        cardDivider = null;
        if (style == TIME_FIRST) {
            LinearLayout split = new LinearLayout(c);
            split.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout times = new LinearLayout(c);
            times.setOrientation(LinearLayout.VERTICAL);
            times.addView(cardAt, new LinearLayout.LayoutParams(-1, -2));
            cardIn.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            times.addView(cardIn, new LinearLayout.LayoutParams(-1, -2));
            split.addView(times, new LinearLayout.LayoutParams(0, -2, 1));
            View divider = new View(c);
            divider.setBackgroundColor(Look.LINE);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(Look.px(1), Look.px(30));
            line.leftMargin = line.rightMargin = Look.px(5);
            split.addView(divider, line);
            cardDivider = divider;
            split.addView(cardTitle, new LinearLayout.LayoutParams(0, -2, 1));
            data.addView(split, new LinearLayout.LayoutParams(-1, -2));
            cardDetailsRow = split;
            // Keep the icon object available to the data painter, but never display it here.
            tile.setVisibility(View.GONE);
            k.addView(tile, new LinearLayout.LayoutParams(0, 0));
        } else {
            LinearLayout headline = new LinearLayout(c);
            headline.setGravity(Gravity.CENTER_VERTICAL);
            if (style == BALANCED) {
                headline.addView(tile, new LinearLayout.LayoutParams(Look.px(16), Look.px(16)));
                LinearLayout.LayoutParams name = new LinearLayout.LayoutParams(0, -2, 1);
                name.leftMargin = Look.px(4);
                headline.addView(cardTitle, name);
            } else {
                tile.setVisibility(View.GONE);
                k.addView(tile, new LinearLayout.LayoutParams(0, 0));
                cardTitle.setGravity(Gravity.CENTER);
                headline.addView(cardTitle, new LinearLayout.LayoutParams(-1, -2));
            }
            data.addView(headline, new LinearLayout.LayoutParams(-1, -2));
            if (style == MINIMAL) {
                View divider = new View(c);
                divider.setBackgroundColor(Look.LINE);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Look.px(1));
                lp.topMargin = Look.px(2);
                data.addView(divider, lp);
                cardDivider = divider;
            }
            LinearLayout details = new LinearLayout(c);
            details.setGravity(Gravity.CENTER_VERTICAL);
            // Time gets its natural full width instead of being squeezed by a half-width column.
            details.addView(cardAt, new LinearLayout.LayoutParams(-2, -2));
            cardIn.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams countdown = new LinearLayout.LayoutParams(0, -2, 1);
            countdown.leftMargin = Look.px(5);
            details.addView(cardIn, countdown);
            data.addView(details, new LinearLayout.LayoutParams(-1, -2));
            cardDetailsRow = details;
        }
        data.addView(cardSub, new LinearLayout.LayoutParams(-1, -2));
        k.addView(data, new LinearLayout.LayoutParams(-1, -2));
        k.addView(cardMsg, new LinearLayout.LayoutParams(-1, -2));
        Look.track(k);
        k.setPadding(Look.px(10), Look.px(4), Look.px(10), Look.px(4));
    }

    // The three illustrated concepts use their own opaque palette, spacing and
    // typography. Preserve the already-shipped styles and preference IDs.
    private int mockMuted() { return Look.light() ? 0xff536678 : 0xffabb8c8; }
    private int mockAccent() { return Look.light() ? 0xff1b57b0 : 0xff74aaff; }
    private int mockLine() { return Look.light() ? 0xffb7cde6 : 0xff35445a; }
    private float titleSize() { return cardStyle == MOCK_MINIMAL ? 12.5f : 13; }
    private int mockHeight() { return cardStyle == MOCK_BALANCED ? 62 : cardStyle == MOCK_TIME ? 66 : 58; }

    private void configureMockCard(Context c, LinearLayout k) {
        boolean minimal = cardStyle == MOCK_MINIMAL;
        float radius = minimal ? 7 : 10;
        Look.stop(k, null, radius);
        android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, Look.round(Look.CARD, radius, mockAccent(), 2));
        background.addState(new int[]{android.R.attr.state_selected}, Look.round(Look.CARD, radius, mockAccent(), 2));
        background.addState(new int[]{}, minimal ? Look.round(Look.CARD, radius) :
                Look.round(Look.CARD, radius, mockLine(), 1));
        k.setBackground(background);
        cardTitle = cardLabel(c, titleSize(), 600, Look.TX);
        cardAt = cardLabel(c, timeSize(), 600, Look.TX);
        cardAt.setTextDirection(View.TEXT_DIRECTION_LTR);
        cardAt.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        cardIn = cardLabel(c, 11, 400, minimal ? mockAccent() : mockMuted());
        cardSub = cardLabel(c, 11, 400, mockMuted());
        cardSub.setGravity(Gravity.CENTER);
        cardMsg = cardLabel(c, 12, 500, Look.TX);
        cardMsg.setGravity(Gravity.CENTER);
        cardMsg.setVisibility(View.GONE);
        cardIcon = Look.icon(c, Icon.WB_TWILIGHT, 15, mockAccent());
        FrameLayout tile = new FrameLayout(c);
        tile.addView(cardIcon, new FrameLayout.LayoutParams(-1, -1));
        cardTile = tile;
        LinearLayout data = new LinearLayout(c);
        data.setOrientation(LinearLayout.VERTICAL);
        data.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cardRight = data;
        cardDivider = null;
        if (cardStyle == MOCK_TIME) {
            LinearLayout split = new LinearLayout(c);
            split.setGravity(Gravity.CENTER_VERTICAL);
            split.setMinimumHeight(Look.px(36));
            LinearLayout times = new LinearLayout(c);
            times.setOrientation(LinearLayout.VERTICAL);
            cardAt.setMinHeight(Look.px(22));
            times.addView(cardAt, new LinearLayout.LayoutParams(-1, -2));
            cardIn.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            times.addView(cardIn, new LinearLayout.LayoutParams(-1, -2));
            // The mockup puts the divider at x127, leaving 107 pixels to
            // the time and 87 to the label, minus the small separator gutters.
            split.addView(times, new LinearLayout.LayoutParams(0, -2, 107));
            View divider = new View(c);
            divider.setBackgroundColor(mockLine());
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(Look.px(1), Look.px(36));
            line.leftMargin = Look.px(3); line.rightMargin = Look.px(5);
            split.addView(divider, line);
            cardDivider = divider;
            split.addView(cardTitle, new LinearLayout.LayoutParams(0, -2, 92));
            data.addView(split, new LinearLayout.LayoutParams(-1, -2));
            cardDetailsRow = split;
            tile.setVisibility(View.GONE);
            k.addView(tile, new LinearLayout.LayoutParams(0, 0));
        } else {
            LinearLayout headline = new LinearLayout(c);
            headline.setGravity(Gravity.CENTER_VERTICAL);
            headline.setMinimumHeight(Look.px(16));
            if (cardStyle == MOCK_BALANCED) {
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Look.px(16), Look.px(16));
                // The left glyph starts three pixels before the shared text inset.
                iconParams.leftMargin = -Look.px(3);
                headline.addView(tile, iconParams);
                LinearLayout.LayoutParams name = new LinearLayout.LayoutParams(0, -2, 1);
                name.leftMargin = Look.px(4);
                name.rightMargin = Look.px(2);
                headline.addView(cardTitle, name);
            } else {
                tile.setVisibility(View.GONE);
                k.addView(tile, new LinearLayout.LayoutParams(0, 0));
                cardTitle.setGravity(Gravity.CENTER);
                headline.addView(cardTitle, new LinearLayout.LayoutParams(-1, -2));
            }
            data.addView(headline, new LinearLayout.LayoutParams(-1, -2));
            if (minimal) {
                View divider = new View(c);
                divider.setBackgroundColor(mockLine());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Look.px(1));
                lp.topMargin = Look.px(2);
                data.addView(divider, lp);
                cardDivider = divider;
            }
            LinearLayout details = new LinearLayout(c);
            details.setGravity(Gravity.CENTER_VERTICAL);
            details.setMinimumHeight(Look.px(minimal ? 18 : 21));
            details.addView(cardAt, new LinearLayout.LayoutParams(-2, -2));
            cardIn.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams countdown = new LinearLayout.LayoutParams(0, -2, 1);
            countdown.leftMargin = Look.px(5);
            details.addView(cardIn, countdown);
            data.addView(details, new LinearLayout.LayoutParams(-1, -2));
            cardDetailsRow = details;
        }
        cardSub.setMinHeight(Look.px(13));
        data.addView(cardSub, new LinearLayout.LayoutParams(-1, -2));
        k.addView(data, new LinearLayout.LayoutParams(-1, -2));
        k.addView(cardMsg, new LinearLayout.LayoutParams(-1, -2));
        k.setPadding(Look.px(10), Look.px(4), Look.px(10), Look.px(4));
    }

    private float timeSize() { return cardStyle == MOCK_TIME ? 18 : cardStyle == MOCK_BALANCED ? 16 : cardStyle == TIME_FIRST ? 16 : cardStyle == BALANCED ? 15 : 14; }

    private void compactCard(boolean compact) {
        int pad = Look.px(compact ? 2 : mockStyle() && cardStyle != MOCK_MINIMAL ? 6 : 4);
        if (mockStyle()) card.setMinimumHeight(compact || cardRight.getVisibility() != View.VISIBLE ? 0 : Look.px(mockHeight()));
        if (card.getPaddingTop() != pad) card.setPadding(Look.px(10), pad, Look.px(10), pad);
        LinearLayout.LayoutParams cardParams = (LinearLayout.LayoutParams) card.getLayoutParams();
        int margin = Look.px(compact ? 2 : 8);
        if (cardParams.topMargin != margin) {
            cardParams.topMargin = margin;
            card.setLayoutParams(cardParams);
        }
        for (View row : new View[]{cardDetailsRow, cardSub}) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) row.getLayoutParams();
            int top = mockStyle() ? Look.px(compact ? 0 : cardStyle == MOCK_TIME && row == cardSub ? 4 : 0) : row == cardDetailsRow && cardStyle == TIME_FIRST ? 0 : Look.px(compact ? 1 : 2);
            if (params.topMargin != top) { params.topMargin = top; row.setLayoutParams(params); }
        }
    }

    private void scaleCardText(float factor) {
        setCardTextSize(cardTitle, titleSize(), factor);
        setCardTextSize(cardAt, timeSize(), factor);
        setCardTextSize(cardIn, 11, factor);
        setCardTextSize(cardSub, 11, factor);
        setCardTextSize(cardMsg, 12, factor);
    }

    private static void setCardTextSize(TextView label, float normal, float factor) {
        float px = Math.max(9 * Look.scale, normal * Look.scale * Look.text * factor);
        if (Math.abs(label.getTextSize() - px) > .01f)
            label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
    }

    /** Calendar labels must wrap; Look.text normally forces one line and ellipsizes. */
    private static TextView cardLabel(Context c, float size, int weight, int color) {
        TextView t = Look.text(c, "", size, weight, color);
        t.setSingleLine(false);
        t.setEllipsize(null);
        t.setHorizontallyScrolling(false);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return t;
    }

    /** The window background behind Home: the mockup's radial glow. */
    Drawable backdrop() {
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{Look.GLOW, Look.BG});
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
                n.setTextColor(f ? Look.light() ? Look.FOCUS_TX : Look.TX : Look.DIM);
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
        // Packages changed (the Calendar installed, updated or removed?): read its zmanim again.
        stale = true;
        observe();
        if (view != null) paintCard(now());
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
        stale = true; // the Calendar's zmanim settings may have changed while Home was away
        observe();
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

        paintCard(now);
    }

    // ---- the zmanim card: what the Calendar app shows -------------------------------------------------------

    /** The Calendar's zmanim for the card: today's, or tomorrow's once today's have all passed. */
    private CalendarZmanim day;
    private String dayFor;
    /** The Calendar told us its zmanim settings changed (or Home came back): read them again. */
    private boolean stale = true;
    /** The zman picked with Left/Right on the card (index in day.list), or -1 = the next one. */
    int browse = -1;
    private boolean observing;
    private final ContentObserver calendarChanged = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            stale = true;
            if (view != null) paintCard(now());
        }
    };

    /** Hear the Calendar's changes. Fails while it (or its provider, or our access) is missing: tried again later. */
    private void observe() {
        if (observing) return;
        try {
            app.getContentResolver().registerContentObserver(CalendarZmanim.BASE, true, calendarChanged);
            observing = true;
        } catch (RuntimeException e) {
            observing = false;
        }
    }

    static String dayKey(long now, int plusDays) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, plusDays);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(c.getTimeZone());
        return f.format(c.getTime());
    }

    CalendarZmanim zmanim(long now) {
        String today = dayKey(now, 0);
        boolean fresh = !stale && day != null && today.equals(dayFor)
                && (day.status != CalendarZmanim.OK || !day.date.equals(today) || day.next(now) >= 0);
        if (fresh) return day;
        String had = day == null ? null : day.date;
        stale = false;
        dayFor = today;
        CalendarZmanim d = CalendarZmanim.read(app, today);
        if (d.status == CalendarZmanim.OK && d.next(now) < 0) {
            CalendarZmanim tomorrow = CalendarZmanim.read(app, dayKey(now, 1));
            if (tomorrow.status == CalendarZmanim.OK) d = tomorrow;
        }
        if (d.status != CalendarZmanim.OK || !d.date.equals(had) || browse >= d.list.size()) browse = -1;
        day = d;
        return d;
    }

    /** The index of the zman the card shows. */
    private int shownIndex(CalendarZmanim d, long now) {
        if (browse >= 0 && browse < d.list.size()) return browse;
        int n = d.next(now);
        return n >= 0 ? n : d.list.size() - 1;
    }

    void paintCard(long now) {
        boolean show = app.prefs.getInt(CARD_KEY, 0) == 0 && !app.model.blocked(AppRules.CALENDAR);
        boolean hadFocus = card.hasFocus();
        card.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            if (hadFocus && app.top() == this) { app.invalidateOk(this); Screen.focus(first()); }
            return;
        }
        int style = cardStyle(app.prefs);
        if (style != cardStyle) configureCard(style);
        CalendarZmanim d = zmanim(now);
        String msg = d.message();
        boolean has = msg == null;
        // The card reads in the language of the Calendar's zman names: Hebrew names, right-to-left.
        card.setLayoutDirection(d.hebrew ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        for (TextView t : new TextView[]{cardTitle, cardSub, cardIn, cardMsg}) {
            t.setTextDirection(d.hebrew ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_FIRST_STRONG);
        }
        cardTitle.setGravity(minimalLook() ? Gravity.CENTER :
                (d.hebrew ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        cardTitle.setVisibility(has ? View.VISIBLE : View.GONE);
        cardSub.setVisibility(has ? View.VISIBLE : View.GONE);
        cardRight.setVisibility(has ? View.VISIBLE : View.GONE);
        cardMsg.setVisibility(has ? View.GONE : View.VISIBLE);
        if (!has) {
            cardIcon.setText(String.valueOf(Icon.LOCATION_ON));
            cardIcon.setTextColor(Look.DIM);
            cardMsg.setText(msg);
            card.setContentDescription((d.hebrew ? "זמנים: " : "Zmanim: ") + msg);
            return;
        }
        int i = shownIndex(d, now);
        CalendarZmanim.Zman z = d.list.get(i);
        cardIcon.setText(String.valueOf(NextCard.glyph(z.key)));
        cardIcon.setTextColor(mockStyle() ? mockAccent() : NextCard.color(z.key));
        if (cardStyle == MOCK_TIME && z.label.contains(": ")) {
            // Deliberate first/second line hierarchy from concept 2.
            int colon = z.label.indexOf(": ");
            String label = z.label.substring(0, colon + 1) + "\n" + z.label.substring(colon + 2);
            android.text.SpannableString split = new android.text.SpannableString(label);
            cardTitle.setTypeface(Look.face(400));
            split.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, colon + 1, 0);
            split.setSpan(new android.text.style.RelativeSizeSpan(12f / 13f), colon + 2, label.length(), 0);
            cardTitle.setText(split);
        } else {
            if (cardStyle == MOCK_TIME) cardTitle.setTypeface(Look.face(600));
            cardTitle.setText(z.label);
        }
        // City names are in English only: kept whole ("Brooklyn, NY (Boro Park)") inside the right-to-left line.
        String where = d.hebrew && !d.place.isEmpty() ? "\u2068" + d.place + "\u2069" : d.place;
        if (!d.date.equals(dayKey(now, 0))) where = (d.hebrew ? "מארגן · " : "Tomorrow · ") + where;
        cardSub.setText(where);
        // Keep the exact provider text, but make its AM/PM suffix subordinate and compact.
        String clockText = z.text == null ? "" : z.text;
        android.text.SpannableString at = new android.text.SpannableString(clockText);
        int suffix = clockText.lastIndexOf(' ');
        if (suffix > 0 && suffix < clockText.length() - 1) {
            String tail = clockText.substring(suffix + 1);
            if (tail.equalsIgnoreCase("AM") || tail.equalsIgnoreCase("PM") || CalendarZmanim.hebrewLetters(tail)) {
                at.setSpan(new android.text.style.RelativeSizeSpan(mockStyle() ? (cardStyle == MOCK_TIME ? 9f : 10f) / timeSize() : .72f), suffix + 1, at.length(), 0);
            }
        }
        cardAt.setText(at);
        cardIn.setText(z.at > now ? NextCard.until(now, z.at, d.hebrew) : d.hebrew ? "פריער" : "earlier");
        card.setContentDescription(z.label + ", " + z.text + ", " + cardIn.getText() + ", " + cardSub.getText());
    }

    /** Left/Right on the card: the day's other zmanim, in the Calendar's order. False when there are none. */
    private boolean browseCard(int dir) {
        if (app.model.blocked(AppRules.CALENDAR)) return false;
        CalendarZmanim d = zmanim(now());
        if (d.status != CalendarZmanim.OK) return false;
        int i = shownIndex(d, now()) + dir;
        if (i < 0 || i >= d.list.size()) return true; // the first or last: stay
        browse = i == d.next(now()) ? -1 : i;
        paintCard(now());
        return true;
    }

    /** Shows that zman again after the screen was drawn anew. */
    void browseTo(int i) {
        if (day == null || i >= day.list.size()) return;
        browse = i;
        paintCard(now());
    }

    /** OK or a click on the card: the Calendar's zmanim screen, on the day the card shows. */
    void openCard() {
        CalendarZmanim d = day;
        long epochDay;
        try {
            epochDay = LocalDate.parse(d != null ? d.date : dayKey(now(), 0)).toEpochDay();
        } catch (RuntimeException e) {
            epochDay = LocalDate.now().toEpochDay();
        }
        Launch.zmanim(app, epochDay);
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
        if (f == card && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)
                && browseCard(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1)) return true;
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
        else if (f == card) openCard();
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
    boolean softLeftHold() {
        if (moving < 0) Launch.recents(app);
        return true; // never open Alerts on release after a hold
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
        if (observing) {
            try { app.getContentResolver().unregisterContentObserver(calendarChanged); } catch (RuntimeException ignored) {}
            observing = false;
        }
    }
}
