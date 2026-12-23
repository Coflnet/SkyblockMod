package com.coflnet.core;

import java.util.Arrays;
import java.util.List;

/**
 * Remembers the lore of the last sell button whose price could not be read, so the next
 * {@code /cofl report} can include it. Only used from the client thread.
 */
public final class UnreadableSellPrice {
    static final long VALID_MS = 10 * 60_000L;
    static final int MAX_LENGTH = 3000;

    private static String details;
    private static long recordedAt;

    private UnreadableSellPrice() {}

    public static void record(String menuTitle, String itemName, List<String> lore, long nowMs) {
        String text = "Unreadable sell price of \"" + itemName + "\" in \"" + menuTitle + "\":\n" + String.join("\n", lore);
        details = text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
        recordedAt = nowMs;
    }

    /** Adds a recent failure to a report command, once; every other command is returned unchanged. */
    public static String[] attachTo(String[] args, long nowMs) {
        if (details == null || args.length == 0 || !args[0].equalsIgnoreCase("report")) return args;
        String attached = details;
        details = null;
        if (nowMs - recordedAt > VALID_MS) return args;
        String[] withDetails = Arrays.copyOf(args, args.length + 1);
        withDetails[args.length] = "\n" + attached;
        return withDetails;
    }
}
