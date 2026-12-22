package com.coflnet.core;

import com.coflnet.core.HighlightRegistry.Key;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HighlightRegistryTest {
    private static final String ORDERS = "Your Bazaar Orders";

    @BeforeEach
    @AfterEach
    void clear() {
        HighlightRegistry.menuOpened("");
    }

    private static Key order(String menu, String worth, boolean outline) {
        return new Key("SELL Green GiftPrice per unit: 5,138.6 coins", menu, "SELL Green Gift", worth, outline);
    }

    @Test void remainingOrdersStayHighlightedWhenClaimingReopensTheMenu() {
        HighlightRegistry.confirm(order(ORDERS, "Worth 328k coins", false));
        HighlightRegistry.menuOpened(ORDERS);
        assertTrue(HighlightRegistry.isConfirmed(order(ORDERS, "Worth 328k coins", false)));
        assertFalse(HighlightRegistry.isConfirmed(order(ORDERS, "Worth 1.2M coins", false)),
                "another order with the same name and price was never confirmed");
    }

    @Test void goalOutlineIsNotKeptForTheReopenedMenu() {
        HighlightRegistry.confirm(order(ORDERS, "Worth 328k coins", true));
        HighlightRegistry.menuOpened(ORDERS);
        assertFalse(HighlightRegistry.isConfirmed(order(ORDERS, "Worth 328k coins", true)));
    }

    @Test void highlightsDoNotFollowIntoAnotherMenu() {
        Key confirmed = order(ORDERS, "Worth 328k coins", false);
        HighlightRegistry.confirm(confirmed);
        assertFalse(HighlightRegistry.isConfirmed(order("Co-op Bazaar Orders", "Worth 328k coins", false)));
        HighlightRegistry.menuOpened("Co-op Bazaar Orders");
        assertFalse(HighlightRegistry.isConfirmed(confirmed));
    }

    @Test void otherMenusStartWithoutConfirmedHighlights() {
        Key item = new Key("Diamond;1", "Chest", "Diamond", "", false);
        HighlightRegistry.confirm(item);
        assertTrue(HighlightRegistry.isConfirmed(item));
        HighlightRegistry.menuOpened("Chest");
        assertFalse(HighlightRegistry.isConfirmed(item));
    }
}
