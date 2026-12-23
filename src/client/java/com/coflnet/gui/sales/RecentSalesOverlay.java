package com.coflnet.gui.sales;

import com.coflnet.core.BazaarHistoryClient;
import com.coflnet.core.RecentSales;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

/** Ways to open the recent sales: a key for the hovered or held item, {@code /cofl sales} and website links. */
public final class RecentSalesOverlay {
    private static KeyMapping key;

    private RecentSalesOverlay() { }

    public static void initialize(KeyMapping.Category category) {
        key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "keybinding.coflmod.recentsales", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category));
    }

    public static void tick(Minecraft client) {
        boolean clicked = false;
        while (key.consumeClick()) clicked = true;
        if (clicked && client.player != null && client.gui.screen() == null) {
            var held = client.player.getMainHandItem();
            open(item(held), held);
        }
    }

    public static boolean handleKey(Screen screen, KeyEvent event, ItemStack hovered) {
        return key.matches(event) && openHovered(screen, hovered);
    }

    public static boolean handleMouse(Screen screen, MouseButtonEvent event, ItemStack hovered) {
        return key.matchesMouse(event) && openHovered(screen, hovered);
    }

    private static boolean openHovered(Screen screen, ItemStack hovered) {
        var item = item(hovered);
        if (item == null || screen.getFocused() instanceof EditBox edit && edit.canConsumeInput()) return false;
        open(item, hovered);
        return true;
    }

    /** {@code /cofl sales [search]}, or {@code /cofl sales item/TAG?Filter=value} from a converted link. */
    public static void openCommand(String argument) {
        var linked = fromLink(RecentSales.WEBSITE + "/" + argument);
        if (linked != null) open(linked, ItemStack.EMPTY);
        else Minecraft.getInstance().gui.setScreen(new RecentSalesScreen(null, ItemStack.EMPTY, argument));
    }

    /** {@code /cofl ah [search]}, all active auctions. */
    public static void openAuctions(String search) {
        Minecraft.getInstance().gui.setScreen(new AuctionSearchScreen(search));
    }

    public static void open(RecentSales.Item item, ItemStack stack) {
        Minecraft.getInstance().gui.setScreen(new RecentSalesScreen(item, stack, ""));
    }

    /** The auction house item a website link is about. Bazaar products have no sales, their page stays on the website. */
    public static RecentSales.Item fromLink(String url) {
        var item = RecentSales.fromLink(url);
        return item == null || BazaarHistoryClient.isProduct(item.tag()) ? null : item;
    }

    private static RecentSales.Item item(ItemStack stack) {
        var custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return null;
        var root = custom.copyTag();
        var extra = root.getCompound("ExtraAttributes").orElse(root);
        String id = extra.getStringOr("id", "");
        if (id.isEmpty()) return null;
        String tag = RecentSales.tag(id, extra.getStringOr("petInfo", ""), extra.getStringOr("potion", ""),
                extra.getCompoundOrEmpty("runes").keySet().stream().findFirst().orElse(""), extra.getStringOr("model", ""));
        return new RecentSales.Item(RecentSales.displayName(tag), tag, Map.of());
    }
}
