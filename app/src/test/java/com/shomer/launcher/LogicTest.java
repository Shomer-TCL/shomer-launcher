package com.shomer.launcher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure-Java logic: grid movement reaches every app, layout rules hold. */
public class LogicTest {

    @Test
    public void mediatekLocationServiceIsNeverShown() {
        assertTrue(AppRules.NEVER.contains("com.mediatek.gnss.nonframeworklbs"));
    }

    @Test
    public void gridEveryAppReachableFromTheFirst() {
        for (int count = 1; count <= 40; count++) {
            Set<Integer> seen = new HashSet<>();
            java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
            q.add(0);
            while (!q.isEmpty()) {
                int i = q.poll();
                if (!seen.add(i)) continue;
                for (int d = 0; d < 4; d++) q.add(GridNav.move(i, count, 3, 9, d));
            }
            assertEquals("count " + count, count, seen.size());
        }
    }

    @Test
    public void gridRightWalksARowThenFlowsToTheNextPage() {
        assertEquals(1, GridNav.move(0, 20, 3, 9, GridNav.RIGHT));
        assertEquals(9, GridNav.move(2, 20, 3, 9, GridNav.RIGHT));
        assertEquals(2, GridNav.move(9, 20, 3, 9, GridNav.LEFT));
        assertEquals(18, GridNav.move(2 + 9, 20, 3, 9, GridNav.RIGHT)); // page 2 row 0 -> page 3 (2 apps)
        assertEquals(0, GridNav.move(19, 20, 3, 9, GridNav.RIGHT));     // last page wraps to the first
        assertEquals(6, GridNav.move(0, 20, 3, 9, GridNav.UP));         // up wraps within the page
    }

    @Test
    public void gridMovesStayInRange() {
        for (int count = 1; count <= 30; count++)
            for (int i = 0; i < count; i++)
                for (int d = 0; d < 4; d++) {
                    int n = GridNav.move(i, count, 3, 9, d);
                    assertTrue(n >= 0 && n < count);
                }
    }

    @Test
    public void arrangeSeedsDockAndKeepsTrioOffPages() {
        Arrange r = new Arrange();
        List<String> keys = Arrays.asList("com.shomer.phone/.M", "com.shomer.messages/.M", "com.shomer.contacts/.M",
                "com.shomer.calendar/.M", "com.shomer.clock/.M", "com.shomer.settings/.M", "org.example/.M");
        r.sync(keys, new HashMap<>());
        assertEquals(4, r.dockShown(keys).size());
        List<String> pages = r.pages(keys);
        assertFalse(pages.contains("com.shomer.phone/.M"));
        assertTrue(pages.contains("com.shomer.calendar/.M"));
        assertEquals("com.shomer.clock/.M", pages.get(0));
        assertFalse(r.hide("com.shomer.settings/.M"));
        assertTrue(r.hide("org.example/.M"));
        assertFalse(r.pages(keys).contains("org.example/.M"));
        // Messages switched off, then back: it returns to its dock place.
        List<String> less = new ArrayList<>(keys);
        less.remove("com.shomer.messages/.M");
        r.sync(less, new HashMap<>());
        assertEquals(3, r.dockShown(less).size());
        r.sync(keys, new HashMap<>());
        assertEquals("com.shomer.messages/.M", r.dockShown(keys).get(1));
    }

    static App app(String label) {
        return new App(new android.content.ComponentName("p." + label, "p." + label + ".M"), label, 'x', 0);
    }

    @Test
    public void t9CombiningMarksKeepCanonicalNameBoundariesAndFullHighlights() {
        assertArrayEquals(new int[]{0, 4}, T9.match("Caf\u00e9teria", "2233"));
        assertArrayEquals(new int[]{0, 5}, T9.match("Cafe\u0301teria", "2233"));
        assertEquals(null, T9.match("Caf\u00e9teria", "83742"));
        assertEquals(null, T9.match("Cafe\u0301teria", "83742"));
        assertArrayEquals(new int[]{6, 5}, T9.match("Cafe\u0301 Teria", "83742"));
        assertArrayEquals(new int[]{4, 5}, T9.match("Ab-\u0301Teria", "83742"));
        assertArrayEquals(new int[]{1, 5}, T9.match("\u0301Teria", "83742"));
    }

    @Test
    public void t9_matchesNameAndWordStarts_bestFirst() {
        assertEquals('2', T9.digit('C'));
        assertEquals('9', T9.digit('z'));
        assertEquals('2', T9.digit('\u00e1')); // accents count as their letter
        assertEquals(0, T9.digit(' '));
        int[] m = T9.match("Calculator", "22");
        assertEquals(0, m[0]);
        assertEquals(2, m[1]);
        m = T9.match("Android Settings", "738");
        assertEquals(8, m[0]);
        assertEquals(null, T9.match("Clock", "22"));
        assertEquals(null, T9.match("Ab Cd", "2223")); // never across words
        assertEquals(null, T9.match("Ab\tCd", "2223"));
        assertEquals(null, T9.match("Ab\u00a0Cd", "2223"));
        assertEquals(null, T9.match("Ab\u05d0Cd", "2223"));
        List<App> apps = new ArrayList<>();
        for (String n : new String[]{"Camera", "Phone", "Calendar", "My Calc", "Calculator", "Clock"}) apps.add(app(n));
        List<String> got = new ArrayList<>();
        for (App x : T9.filter(apps, "22")) got.add(x.label);
        assertEquals(Arrays.asList("Calculator", "Calendar", "Camera", "My Calc"), got);
        assertEquals(6, T9.filter(apps, "").size());
    }
}
