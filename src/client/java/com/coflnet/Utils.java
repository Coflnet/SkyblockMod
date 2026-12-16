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
        String hover = cmd.Hover == null ? "" : cmd.Hover;
        if (cmd.OnClick != null) {
            var sales = RecentSalesOverlay.fromLink(cmd.OnClick);
            if (sales != null) {
                String command = "/cofl sales item/" + RecentSales.page(sales.tag(), sales.filters());
                message.withStyle((style) -> style.withClickEvent(new ClickEvent.RunCommand(command)));
                hover += (hover.isEmpty() ? "" : "\n") + "§7Opens in game instead of the browser";
            }
            else if (cmd.OnClick.startsWith("http")) {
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

        if (!hover.isEmpty()) {
            Component hoverText = Component.literal(hover);
            message.withStyle((style) -> style.withHoverEvent(new HoverEvent.ShowText(hoverText)));
        }
        return message;
    }
}
