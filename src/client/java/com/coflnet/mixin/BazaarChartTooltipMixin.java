package com.coflnet.mixin;

import com.coflnet.gui.bazaar.BazaarCharts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

/** Replaces the tooltip of a hovered bazaar item with its price chart. */
@Mixin(SlotWidget.class)
public abstract class BazaarChartTooltipMixin {
    @Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
    private void coflnet$bazaarChart(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        var widget = (SlotWidget) (Object) this;
        var player = Minecraft.getInstance().player;
        if (player == null || !widget.isHovered() || !widget.slot().isActive() || !widget.slot().hasItem()
                || !player.containerMenu.getCarried().isEmpty()) return;
        ItemStack stack = widget.slot().getItem();
        var chart = BazaarCharts.chart(stack);
        if (chart == null) return;
        graphics.setTooltipForNextFrame(Minecraft.getInstance().font,
                List.of(stack.getHoverName(), Component.translatable("tooltip.coflmod.chart.controls")),
                Optional.of(chart), graphics.mouseX(), graphics.mouseY(), stack.get(DataComponents.TOOLTIP_STYLE));
        ci.cancel();
    }
}
