package com.coflnet.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlotWidgetsTest {
    @Test
    void selectionKeyIsALeftClickAndCtrlMakesItARightClick() {
        assertEquals(InputConstants.MOUSE_BUTTON_LEFT,
                SlotWidgets.keyboardClickButton(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
        assertEquals(InputConstants.MOUSE_BUTTON_RIGHT,
                SlotWidgets.keyboardClickButton(new KeyEvent(InputConstants.KEY_RETURN, 0, InputConstants.MOD_CONTROL, false)));
    }
}
