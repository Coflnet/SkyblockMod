package com.coflnet.core;

import java.util.function.IntToDoubleFunction;

/** Pure hit-testing for the parts of one HUD line, independent of Minecraft so it can be unit tested. */
public final class InfoDisplayParts {
    private InfoDisplayParts() {
    }

    /** Allocation-free variant for the per-frame hover path. */
    public static int partIndexAt(double x, int[] widths) {
        if (x < 0) {
            return -1;
        }
        double start = 0;
        for (int i = 0; i < widths.length; i++) {
            start += widths[i];
            if (x < start) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Index of the part covering horizontal offset {@code x} (relative to the line start) when the
     * parts are drawn back to back, or -1 when {@code x} is before the line or in the gap past the last part.
     */
    public static int partIndexAt(double x, int partCount, IntToDoubleFunction partWidth) {
        int[] widths = new int[partCount];
        for (int i = 0; i < partCount; i++) {
            widths[i] = (int) partWidth.applyAsDouble(i);
        }
        return partIndexAt(x, widths);
    }
}
