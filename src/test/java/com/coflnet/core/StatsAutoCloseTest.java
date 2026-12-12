package com.coflnet.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StatsAutoCloseTest {
    private static final String TITLE = "Stats & Equipment";

    @Test
    void armedMatchingTitleClosesAfterHalfSecondOnceUploaded() {
        var c = new StatsAutoClose();
        c.arm(0);
        c.onContainerScreen(TITLE, 1_000);
        c.noteUploaded(TITLE);
        assertFalse(c.shouldClose(1_499));
        assertTrue(c.shouldClose(1_500));
        assertFalse(c.shouldClose(1_600));
    }

    @Test
    void waitsForUploadButNotForever() {
        var c = new StatsAutoClose();
        c.arm(0);
        c.onContainerScreen(TITLE, 1_000);
        assertFalse(c.shouldClose(1_600));
        assertTrue(c.shouldClose(3_500));
    }

    @Test
    void expiredFlagDoesNotClose() {
        var c = new StatsAutoClose();
        c.arm(0);
        c.onContainerScreen(TITLE, 5_000);
        c.noteUploaded(TITLE);
        assertFalse(c.shouldClose(10_000));
    }

    @Test
    void otherTitleDisarms() {
        var c = new StatsAutoClose();
        c.arm(0);
        c.onContainerScreen("Large Chest", 100);
        c.onContainerScreen(TITLE, 200);
        c.noteUploaded(TITLE);
        assertFalse(c.shouldClose(5_000));
    }

    @Test
    void playerInitiatedStatsNeverCloses() {
        var c = new StatsAutoClose();
        c.onContainerScreen(TITLE, 100);
        c.noteUploaded(TITLE);
        assertFalse(c.shouldClose(10_000));
    }

    @Test
    void titleMatchToleratesColorCodes() {
        assertTrue(StatsAutoClose.isStatsTitle("§aStats & Equipment"));
        assertTrue(StatsAutoClose.isStatsTitle(" stats & equipment "));
        assertFalse(StatsAutoClose.isStatsTitle("Stats"));
        var c = new StatsAutoClose();
        c.arm(0);
        c.onContainerScreen("§aStats & Equipment", 100);
        c.noteUploaded("§aStats & Equipment");
        assertTrue(c.shouldClose(600));
    }

    @Test
    void commandMatchIsCaseInsensitiveAndExact() {
        assertTrue(StatsAutoClose.isStatsCommand(" /STATS "));
        assertFalse(StatsAutoClose.isStatsCommand("/stats Ekwav"));
        assertFalse(StatsAutoClose.isStatsCommand(null));
    }

    @Test
    void playerClosingEarlyCancelsPendingClose() {
        var c = new StatsAutoClose();
        c.arm(0);
        c.onContainerScreen(TITLE, 100);
        c.noteUploaded(TITLE);
        c.onNoScreen();
        assertFalse(c.shouldClose(1_000));
    }
}
