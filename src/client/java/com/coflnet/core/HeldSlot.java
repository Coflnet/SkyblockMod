package com.coflnet.core;

import java.util.function.IntPredicate;

/**
 * Finds the held item's index in an uploaded slot list. The backend reads the result as
 * {@code heldSlot}, an index into fullInventoryNbt. The caller says how the list is ordered;
 * the size of the list is never used to guess.
 */
public final class HeldSlot {
    private static final int HOTBAR_SIZE = 9;

    private HeldSlot() {
    }

    /** List in Inventory order (hotbar at 0-8), e.g. the backend-requested "Inventory" upload. */
    public static Integer inInventoryOrder(int selectedHotbar) {
        return selectedHotbar >= 0 && selectedHotbar < HOTBAR_SIZE ? selectedHotbar : null;
    }

    /**
     * List in menu slot order.
     * @param isSelectedHotbarSlot whether the menu slot at that list index is the player inventory
     *                             container slot equal to the selected hotbar slot
     * @return the first matching index, or null when the menu does not show the hotbar slot
     */
    public static Integer inMenu(int slotCount, IntPredicate isSelectedHotbarSlot) {
        for (int i = 0; i < slotCount; i++) {
            if (isSelectedHotbarSlot.test(i)) return i;
        }
        return null;
    }
}
