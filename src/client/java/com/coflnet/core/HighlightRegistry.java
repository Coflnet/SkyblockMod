package com.coflnet.core;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers which menu and item each highlight was confirmed for, so it cannot follow an identical id elsewhere. */
public final class HighlightRegistry {
    private static final Set<Key> CONFIRMED = ConcurrentHashMap.newKeySet();

    private HighlightRegistry() {}

    /**
     * @param firstLoreLine tells bazaar orders with the same name and price apart; empty in other menus,
     *                      whose lore may change while the highlight stays valid
     * @param outline       a goal's next click rather than the state of the item
     */
    public record Key(String itemId, String menuTitle, String itemName, String firstLoreLine, boolean outline) {}

    public static void confirm(Key key) {
        CONFIRMED.add(key);
    }

    public static boolean isConfirmed(Key key) {
        return CONFIRMED.contains(key);
    }

    /**
     * Claiming an order makes Hypixel reopen the order menu: the remaining orders keep their colour until
     * the new response arrives. Goal outlines are dropped, the click they asked for may be done.
     */
    public static void menuOpened(String title) {
        if (!MenuClassifier.isBazaarOrders(title)) {
            CONFIRMED.clear();
            return;
        }
        CONFIRMED.removeIf(key -> key.outline() || !key.menuTitle().equals(title));
    }
}
