package com.coflnet.utils;

import java.util.Locale;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** Chat message shown when sell protection blocks a click. */
public final class SellProtectionMessage {
    private static final String REPORT_COMMAND = "/cofl report sell protection could not read the price";

    private SellProtectionMessage() {}

    public static Component blocked(String button, long amount) {
        String start = "§c[SkyCofl Sell Protection] §fBlocked click on §e" + button + "§f";
        if (amount != SellAmountParser.getDefaultProtectionAmount())
            return Component.literal(start + " (§6" + formatCoins(amount) + " coins§f)! Hold §bCtrl§f to override.");
        Component report = Component.literal("§a[Click to report this]").withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand(REPORT_COMMAND))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Runs §b/cofl report§7 and includes the item's lore"))));
        return Component.literal(start + " because its price could not be read. Hold §bCtrl§f to click anyway. ").append(report);
    }

    private static String formatCoins(long coins) {
        if (coins >= 1_000_000_000) return String.format(Locale.US, "%.1fB", coins / 1_000_000_000.0);
        if (coins >= 1_000_000) return String.format(Locale.US, "%.1fM", coins / 1_000_000.0);
        if (coins >= 1000) return String.format(Locale.US, "%.1fK", coins / 1000.0);
        return String.valueOf(coins);
    }
}
