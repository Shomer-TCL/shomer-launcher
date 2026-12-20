package com.shomer.launcher;

import org.junit.Test;

import static com.shomer.launcher.BluetoothTile.Press.*;
import static com.shomer.launcher.BluetoothTile.State.OFF;
import static com.shomer.launcher.BluetoothTile.State.ON;
import static com.shomer.launcher.BluetoothTile.State.TURNING_ON;
import static org.junit.Assert.*;

public class BluetoothTileTest {
    static final class FakeAdapter implements BluetoothTile.Adapter {
        BluetoothTile.State actual = OFF;
        Boolean requested;
        boolean accepts = true;
        boolean inaccessible;
        boolean denyRequest;

        @Override public BluetoothTile.State state() {
            if (inaccessible) throw new SecurityException();
            return actual;
        }

        @Override public boolean requestEnabled(boolean enabled) {
            if (denyRequest) throw new SecurityException();
            requested = enabled;
            return accepts;
        }
    }

    @Test
    public void waitsForActualStateAndDoesNotSendADuplicateToggle() {
        BluetoothTile tile = new BluetoothTile();
        FakeAdapter adapter = new FakeAdapter();
        assertEquals(REQUESTED, tile.press(adapter));
        assertTrue(adapter.requested);
        assertFalse(tile.on());
        assertEquals("Wait", tile.actionLabel());
        assertEquals(BUSY, tile.press(adapter));

        adapter.actual = TURNING_ON;
        tile.refresh(adapter);
        assertFalse(tile.on());
        assertTrue(tile.busy());
        adapter.actual = ON;
        tile.refresh(adapter);
        assertTrue(tile.on());
        assertFalse(tile.busy());
        assertEquals("Off", tile.actionLabel());

        adapter.actual = OFF; // system settings can turn it off, without a tile press
        tile.refresh(adapter);
        assertFalse(tile.on());
        assertEquals("On", tile.actionLabel());
    }

    @Test
    public void rejectedOrDeniedRequestsNeverFlipTheState() {
        BluetoothTile tile = new BluetoothTile();
        FakeAdapter adapter = new FakeAdapter();
        adapter.actual = ON;
        adapter.accepts = false;
        assertEquals(REJECTED, tile.press(adapter));
        assertFalse(adapter.requested);
        assertTrue(tile.on());
        assertFalse(tile.busy());

        adapter.denyRequest = true;
        assertEquals(REJECTED, tile.press(adapter));
        assertTrue(tile.on());
        assertFalse(tile.busy());
    }

    @Test
    public void aMissingOrInaccessibleAdapterRemainsUnavailable() {
        BluetoothTile tile = new BluetoothTile();
        assertEquals(UNAVAILABLE, tile.press(null));
        assertEquals("", tile.actionLabel());
        FakeAdapter adapter = new FakeAdapter();
        adapter.inaccessible = true;
        assertEquals(UNAVAILABLE, tile.press(adapter));
        assertNull(adapter.requested);
    }

    @Test
    public void timesOutWithoutShowingAChangeAndAllowsARetry() {
        BluetoothTile tile = new BluetoothTile();
        FakeAdapter adapter = new FakeAdapter();
        assertEquals(REQUESTED, tile.press(adapter));
        assertTrue(tile.finishWait(adapter));
        assertFalse(tile.on());
        assertEquals("On", tile.actionLabel());
        assertEquals(REQUESTED, tile.press(adapter));
    }
}
