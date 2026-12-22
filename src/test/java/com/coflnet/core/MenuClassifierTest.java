package com.coflnet.core;

import java.util.List;
import org.junit.jupiter.api.Test;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

class MenuClassifierTest {
    @Test void pinsHypixelStorageTitles() {
        assertTrue(MenuClassifier.isStorageChest("Ender Chest (2/9)"));
        assertTrue(MenuClassifier.isStorageChest("Large Backpack (Slot #3)"));
        assertTrue(MenuClassifier.isStorageChest("Hunting Toolkit"));
        assertFalse(MenuClassifier.isStorageChest("Bazaar ➜ Oddities"));
    }

    @Test void requiresHypixelTradeShapeAndDivider() {
        assertTrue(MenuClassifier.isTradeTitle(45, "You     VerticleFr"));
        assertTrue(MenuClassifier.isTradeMenu(45, "You     VerticleFr",
                new boolean[]{true, true, true, true, true}));
        assertFalse(MenuClassifier.isTradeMenu(45, "You     VerticleFr",
                new boolean[]{true, true, false, true, true}));
        assertFalse(MenuClassifier.isTradeTitle(54, "You     VerticleFr"));
    }

    @Test void createAuctionTitlesTriggerOnAnyChange() {
        assertTrue(MenuClassifier.shouldReloadOnChestChange("Create BIN Auction", null)); // cleared slot
        assertTrue(MenuClassifier.shouldReloadOnChestChange("Create Auction", "§aSome Item"));
        assertFalse(MenuClassifier.isCreateAuction("Auction House"));
    }

    @Test void orderViewsWaitForInitialContentsAndRefreshOnAllOfferChanges() {
        for (String title : new String[]{"Your Bazaar Orders", "Co-op Bazaar Orders"}) {
            assertFalse(MenuClassifier.shouldLoadDescriptionsOnOpen(title, true));
            assertTrue(MenuClassifier.shouldLoadDescriptionsOnOpen(title, false));
            assertTrue(MenuClassifier.shouldReloadOnChestChange(title, "BUY item"));
            assertTrue(MenuClassifier.shouldReloadOnChestChange(title, null));
        }
        assertTrue(MenuClassifier.shouldLoadDescriptionsOnOpen("Chest", true));
    }

    @Test void ordersAndStorageReadTheProfileTabLine() {
        var tabs = List.of("Area: Hub", "Current Profile: Pear", " §bProfile: §aApple §7♲ ", "Guild: Example");
        for (String title : new String[]{"Your Bazaar Orders", "Co-op Bazaar Orders", "Ender Chest (2/9)",
                "Large Backpack (Slot #3)", "Chest", "Hunting Toolkit"}) {
            assertEquals("Profile: Apple ♲", MenuClassifier.profileTab(title, () -> tabs));
            assertNull(MenuClassifier.profileTab(title, () -> List.of("Area: Hub", "Profile: §a ")));
        }
        assertNull(MenuClassifier.profileTab("Bazaar ➜ Products", () -> fail("Read the tab list")));
    }

    @Test void storageAndOrdinaryMenusDoNotTriggerOnPlainChange() {
        assertFalse(MenuClassifier.shouldReloadOnChestChange("Ender Chest (1/9)", "§aSome Item"));
        assertFalse(MenuClassifier.shouldReloadOnChestChange("Ender Chest (1/9)", "Combine Items"));
        assertFalse(MenuClassifier.shouldReloadOnChestChange("Harp - Hymn", "§aPlain"));
        assertFalse(MenuClassifier.shouldReloadOnChestChange("Experimentation Table", null));
    }

    @Test void markerNamesTriggerInOtherMenus() {
        assertTrue(MenuClassifier.shouldReloadOnChestChange("Anvil", "§aCombine Items"));
        assertTrue(MenuClassifier.shouldReloadOnChestChange("Bazaar Order", "§aFlip Order"));
    }

    @Test void petSitterRefreshesWhenThePetOrHireButtonArrives() {
        assertTrue(MenuClassifier.shouldReloadOnChestChange("Pet Sitter", "§aHire Kat"));
        assertTrue(MenuClassifier.shouldReloadOnChestChange("Pet Sitter", "§5[Lvl 100] Sheep"));
        assertFalse(MenuClassifier.shouldReloadOnChestChange("Another Menu", "§aHire Kat"));
    }

    @Test void minionMenuRequiresSixRowsAndEitherControlInItsOwnSlot() {
        String[] names = new String[54];
        IntFunction<String> tag = slot -> slot == 4 ? "LILY_PAD_GENERATOR_7" : null;
        assertFalse(MenuClassifier.isMinionMenu(54, slot -> names[slot], tag));
        names[48] = "Collect All";
        assertTrue(MenuClassifier.isMinionMenu(54, slot -> names[slot], tag));
        assertFalse(MenuClassifier.isMinionMenu(27, slot -> fail("Read past a small chest"), tag));
        names[48] = null;
        names[53] = " §cPickup Minion ";
        assertTrue(MenuClassifier.isMinionMenu(54, slot -> names[slot], tag));
        names[48] = "Pickup Minion";
        names[53] = "Collect All";
        assertFalse(MenuClassifier.isMinionMenu(54, slot -> names[slot], tag));
    }

    @Test void minionControlsRequireAGeneratorTagInSlotFour() {
        IntFunction<String> name = slot -> slot == 48 ? "Collect All" : null;
        assertTrue(MenuClassifier.isMinionMenu(54, name, slot -> slot == 4 ? "COBBLESTONE_GENERATOR_11" : null));
        for (String tag : new String[]{null, "COBBLESTONE", "COBBLESTONE_GENERATOR_XI", "COBBLESTONE_GENERATOR_11_EXTRA"})
            assertFalse(MenuClassifier.isMinionMenu(54, name, slot -> tag));
    }

    @Test void onlyMinionStorageRowsTriggerRefresh() {
        String title = "Cobblestone Minion XI";
        for (int slot : new int[]{21, 25, 30, 34, 39, 43})
            assertTrue(MenuClassifier.isMinionStorageChange(title, slot, () -> true));
        for (int slot : new int[]{4, 19, 20, 26, 28, 29, 35, 37, 38, 44, 46, 48, 53})
            assertFalse(MenuClassifier.isMinionStorageChange(title, slot, () -> true));
        assertFalse(MenuClassifier.isMinionStorageChange(title, 21, () -> false));
        assertFalse(MenuClassifier.shouldReloadOnChestChange(title, "§aCobblestone Minion XI"));
    }

    @Test void separateMinionChestRefreshesOutsideTheGrid() {
        assertTrue(MenuClassifier.isMinionStorageChange("Minion Chest", 0, () -> false));
        assertTrue(MenuClassifier.isMinionStorageChange(" Minion Chest ", 0, () -> false));
        assertFalse(MenuClassifier.isMinionStorageChange("Chest", 0, () -> false));
    }

    @Test void closingBeforeRefreshUploadsMinionsAndExistingStorageOnly() {
        assertTrue(MenuClassifier.shouldUploadOnClose("Minion Chest", () -> false));
        assertTrue(MenuClassifier.shouldUploadOnClose(" Minion Chest ", () -> false));
        assertFalse(MenuClassifier.shouldUploadOnClose(null, () -> false));
        assertTrue(MenuClassifier.shouldUploadOnClose("Cobblestone Minion XI", () -> true));
        assertFalse(MenuClassifier.shouldUploadOnClose("Cobblestone Minion XI", () -> false));
        assertTrue(MenuClassifier.shouldUploadOnClose("Ender Chest (1/9)", () -> false));
    }
}
