package com.shomer.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Phone-keypad (T9) matching, pure and unit-tested: "22" matches the names whose start, or the start of any
 * word in them, spells A/B/C then A/B/C ("Calculator", "Calendar", "Camera"). Names that match at their very
 * start come first, then word-start matches, each alphabetically.
 */
final class T9 {
    private T9() {}

    /** The keypad digit for a letter or digit, or 0 for anything else (spaces, punctuation). */
    static char digit(char ch) {
        ch = Character.toLowerCase(ch);
        if (ch >= '0' && ch <= '9') return ch;
        if (ch < 'a' || ch > 'z') {
            String s = Normalizer.normalize(String.valueOf(ch), Normalizer.Form.NFD);
            ch = s.isEmpty() ? ch : Character.toLowerCase(s.charAt(0));
            if (ch < 'a' || ch > 'z') return 0;
        }
        if (ch <= 'c') return '2';
        if (ch <= 'f') return '3';
        if (ch <= 'i') return '4';
        if (ch <= 'l') return '5';
        if (ch <= 'o') return '6';
        if (ch <= 's') return '7';
        if (ch <= 'v') return '8';
        return '9';
    }

    /** Where `digits` matches `name`: {start, length} in name's chars, or null. Start-of-name wins. */
    static int[] match(String name, String digits) {
        if (digits == null || digits.isEmpty()) return new int[]{0, 0};
        for (int i = 0; i < name.length(); i++) {
            if (!wordStart(name, i) || digit(name.charAt(i)) == 0) continue;
            int n = at(name, i, digits);
            if (n > 0) return new int[]{i, n};
        }
        return null;
    }

    private static boolean mark(int cp) {
        int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static boolean wordStart(String name, int i) {
        while (i > 0) {
            int previous = name.codePointBefore(i);
            if (!mark(previous)) return !Character.isLetterOrDigit(previous);
            i -= Character.charCount(previous);
        }
        return true;
    }

    /** Chars of name used to spell digits from i (punctuation inside a word is skipped), or 0. */
    private static int at(String name, int i, String digits) {
        int j = i, k = 0;
        while (k < digits.length()) {
            if (j >= name.length()) return 0;
            char d = digit(name.charAt(j));
            if (d == 0) {
                char ch = name.charAt(j);
                // Skip punctuation within a word, not whitespace or unsupported letters.
                if (Character.isWhitespace(ch) || Character.isSpaceChar(ch) || Character.isLetterOrDigit(ch)) return 0;
                j++;
                continue;
            }
            if (d != digits.charAt(k)) return 0;
            j++;
            k++;
        }
        while (j < name.length()) {
            int next = name.codePointAt(j);
            if (!mark(next)) break;
            j += Character.charCount(next);
        }
        return j - i;
    }

    /** The apps matching `digits`, best first. An empty filter keeps them all, in their own order. */
    static List<App> filter(List<App> apps, String digits) {
        if (digits == null || digits.isEmpty()) return new ArrayList<>(apps);
        List<App> start = new ArrayList<>(), word = new ArrayList<>();
        for (App a : apps) {
            int[] m = match(a.label, digits);
            if (m == null) continue;
            (m[0] == 0 ? start : word).add(a);
        }
        Collections.sort(start, (x, y) -> x.label.compareToIgnoreCase(y.label));
        Collections.sort(word, (x, y) -> x.label.compareToIgnoreCase(y.label));
        start.addAll(word);
        return start;
    }
}
