package com.shomer.launcher;
import org.junit.Test;
import static org.junit.Assert.*;

public class HomeWallpaperPolicyTest {
    @Test public void bothThemeScrimsKeepMutedTextLegible() {
        int light=WallpaperContrast.scrim(true,0),dark=WallpaperContrast.scrim(false,0xffffff);
        assertTrue(WallpaperContrast.ratio(0x4c5b70,WallpaperContrast.blend(0,0xffffff,light))>=4.5);
        assertTrue(WallpaperContrast.ratio(0x9aa4b2,WallpaperContrast.blend(0xffffff,0,dark))>=4.5);
        assertEquals(0,WallpaperContrast.scrim(true,0xF2E5D3));
        assertEquals(0,WallpaperContrast.scrim(false,0x16263B));
    }
    @Test public void duplicateOrStaleDockMoveCannotReverseAnAlreadyAppliedMove() {
        assertTrue(HomeSettingsProvider.validMove(1,0,-1));
        assertFalse(HomeSettingsProvider.validMove(0,1,-1));
        assertFalse(HomeSettingsProvider.validMove(0,2,1));
        assertFalse(HomeSettingsProvider.validMove(-1,0,1));
    }
    @Test(expected=UnsupportedOperationException.class) public void homeProviderDoesNotExposeRawPrefs() { new HomeSettingsProvider().query(null,null,null,null,null); }
}
