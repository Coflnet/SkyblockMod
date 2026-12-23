package com.coflnet.utils;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class SellProtectionMessageTest {
    @Test public void unreadablePriceIsNotShownAsAnAmount() {
        long amount = SellAmountParser.extractSellInstantlyAmountFromTooltip(List.of(Component.literal("Loading...")));
        Component message = SellProtectionMessage.blocked("Sell Instantly", amount);

        assertFalse(message.getString(), message.getString().contains("9223372036"));
        assertTrue(message.getString(), message.getString().contains("its price could not be read"));
        assertTrue(message.getString(), message.getString().contains("Hold §bCtrl"));
        assertTrue(message.getSiblings().stream().anyMatch(part ->
                part.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run
                        && run.command().startsWith("/cofl report ")));
    }

    @Test public void readablePriceStillShowsTheAmount() {
        long amount = SellAmountParser.extractSellInstantlyAmountFromTooltip(List.of(Component.literal("Total: 2,500,000 coins")));
        Component message = SellProtectionMessage.blocked("Sell Instantly", amount);

        assertEquals("§c[SkyCofl Sell Protection] §fBlocked click on §eSell Instantly§f (§62.5M coins§f)! Hold §bCtrl§f to override.",
                message.getString());
        assertTrue(message.getSiblings().isEmpty());
    }
}
