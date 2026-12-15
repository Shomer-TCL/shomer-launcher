package com.shomer.launcher;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class RenderedRowTest {
    @Test public void onlyTheExactCurrentRowOnTheForegroundCanActivate() {
        String stale = new String("same caption");
        String live = new String("same caption");
        List<?> rows = List.of(new Object(), live);
        assertEquals(-1, RenderedRow.currentIndex(rows, stale, true));
        assertEquals(-1, RenderedRow.currentIndex(rows, live, false));
        assertEquals(-1, RenderedRow.currentIndex(rows, null, true));
        assertEquals(1, RenderedRow.currentIndex(rows, live, true));
    }

    @Test public void spokenLabelIncludesTheValueWhenTheRowShowsOne() {
        assertEquals("Clock style, Bold", RenderedRow.describe("Clock style", "Bold"));
        assertEquals("Home apps", RenderedRow.describe("Home apps", ""));
        assertEquals("Hidden apps", RenderedRow.describe("Hidden apps", null));
    }
}
