package com.coflnet.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.coflnet.config.SellProtectionManager;
import com.coflnet.core.UnreadableSellPrice;
import com.coflnet.utils.SellAmountParser;
import com.coflnet.utils.SellProtectionMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class SellProtectionMixin {

    @Shadow
    private Slot getHoveredSlot(double mouseX, double mouseY) {
        throw new AssertionError();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onSellProtectionMouseClicked(MouseButtonEvent click, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        try {
            // Check if sell protection is enabled
            if (!SellProtectionManager.isEnabled()) {
                return;
            }

            // Only check left and right clicks
            int button = click.button();
            if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
                return;
            }

            // Check if we're in a chest with "➜" in the title
            String screenTitle = ((AbstractContainerScreen<?>) (Object) this).getTitle().getString();
            if (!screenTitle.contains("➜")) {
                return;
            }

            // Get the slot being clicked
            Slot clickedSlot = getHoveredSlot(click.x(), click.y());
            if (clickedSlot == null || !clickedSlot.hasItem()) {
                return;
            }

            ItemStack clickedItem = clickedSlot.getItem();
            String itemName = "";
            
            // Get item name from custom name or item display name
            if (clickedItem.getCustomName() != null) {
                itemName = clickedItem.getCustomName().getString();
            } else {
                itemName = clickedItem.getItem().getDefaultInstance().getHoverName().getString();
            }

            // Check if ctrl is pressed
            boolean ctrlPressed = InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_LCONTROL) ||
                                  InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_RCONTROL);

            // Check for sell protection patterns and extract amounts
            boolean shouldBlock = false;
            String protection = "";
            long sellAmount = SellAmountParser.getDefaultProtectionAmount(); // Default to trigger protection

            if (itemName.contains("Sell Instantly")) {
                sellAmount = SellAmountParser.extractSellInstantlyAmount(clickedItem);
                if (button == InputConstants.MOUSE_BUTTON_LEFT && !ctrlPressed && sellAmount > SellProtectionManager.getMaxAmount()) { // Left click without ctrl
                    shouldBlock = true;
                    protection = "Sell Instantly";
                }
            } else if (itemName.contains("Sell Sacks Now") || itemName.contains("Sell Inventory Now")) {
                sellAmount = SellAmountParser.extractInventorySackAmount(clickedItem);
                // Block both left and right clicks for these items if amount exceeds threshold
                if (!ctrlPressed && sellAmount > SellProtectionManager.getMaxAmount()) {
                    shouldBlock = true;
                    protection = itemName.contains("Sell Sacks Now") ? "Sell Sacks Now" : "Sell Inventory Now";
                }
            }

            if (shouldBlock) {
                if (sellAmount == SellAmountParser.getDefaultProtectionAmount()) {
                    UnreadableSellPrice.record(screenTitle, itemName, SellAmountParser.tooltipText(clickedItem), System.currentTimeMillis());
                }
                // Send warning message to chat
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    client.player.sendSystemMessage(SellProtectionMessage.blocked(protection, sellAmount));
                }

                // Cancel the click
                cir.setReturnValue(true);
                return;
            }
            // No special handling needed for ctrl+click - just let it proceed normally

        } catch (Exception e) {
            System.out.println("[SellProtectionMixin] mouseClicked failed: " + e.getMessage());
        }
    }
}
