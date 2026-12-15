package com.shomer.launcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class LayoutPersistenceTest {
    @Test
    public void disablementDoesNotLosePageOrderHiddenStateOrDock() {
        Arrange layout = new Arrange();
        String alpha = "example.alpha/.Main";
        String beta = "example.beta/.Main";
        String gamma = "example.gamma/.Main";
        List<String> available = List.of(alpha, beta, gamma);
        layout.sync(available, Map.of());
        assertTrue(layout.hide(beta));
        layout.swap(layout.pages(available), 0, 1);
        assertTrue(layout.pin(gamma));
        List<String> expectedOrder = new ArrayList<>(layout.order);

        List<String> disabled = List.of(alpha);
        layout.sync(disabled, Map.of());
        assertEquals(List.of(alpha), layout.pages(disabled));
        assertEquals(List.of(alpha), layout.reachable(disabled));
        assertTrue(layout.hiddenShownNowhere(disabled).isEmpty());
        assertTrue(layout.dockShown(disabled).isEmpty());
        assertEquals(expectedOrder, layout.order);

        layout.sync(available, Map.of());
        assertEquals(List.of(gamma, alpha), layout.pages(available));
        assertTrue(layout.hiddenShownNowhere(available).contains(beta));
        assertEquals(List.of(gamma), layout.dockShown(available));
        assertFalse(layout.reachable(available).contains(beta));
        assertEquals(expectedOrder, layout.order);
    }

    @Test
    public void newlyAvailableAppIsAddedWithoutDiscardingUnavailableEntries() {
        Arrange layout = new Arrange();
        String saved = "example.saved/.Main";
        String fresh = "example.fresh/.Main";
        layout.sync(List.of(saved), Map.of());
        layout.sync(List.of(fresh), Map.of());
        assertEquals(List.of(fresh), layout.pages(List.of(fresh)));
        layout.sync(List.of(saved, fresh), Map.of());
        assertEquals(List.of(saved, fresh), layout.pages(List.of(saved, fresh)));
    }
    @Test
    public void dockPreviewDoesNotMutateSavedOrderUntilPlace() {
        List<String> dock = new ArrayList<>(List.of("phone", "absent", "messages", "contacts"));
        List<String> shown = List.of("phone", "messages", "contacts");
        Arrange.DockPreview preview = new Arrange.DockPreview(dock, shown, "messages");
        preview.step(1);
        assertEquals(List.of("phone", "contacts", "messages"), preview.shown());
        assertEquals(List.of("phone", "absent", "messages", "contacts"), dock);
        assertTrue(preview.place(dock, shown));
        assertEquals(List.of("phone", "absent", "contacts", "messages"), dock);
    }

    @Test
    public void dockPreviewRejectsReplacementAndDoesNotUndoOtherLayoutChanges() {
        List<String> dock = new ArrayList<>(List.of("phone", "messages", "contacts"));
        List<String> shown = List.copyOf(dock);
        Arrange.DockPreview preview = new Arrange.DockPreview(dock, shown, "messages");
        preview.step(-1);
        assertFalse(preview.place(dock, List.of("phone", "contacts")));
        assertEquals(shown, dock);
        dock.set(2, "calendar");
        assertFalse(preview.place(dock, List.copyOf(dock)));
        assertEquals(List.of("phone", "messages", "calendar"), dock);
    }
}
