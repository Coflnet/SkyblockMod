package com.coflnet.core;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class UnreadableSellPriceTest {
    private static final String[] REPORT = {"report", "sell", "price"};

    @Test public void reportGetsTheFailedLoreOnce() {
        UnreadableSellPrice.record("Farming ➜ Wheat", "Sell Instantly", List.of("Inventory: 5 items", "Loading..."), 1000);

        assertArrayEquals(new String[]{"flip"}, UnreadableSellPrice.attachTo(new String[]{"flip"}, 1000));
        String[] report = UnreadableSellPrice.attachTo(REPORT, 2000);
        assertEquals("report sell price \nUnreadable sell price of \"Sell Instantly\" in \"Farming ➜ Wheat\":\n"
                + "Inventory: 5 items\nLoading...", String.join(" ", report));
        assertSame(REPORT, UnreadableSellPrice.attachTo(REPORT, 2000));
    }

    @Test public void oldFailureIsNotAttached() {
        UnreadableSellPrice.record("a ➜ b", "Sell Instantly", List.of("x"), 0);
        assertSame(REPORT, UnreadableSellPrice.attachTo(REPORT, UnreadableSellPrice.VALID_MS + 1));
        assertSame(REPORT, UnreadableSellPrice.attachTo(REPORT, 1));
    }

    @Test public void longLoreIsShortened() {
        UnreadableSellPrice.record("a ➜ b", "Sell Instantly", List.of("x".repeat(10_000)), 0);
        assertEquals(UnreadableSellPrice.MAX_LENGTH + 1, UnreadableSellPrice.attachTo(REPORT, 1)[3].length());
    }
}
