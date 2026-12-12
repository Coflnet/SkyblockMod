package com.coflnet.core;

/** Vertical placement of the sign guidance text between the sign board and the footer buttons. */
public final class SignGuidanceLayout {
    /** Height of the amount line plus the state message line below it. */
    public static final int BLOCK_HEIGHT = 22;
    private static final int GAP_BELOW_SIGN = 8;
    private static final int GAP_ABOVE_FOOTER = 4;

    private SignGuidanceLayout() {
    }

    /**
     * Top of the guidance block: just under the last sign line, moved up when the footer is too
     * close, but never above the sign's last line.
     */
    public static int top(int lastLineBottom, int footerTop) {
        int belowSign = lastLineBottom + GAP_BELOW_SIGN;
        int fitsAboveFooter = footerTop - GAP_ABOVE_FOOTER - BLOCK_HEIGHT;
        return Math.max(lastLineBottom, Math.min(belowSign, fitsAboveFooter));
    }
}
