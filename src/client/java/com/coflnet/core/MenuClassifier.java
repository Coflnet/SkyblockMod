package com.coflnet.core;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class MenuClassifier {
    private static final Pattern GENERATOR_TAG = Pattern.compile("[A-Z0-9_]+_GENERATOR_[0-9]+");

    private MenuClassifier() {
    }

    public static boolean isBazaarOrders(String title) {
        return "Your Bazaar Orders".equals(title) || "Co-op Bazaar Orders".equals(title);
    }

    public static String profileTab(String title, Supplier<List<String>> tabList) {
        if (!isBazaarOrders(title) && !isStorageChest(title)) return null;
        String prefix = "Profile:";
        for (String line : tabList.get()) {
            String text = FormattingCodes.strip(line).strip();
            if (text.startsWith(prefix) && text.length() > prefix.length()) return text;
        }
        return null;
    }

    /** Order views opened before their first content packet must not upload an empty inventory. */
    public static boolean shouldLoadDescriptionsOnOpen(String title, boolean emptyContainer) {
        return !isBazaarOrders(title) || !emptyContainer;
    }

    /** The auction listing menus; their listing slot changes while the menu stays open. */
    public static boolean isCreateAuction(String title) {
        return "Create Auction".equals(title) || "Create BIN Auction".equals(title);
    }

    /** Packet item names that mark a menu whose descriptions need an immediate refresh. */
    public static boolean isReloadMarkerName(String itemName) {
        return itemName != null
                && (itemName.contains("Combine Items") // anvil result
                || itemName.equals("§aFlip Order")); // bazaar order flip prices loaded
    }

    /**
     * Whether a real change of a chest slot should reload descriptions. Storage never does; the
     * order, create-auction and Pet Sitter menus always do; everything else only for marker items.
     */
    public static boolean shouldReloadOnChestChange(String title, String packetItemName) {
        if (isStorageChest(title)) {
            return false;
        }
        return isBazaarOrders(title) || isCreateAuction(title) || "Pet Sitter".equals(title)
                || isReloadMarkerName(packetItemName);
    }

    /** Check the layout and controls before reading the generator's custom data. */
    public static boolean isMinionMenu(int chestSlots, IntFunction<String> slotName, IntFunction<String> slotTag) {
        if (chestSlots != 54)
            return false;
        if (!isNamed(slotName.apply(48), "Collect All") && !isNamed(slotName.apply(53), "Pickup Minion"))
            return false;
        String tag = slotTag.apply(4);
        return tag != null && GENERATOR_TAG.matcher(tag).matches();
    }

    private static boolean isNamed(String name, String expected) {
        return name != null && FormattingCodes.strip(name).trim().equals(expected);
    }

    private static boolean isMinionChest(String title) {
        return title != null && title.trim().equals("Minion Chest");
    }

    private static boolean isMinionStorageSlot(int slot) {
        return (slot >= 21 && slot <= 25) || (slot >= 30 && slot <= 34) || (slot >= 39 && slot <= 43);
    }

    /** A separate Minion Chest is all storage. In the minion menu, ignore timer and upgrade slots. */
    public static boolean isMinionStorageChange(String title, int slot, BooleanSupplier isMinionMenu) {
        return isMinionChest(title) || (isMinionStorageSlot(slot) && isMinionMenu.getAsBoolean());
    }

    public static boolean shouldUploadOnClose(String title, BooleanSupplier isMinionMenu) {
        return isStorageChest(title) || isMinionChest(title) || isMinionMenu.getAsBoolean();
    }

    public static boolean isStorageChest(String title) {
        if (title == null) {
            return false;
        }
        return title.startsWith("Ender Chest")
                || title.contains("Backpack (Slot")
                || title.equals("Chest") || title.equals("Large Chest")
                || title.equals("Chest Storage") || title.equals("Medium Shelves") || title.contains("Chest+")
                || title.contains("Huntaxe") || title.startsWith("Hunting Toolkit");
    }

    public static boolean isTradeTitle(int containerSize, String title) {
        return containerSize == 45 && title.startsWith("You");
    }

    public static boolean isTradeMenu(int containerSize, String title, boolean[] dividerGlassPanes) {
        if (!isTradeTitle(containerSize, title)) {
            return false;
        }
        for (boolean dividerGlassPane : dividerGlassPanes) {
            if (!dividerGlassPane) {
                return false;
            }
        }
        return true;
    }
}
