package com.shomer.launcher;

import android.content.Context;
import android.icu.text.BreakIterator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Typing on the keypad (multi-tap), for Rename and for a reply to an alert. 2-9 cycle their letters, then
 * their digit; the letter is kept after a pause or another key. 0 = space, 1 = . , ? ! ' - 1. * changes case
 * (Abc, abc, ABC, 123). Back deletes a letter, and on an empty box cancels; hold Back clears. OK saves.
 */
final class TextEntry extends Screen {
    interface Done { void done(String text); }

    static final String[] KEYS = {" 0", ".,?!'-1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9"};
    static final long COMMIT_MS = 900;
    static final int SENTENCE = 0, LOWER = 1, UPPER = 2, DIGITS = 3;
    static final String[] CASE = {"Abc", "abc", "ABC", "123"};

    private final String title, okLabel;
    private final Done done;
    final StringBuilder text = new StringBuilder();
    int caseMode = SENTENCE;
    /** The key being tapped (-1 none) and how many times. */
    int pending = -1, taps;
    TextView box, head;
    View field;

    TextEntry(String title, String initial, String okLabel, Done done) {
        this.title = title;
        this.okLabel = okLabel;
        this.done = done;
        if (initial != null) text.append(initial);
        if (text.length() > 0) caseMode = LOWER;
    }

    @Override
    View build() {
        Context c = app;
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(Look.BG);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout hdr = new LinearLayout(c);
        hdr.setPadding(Look.px(12), Look.px(2), Look.px(12), Look.px(6));
        head = Look.text(c, title, 16, 600, Look.TX);
        hdr.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(hdr);

        LinearLayout f = new LinearLayout(c);
        f.setPadding(Look.px(10), Look.px(8), Look.px(10), Look.px(8));
        Look.stop(f, Look.round(Look.CARD, 12, Look.LINE, 1), 12);
        box = new TextView(c);
        box.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Look.px(15) * Look.text);
        box.setTextColor(Look.light() ? Look.FOCUS_TX : Look.TX);
        box.setTypeface(Look.face(500));
        box.setMaxLines(5);
        f.addView(box, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.setMargins(Look.px(8), 0, Look.px(8), 0);
        f.setMinimumHeight(Look.px(40));
        col.addView(f, fp);
        field = f;
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        draw();
        return root;
    }

    /** The text with a cursor; the letter still being tapped is underlined. */
    private void draw() {
        android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder(text);
        if (pending >= 0 && text.length() > 0) {
            s.setSpan(new android.text.style.UnderlineSpan(), text.length() - 1, text.length(), 0);
            s.setSpan(new android.text.style.ForegroundColorSpan(Look.MATCH), text.length() - 1, text.length(), 0);
        }
        int st = s.length();
        s.append("|");
        s.setSpan(new android.text.style.ForegroundColorSpan(Look.ACC), st, st + 1, 0);
        box.setText(s);
        if (app != null) app.refreshKeys();
    }

    String value() { return text.toString(); }

    @Override
    View first() { return field; }

    @Override
    String[] keys() { return new String[]{"Cancel", okLabel, CASE[caseMode]}; }

    @Override
    boolean move(int code, KeyEvent e) {
        commit();
        return true; // one field: the D-pad has nowhere to go
    }

    private final Runnable commitLater = this::commit;

    void commit() {
        if (pending < 0) return;
        pending = -1;
        taps = 0;
        if (caseMode == SENTENCE && text.length() > 0 && Character.isLetter(text.charAt(text.length() - 1))) caseMode = LOWER;
        if (view != null) view.removeCallbacks(commitLater);
        draw();
    }

    @Override
    boolean digit(int d) {
        if (caseMode == DIGITS) {
            commit();
            text.append((char) ('0' + d));
            draw();
            return true;
        }
        if (d == 0) {
            commit();
            text.append(' ');
            draw();
            return true;
        }
        String keys = KEYS[d];
        if (pending == d) {
            taps++;
            text.setLength(text.length() - 1);
        } else {
            commit();
            pending = d;
            taps = 0;
        }
        char ch = keys.charAt(taps % keys.length());
        if (Character.isLetter(ch) && (caseMode == UPPER || caseMode == SENTENCE)) ch = Character.toUpperCase(ch);
        text.append(ch);
        view.removeCallbacks(commitLater);
        view.postDelayed(commitLater, COMMIT_MS);
        draw();
        return true;
    }

    @Override
    boolean star() {
        // Advance from the displayed mode; committing a pending initial may itself lower the case.
        int next = (caseMode + 1) % CASE.length;
        commit();
        caseMode = next;
        draw();
        return true;
    }

    @Override
    boolean pound() {
        commit();
        return true;
    }

    @Override
    void softRight() { star(); }

    @Override
    void ok() {
        commit();
        String v = value();
        app.close();
        done.done(v);
    }

    @Override
    void softLeft() {
        app.close();
    }

    @Override
    boolean back() {
        if (text.length() == 0) return false; // empty: Back cancels
        pending = -1;
        view.removeCallbacks(commitLater);
        // Delete a displayed character as a unit, including its marks or joined emoji.
        BreakIterator characters = BreakIterator.getCharacterInstance(Locale.ROOT);
        characters.setText(text.toString());
        text.setLength(Math.max(0, characters.preceding(text.length())));
        draw();
        return true;
    }

    @Override
    boolean backHold() {
        pending = -1;
        text.setLength(0);
        caseMode = SENTENCE;
        draw();
        return true;
    }

    @Override
    void closed() {
        if (view != null) view.removeCallbacks(commitLater);
    }
}
