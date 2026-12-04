package com.coflnet.gui;

import net.minecraft.client.gui.components.EditBox;

/**
 * Selects an autofilled price on a freshly opened sign editor, once per screen, so typing replaces
 * it while cursor movement still allows editing.
 */
public final class SignPriceSelection {
    private boolean initialized;

    /**
     * Selects the first sign line when it holds the suggested price. A resize reinitializes the
     * screen, so only the first call per screen acts and later edits of the player are preserved.
     */
    public void selectOnce(String[] messages, String priceSuggestion, EditBox firstLine) {
        if (initialized) return;
        initialized = true;
        if (firstLine == null || !matchesSuggestion(messages, priceSuggestion)) return;
        firstLine.moveCursorToEnd(false);
        firstLine.moveCursorToStart(true);
    }

    static boolean matchesSuggestion(String[] messages, String priceSuggestion) {
        if (priceSuggestion == null || messages.length != 4) return false;
        String[] suggestion = priceSuggestion.split(": ", 2);
        return suggestion.length == 2
                && suggestion[0].equals(messages[3])
                && suggestion[1].trim().equals(messages[0]);
    }
}
