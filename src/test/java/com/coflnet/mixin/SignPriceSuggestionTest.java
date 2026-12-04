package com.coflnet.mixin;

import CoflCore.handlers.DescriptionHandler;
import com.google.gson.Gson;
import com.coflnet.CoflModClient;
import com.coflnet.gui.SignPriceSelection;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.assertEquals;

/** Runs the sign price selection with vanilla's real edit box, without a GL client. */
class SignPriceSuggestionTest {
    private DescriptionHandler.DescModification[] previousInfoDisplay;

    @BeforeEach
    void suggestPrice() throws Exception {
        previousInfoDisplay = com.coflnet.core.DescriptionState.panel();
        setPanel(new Gson().fromJson(
                "[{\"type\":\"SUGGEST\",\"value\":\"Enter price: 1,234\"}]",
                DescriptionHandler.DescModification[].class));
    }

    @AfterEach
    void restoreSuggestions() {
        setPanel(previousInfoDisplay);
    }

    private static void setPanel(DescriptionHandler.DescModification[] panel) {
        var request = new com.coflnet.core.DescriptionRequest("", new String[0], "", "", null);
        com.coflnet.core.DescriptionState.apply(request, new DescriptionHandler.DescModification[][]{panel});
    }

    @Test
    void firstDigitReplacesSuggestionAndLaterDigitsAppend() throws Exception {
        Editor editor = new Editor("1,234", "Enter price");
        editor.init();
        editor.type('5');
        assertEquals("5", editor.messages[0]);
        editor.type('6');
        assertEquals("56", editor.messages[0]);
    }

    @Test
    void acceptingSuggestionDoesNotChangeItsValue() throws Exception {
        Editor editor = new Editor("1,234", "Enter price");
        editor.init();
        assertEquals("1,234", editor.messages[0]);
    }

    @Test
    void unrelatedSignsAndDifferentValuesKeepNormalTyping() throws Exception {
        for (Editor editor : new Editor[] {
                new Editor("1,234", "Search"), new Editor("99", "Enter price")}) {
            String original = editor.messages[0];
            editor.init();
            editor.type('5');
            assertEquals(original + "5", editor.messages[0]);
        }
    }

    @Test
    void absentSuggestionKeepsNormalTyping() throws Exception {
        setPanel(new DescriptionHandler.DescModification[0]);
        Editor editor = new Editor("1,234", "Enter price");
        editor.init();
        editor.type('5');
        assertEquals("1,2345", editor.messages[0]);
    }

    @Test
    void malformedAndNullSuggestionsKeepNormalTyping() throws Exception {
        for (String value : new String[]{"Enter price", "Enter price: ", null}) {
            DescriptionHandler.DescModification[] descriptions = new Gson().fromJson(
                    "[{\"type\":\"SUGGEST\",\"value\":\"placeholder\"}]",
                    DescriptionHandler.DescModification[].class);
            descriptions[0].value = value;
            setPanel(descriptions);
            Editor editor = new Editor("99", "Enter price");
            editor.init();
            editor.type('5');
            assertEquals("995", editor.messages[0]);
        }
    }

    @Test
    void cursorMovementAllowsEditingAndResizeDoesNotReselect() throws Exception {
        Editor editor = new Editor("1,234", "Enter price");
        editor.init();
        editor.input.moveCursorToEnd(false);
        editor.init();
        assertEquals("", editor.input.getHighlighted());
        editor.type('5');
        assertEquals("1,2345", editor.messages[0]);
    }

    @Test
    void nextSignGetsItsOwnSelection() throws Exception {
        Editor first = new Editor("1,234", "Enter price");
        first.init();
        first.type('5');
        first.init();
        first.type('6');
        assertEquals("56", first.messages[0]);
        Editor second = new Editor("1,234", "Enter price");
        second.init();
        second.type('7');
        assertEquals("7", second.messages[0]);
    }

    private static final class Editor {
        final String[] messages;
        final EditBox input;
        final SignPriceSelection selection = new SignPriceSelection();

        Editor(String price, String prompt) {
            messages = new String[] {price, "", "", prompt};
            input = new EditBox(null, 0, 0, 100, 20, Component.empty());
            input.setValue(price);
        }

        void init() {
            selection.selectOnce(messages, CoflModClient.findPriceSuggestion(), input);
        }

        void type(char digit) {
            input.insertText(String.valueOf(digit));
            messages[0] = input.getValue();
        }
    }
}
