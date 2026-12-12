package com.coflnet.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.coflnet.config.SellProtectionManager;
import com.coflnet.utils.SellAmountParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import com.coflnet.gui.SlotWidgets;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class SellProtectionMixin {


    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onSellProtectionMouseClicked(MouseButtonEvent click, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        Slot clicked = SlotWidgets.slotAt((Screen) (Object) this, click.x(), click.y());
        if (blocksSlotClick(clicked, click.button())) {
            cir.setReturnValue(true);
        }
    }

    /** Vanilla activates the focused slot on a selection key without going through mouseClicked. */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onSellProtectionKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!event.isSelection()) {
            return;
        }
        var focused = getFocusedSlotWidget();
        if (focused != null && blocksSlotClick(focused.slot(), SlotWidgets.keyboardClickButton(event))) {
            cir.setReturnValue(true);
        }
    }

    @Shadow
    protected abstract SlotWidget getFocusedSlotWidget();

    /** True (after warning the player) when the click on the slot must be blocked. */
    private boolean blocksSlotClick(Slot clickedSlot, int button) {
        try {
            // Check if sell protection is enabled
            if (!SellProtectionManager.isEnabled()) {
                return false;
            }

            // Only check left and right clicks
            if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
                return false;
            }

            // Check if we're in a chest with "➜" in the title
            String screenTitle = ((AbstractContainerScreen<?>) (Object) this).getTitle().getString();
            if (!screenTitle.contains("➜")) {
                return false;
            }

            if (clickedSlot == null || !clickedSlot.hasItem()) {
                return false;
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
            boolean ctrlPressed = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) ||
                                  InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);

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
                // Send warning message to chat
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    String formattedAmount = formatCoins(sellAmount);
                    String message = "§c[SkyCofl Sell Protection] §fBlocked click on §e" + protection + "§f (§6" + formattedAmount + " coins§f)! Hold §bCtrl§f to override.";
                    client.player.sendSystemMessage(Component.literal(message));
                }

                // Cancel the click
                return true;
            }
            // No special handling needed for ctrl+click - just let it proceed normally

            return false;
        } catch (Exception e) {
            System.out.println("[SellProtectionMixin] click check failed: " + e.getMessage());
            return false;
        }
    }

    private String formatCoins(long coins) {
        if (coins >= 1000000000) {
            return String.format(java.util.Locale.US, "%.1fB", coins / 1000000000.0);
        } else if (coins >= 1000000) {
            return String.format(java.util.Locale.US, "%.1fM", coins / 1000000.0);
        } else if (coins >= 1000) {
            return String.format(java.util.Locale.US, "%.1fK", coins / 1000.0);
        } else {
            return String.valueOf(coins);
        }
    }
}
