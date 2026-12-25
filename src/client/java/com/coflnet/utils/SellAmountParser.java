package com.coflnet.utils;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SellAmountParser {
    
    // Patterns for extracting coin amounts
    private static final Pattern INVENTORY_SACK_PATTERN = Pattern.compile("You earn: ([0-9,]+(?:\\.[0-9]+)?) coins");
    private static final Pattern SELL_INSTANTLY_PATTERN = Pattern.compile("Total: ([0-9,]+(?:\\.[0-9]+)?) coins");
    
    // Default high value to trigger protection when parsing fails
    private static final long DEFAULT_PROTECTION_AMOUNT = Long.MAX_VALUE;
    
    /** The lore as sent by the server, translation mods only change the rendered tooltip. */
    private static List<Component> serverLore(ItemStack item) {
        return item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
    }

    /**
     * Extracts the coin amount from "Sell Instantly" items
     * @param item the ItemStack to parse
     * @return the coin amount, or DEFAULT_PROTECTION_AMOUNT if parsing fails
     */
    public static long extractSellInstantlyAmount(ItemStack item) {
        try {
            return extractSellInstantlyAmountFromTooltip(serverLore(item));
        } catch (Exception e) {
            System.out.println("[SellAmountParser] Failed to get tooltip for sell instantly amount: " + e.getMessage());
            return DEFAULT_PROTECTION_AMOUNT;
        }
    }
    
    /**
     * Extracts the coin amount from "Sell Sacks Now" or "Sell Inventory Now" items
     * @param item the ItemStack to parse
     * @return the coin amount, or DEFAULT_PROTECTION_AMOUNT if parsing fails
     */
    public static long extractInventorySackAmount(ItemStack item) {
        try {
            return extractInventorySackAmountFromTooltip(serverLore(item));
        } catch (Exception e) {
            System.out.println("[SellAmountParser] Failed to get tooltip for inventory/sack amount: " + e.getMessage());
            return DEFAULT_PROTECTION_AMOUNT;
        }
    }
    
    /**
     * Extracts the coin amount from "Sell Instantly" tooltip lines
     * @param lines the tooltip lines to parse
     * @return the coin amount, 0 if nothing to sell, or DEFAULT_PROTECTION_AMOUNT if parsing fails
     */
    public static long extractSellInstantlyAmountFromTooltip(List<Component> lines) {
        for (Component line : lines) {
            String lineText = line.getString();
            // Check if the description says "You don't have anything to sell" - treat as 0 value
            if (lineText.contains("You don't have anything to sell") || lineText.contains("None to sell in your inventory")) {
                return 0;
            }
            Matcher matcher = SELL_INSTANTLY_PATTERN.matcher(lineText);
            if (matcher.find()) {
                String amountStr = matcher.group(1).replace(",", "");
                try {
                    long amount = (long) (Double.parseDouble(amountStr));
                    return amount;
                } catch (NumberFormatException e) {
                    System.out.println("[SellAmountParser] Failed to parse sell instantly amount: " + amountStr);
                    return DEFAULT_PROTECTION_AMOUNT;
                }
            }
        }
        System.out.println("[SellAmountParser] No sell instantly amount found, using default protection amount");
        return DEFAULT_PROTECTION_AMOUNT;
    }
    
    /**
     * Extracts the coin amount from "Sell Sacks Now" or "Sell Inventory Now" tooltip lines
     * @param lines the tooltip lines to parse
     * @return the coin amount, 0 if nothing to sell, or DEFAULT_PROTECTION_AMOUNT if parsing fails
     */
    public static long extractInventorySackAmountFromTooltip(List<Component> lines) {
        for (Component line : lines) {
            String lineText = line.getString();
            // Check if the description says "You don't have anything to sell" - treat as 0 value
            if (lineText.contains("You don't have anything to sell")) {
                System.out.println("[SellAmountParser] Found 'You don't have anything to sell' message, returning 0");
                return 0;
            }
            Matcher matcher = INVENTORY_SACK_PATTERN.matcher(lineText);
            if (matcher.find()) {
                String amountStr = matcher.group(1).replace(",", "");
                try {
                    long amount = (long) (Double.parseDouble(amountStr));
                    return amount;
                } catch (NumberFormatException e) {
                    System.out.println("[SellAmountParser] Failed to parse inventory/sack amount: " + amountStr);
                    return DEFAULT_PROTECTION_AMOUNT;
                }
            }
        }
        System.out.println("[SellAmountParser] No inventory/sack amount found, using default protection amount");
        return DEFAULT_PROTECTION_AMOUNT;
    }
    
    /** The lore as plain text for a bug report, or the reason why it is not available. */
    public static List<String> tooltipText(ItemStack item) {
        try {
            return serverLore(item).stream().map(Component::getString).toList();
        } catch (Exception e) {
            return List.of("tooltip failed: " + e);
        }
    }

    /**
     * @return the default amount used when parsing fails (triggers protection)
     */
    public static long getDefaultProtectionAmount() {
        return DEFAULT_PROTECTION_AMOUNT;
    }
}
