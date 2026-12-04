package com.coflnet.core;

import static org.junit.jupiter.api.Assertions.*;

import CoflCore.classes.Position;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

class HeldSlotTest {
    /** Menu layout as the player-container slot of each menu index (-1 = not the player inventory). */
    private static IntPredicate selected(int[] playerContainerSlot, int sel) {
        return i -> playerContainerSlot[i] == sel;
    }

    private static int[] layout(int total, int hotbarStart, int offhandIndex) {
        int[] l = new int[total];
        java.util.Arrays.fill(l, -1);
        for (int h = 0; h < 9; h++) l[hotbarStart + h] = h;
        if (offhandIndex >= 0) l[offhandIndex] = 40;
        return l;
    }

    @Test
    void playerInventoryMenu() {
        var l = layout(46, 36, 45);
        assertEquals(36, HeldSlot.inMenu(46, selected(l, 0)));
        assertEquals(44, HeldSlot.inMenu(46, selected(l, 8)));
    }

    @Test
    void craftingMenuHas46SlotsButHotbarAt37() {
        var l = layout(46, 37, -1);
        assertEquals(37, HeldSlot.inMenu(46, selected(l, 0)));
        assertEquals(45, HeldSlot.inMenu(46, selected(l, 8)));
    }

    @Test
    void chestMenuUsesTrailingHotbar() {
        var l = layout(90, 81, -1);
        assertEquals(81, HeldSlot.inMenu(90, selected(l, 0)));
        assertEquals(84, HeldSlot.inMenu(90, selected(l, 3)));
    }

    @Test
    void inventoryOrderedListUsesSelectedDirectly() {
        // 43 entries: hotbar 0-8, main 9-35, armor, offhand
        assertEquals(0, HeldSlot.inInventoryOrder(0));
        assertEquals(8, HeldSlot.inInventoryOrder(8));
    }

    @Test
    void unknownWhenNotDeterminable() {
        assertNull(HeldSlot.inInventoryOrder(9));
        assertNull(HeldSlot.inInventoryOrder(-1));
        assertNull(HeldSlot.inMenu(5, selected(new int[]{-1, -1, -1, -1, -1}, 0)));
    }

    @Test
    void bodyContainsHeldSlotOnlyWhenKnown() {
        var base = new DescriptionRequest("Chest", new String[]{"a"}, "nbt", "u", new Position(1, 2, 3), "skyblock", "url");
        assertFalse(base.buildBody().has("heldSlot"));
        var held = base.withHeldSlot(40);
        assertEquals(40, held.buildBody().get("heldSlot").getAsInt());
        assertFalse(base.sameSnapshot(held));
        assertTrue(held.sameSnapshot(base.withHeldSlot(40)));
    }
}
