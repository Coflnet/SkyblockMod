package com.coflnet;

import CoflCore.commands.models.ChatMessageData;
import com.coflnet.core.RecentSales;
import com.coflnet.gui.sales.RecentSalesOverlay;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import java.net.URI;

public class Utils {
    public static  MutableComponent ChatComponent(ChatMessageData cmd) {
        MutableComponent message = Component.literal(cmd.Text);
        if (cmd.OnClick != null) {
            if (cmd.OnClick.startsWith("http")) {
                message.withStyle((style) -> {
                    try {
                        return style.withClickEvent(new ClickEvent.OpenUrl(URI.create(cmd.OnClick)));
                    } catch (Exception e) {
                        System.out.println("Error occurred while parsing URI");
                        return style;
                    }
                });
            }
            else if(cmd.OnClick.startsWith("suggest:")){
                String suggestion = cmd.OnClick.substring("suggest:".length());
                message.withStyle((style) -> style.withClickEvent(new ClickEvent.SuggestCommand(suggestion)));
            } else if(cmd.OnClick.startsWith("copy:")) {
                String copyText = cmd.OnClick.substring("copy:".length());
                message.withStyle((style) -> style.withClickEvent(new ClickEvent.CopyToClipboard(copyText)));
            } else {
                message.withStyle((style) -> style.withClickEvent(new ClickEvent.RunCommand(cmd.OnClick)));
            }
        }

        if (cmd.Hover != null && !cmd.Hover.isEmpty()) {
            message.withStyle((style) -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal(cmd.Hover))));
        }
        var sales = RecentSalesOverlay.fromLink(cmd.OnClick);
        return sales == null ? message : Component.empty().append(message).append(" ").append(recentSalesButton(sales));
    }

    /** Opens the item of a website link in game. */
    private static Component recentSalesButton(RecentSales.Item item) {
        String command = "/cofl sales item/" + RecentSales.page(item.tag(), item.filters());
        return Component.literal("§7[§6Recent sales§7]").withStyle((style) -> style
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to view recent sales in game"))));
    }
}
