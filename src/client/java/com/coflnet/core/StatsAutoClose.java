package com.coflnet.core;

import java.util.regex.Pattern;

/**
 * Closes the "Stats &amp; Equipment" menu again when the backend (not the player) asked for /stats.
 * Armed for a short window; when the matching menu opens it is closed after a delay, once its
 * upload has been captured (with a hard cap so the menu can never stay open). Time is passed in,
 * all calls come from the client thread.
 */
public final class StatsAutoClose {
    public static final String STATS_COMMAND = "/stats";
    public static final String MENU_TITLE = "Stats & Equipment";
    public static final long ARM_WINDOW_MS = 5_000;
    public static final long CLOSE_DELAY_MS = 500;
    public static final long UPLOAD_WAIT_CAP_MS = 2_000;
    private static final Pattern COLOR_CODES = Pattern.compile("§.");

    private long armedUntil;
    private long closeAt;
    private boolean uploaded;

    public static boolean isStatsCommand(String command) {
        return command != null && STATS_COMMAND.equalsIgnoreCase(command.trim());
    }

    public static boolean isStatsTitle(String title) {
        return title != null && MENU_TITLE.equalsIgnoreCase(COLOR_CODES.matcher(title).replaceAll("").trim());
    }

    /** Only the backend-requested command arms; a player-run /stats never reaches this. */
    public void arm(long now) {
        armedUntil = now + ARM_WINDOW_MS;
        closeAt = 0;
        uploaded = false;
    }

    /** A container screen is open (called every tick it stays open). */
    public void onContainerScreen(String title, long now) {
        if (closeAt != 0 || now >= armedUntil) return;
        armedUntil = 0;
        if (!isStatsTitle(title)) return;
        closeAt = now + CLOSE_DELAY_MS;
        uploaded = false;
    }

    /** No screen is open: a pending close is moot (the player closed it already). */
    public void onNoScreen() {
        closeAt = 0;
    }

    /** The open-container upload for this menu was captured. */
    public void noteUploaded(String title) {
        if (closeAt != 0 && isStatsTitle(title)) uploaded = true;
    }

    /** True exactly once, when the pending close is due and the upload went out (or the cap passed). */
    public boolean shouldClose(long now) {
        if (closeAt == 0 || now < closeAt) return false;
        if (!uploaded && now < closeAt + UPLOAD_WAIT_CAP_MS) return false;
        closeAt = 0;
        return true;
    }
}
