package com.shomer.launcher2;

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
}
