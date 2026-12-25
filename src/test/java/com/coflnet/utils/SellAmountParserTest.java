package com.coflnet.utils;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SellAmountParserTest {
    /** No client is running here, so this fails when the rendered (translatable) tooltip is read. */
    @Test
    void readsThePriceFromTheServerLore() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ItemStack item = new ItemStack(Holder.direct(Items.GOLD_INGOT));
        item.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Total: 255,761 coins"), Component.literal("You earn: 1,234.5 coins"))));

        assertEquals(255_761, SellAmountParser.extractSellInstantlyAmount(item));
        assertEquals(1_234, SellAmountParser.extractInventorySackAmount(item));
    }
}
