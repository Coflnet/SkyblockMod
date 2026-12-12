package com.coflnet.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignGuidanceLayoutTest {
    /** 26.4 geometry: the sign lines end near height/2 - 6 and the Done footer starts near height - 33. */
    @Test
    void staysBetweenSignAndFooterAtCommonScaledHeights() {
        for (int height : new int[]{240, 270, 360, 450, 540}) {
            int lastLine = height / 2 - 6;
            int footer = height - 33;
            int top = SignGuidanceLayout.top(lastLine, footer);
            assertTrue(top >= lastLine, "below sign at " + height);
            assertTrue(top + SignGuidanceLayout.BLOCK_HEIGHT <= footer, "above footer at " + height);
        }
    }

    @Test
    void sitsJustUnderTheSignWhenThereIsRoom() {
        assertEquals(274, SignGuidanceLayout.top(266, 507));
    }

    @Test
    void neverMovesAboveTheSignWhenSpaceIsTight() {
        assertEquals(100, SignGuidanceLayout.top(100, 110));
    }
}
