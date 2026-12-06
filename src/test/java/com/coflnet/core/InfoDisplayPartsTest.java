package com.coflnet.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InfoDisplayPartsTest {
    private static final int[] WIDTHS = {40, 10, 30}; // parts cover [0,40) [40,50) [50,80)

    @Test void resolvesPartAtX() {
        assertEquals(0, InfoDisplayParts.partIndexAt(0, WIDTHS));
        assertEquals(0, InfoDisplayParts.partIndexAt(39.9, WIDTHS));
        assertEquals(1, InfoDisplayParts.partIndexAt(40, WIDTHS));
        assertEquals(2, InfoDisplayParts.partIndexAt(79, WIDTHS));
        assertEquals(-1, InfoDisplayParts.partIndexAt(-1, WIDTHS));
    }

    @Test void clickInGapPastLastPartResolvesNoPart() {
        assertEquals(-1, InfoDisplayParts.partIndexAt(80, WIDTHS));
        assertEquals(-1, InfoDisplayParts.partIndexAt(500, WIDTHS));
        assertEquals(-1, InfoDisplayParts.partIndexAt(0, new int[0]));
    }

    @Test void zeroWidthPartInTheMiddleResolvesToTheNextPart() {
        int[] widths = {40, 0, 30};
        assertEquals(2, InfoDisplayParts.partIndexAt(40, widths));
        assertEquals(0, InfoDisplayParts.partIndexAt(39, widths));
    }

    @Test void functionOverloadAgreesWithArrayVersion() {
        for (double x : new double[]{-1, 0, 39.9, 40, 79, 80}) {
            assertEquals(InfoDisplayParts.partIndexAt(x, WIDTHS), InfoDisplayParts.partIndexAt(x, 3, i -> WIDTHS[i]));
        }
    }
}
