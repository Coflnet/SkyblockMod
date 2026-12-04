package com.coflnet.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.coflnet.config.AngryCoopProtectionManager;
import com.coflnet.protection.auction.AuctionScreenMode;
import com.coflnet.core.AuctionActorParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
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

import java.util.Locale;
import java.util.Optional;

@Mixin(AbstractContainerScreen.class)
public abstract class AuctionProtectionMixin {


    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onAngryCoopMouseClicked(MouseButtonEvent click, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        Slot clicked = SlotWidgets.slotAt((Screen) (Object) this, click.x(), click.y());
        if (blocksSlotClick(clicked, click.button())) {
            cir.setReturnValue(true);
        }
    }

    /** Vanilla activates the focused slot on a selection key without going through mouseClicked. */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onAngryCoopKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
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
            if (!AngryCoopProtectionManager.isEnabled()) {
                return false;
            }

            if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
                return false;
            }

            Minecraft client = Minecraft.getInstance();
            if (client.player == null) {
                return false;
            }

            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
            String screenTitle = stripFormatting(screen.getTitle().getString());
            AuctionScreenMode mode = determineScreenMode(screenTitle);
            if (mode == null) {
                return false;
            }

            if (clickedSlot == null || !clickedSlot.hasItem()) {
                return false;
            }

            ItemStack clickedStack = clickedSlot.getItem();
            if (clickedStack.isEmpty()) {
                return false;
            }

            boolean ctrlPressed = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                    || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);

            String playerNameLower = client.player.getGameProfile().name().toLowerCase(Locale.ROOT);
            String clickedName = stripFormatting(clickedStack.getHoverName().getString()).trim();

            if (isClaimAll(clickedName)) {
                if (!ctrlPressed && hasForeignEntry(screen, playerNameLower, client.player.getInventory(), mode)) {
                    client.player.sendSystemMessage(Component.literal(getClaimAllMessage(mode)));
                    return true;
                }
                return false;
            }

            Optional<String> foreignActor = getForeignActor(clickedStack, playerNameLower, mode);
            if (foreignActor.isEmpty()) {
                return false;
            }

            if (ctrlPressed) {
                return false;
            }

            client.player.sendSystemMessage(Component.literal(getBlockedClickMessage(mode, foreignActor.get())));
            return true;
        } catch (Exception e) {
            System.out.println("[AuctionProtectionMixin] click check failed: " + e.getMessage());
            return false;
        }
    }

    private boolean isClaimAll(String name) {
        return name.trim().equalsIgnoreCase("Claim All");
    }

    private AuctionScreenMode determineScreenMode(String title) {
        String lower = title.toLowerCase(Locale.ROOT);
        if (lower.contains("manage auctions")) {
            return AuctionScreenMode.SELLER;
        }
        if (lower.contains("your bids")) {
            return AuctionScreenMode.BIDDER;
        }
        return null;
    }

    private Optional<String> getForeignActor(ItemStack stack, String playerNameLower, AuctionScreenMode mode) {
        var loreComponent = stack.get(DataComponents.LORE);
        if (loreComponent == null) {
            return Optional.empty();
        }

        for (Component line : loreComponent.lines()) {
            String raw = stripFormatting(line.getString());
            String lower = raw.toLowerCase(Locale.ROOT);

            if (mode == AuctionScreenMode.SELLER) {
                if (lower.contains("this is your own auction")) {
                    return Optional.empty();
                }

                if (lower.startsWith("seller:")) {
                    String seller = raw.substring("Seller:".length()).trim();
                    if (!AuctionActorParser.isOwnActor(seller, playerNameLower, mode)) {
                        return Optional.of(seller.isEmpty() ? "Unknown" : seller);
                    } else {
                        return Optional.empty();
                    }
                }
            } else {
                if (lower.startsWith("bidder:")) {
                    String bidder = raw.substring("Bidder:".length()).trim();
                    if (!AuctionActorParser.isOwnActor(bidder, playerNameLower, mode)) {
                        return Optional.of(bidder.isEmpty() ? "Unknown" : bidder);
                    } else {
                        return Optional.empty();
                    }
                }

                if (lower.contains("you are the highest bidder")) {
                    return Optional.empty();
                }
            }
        }

        return Optional.empty();
    }

    private boolean hasForeignEntry(AbstractContainerScreen<?> screen, String playerNameLower, Inventory playerInventory, AuctionScreenMode mode) {
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == playerInventory) {
                continue;
            }

            if (!slot.hasItem()) {
                continue;
            }

            if (getForeignActor(slot.getItem(), playerNameLower, mode).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private String getClaimAllMessage(AuctionScreenMode mode) {
        String reason = mode == AuctionScreenMode.SELLER
                ? "auctions listed by co-op members"
                : "bids placed by co-op members";
        return "§c[SkyCofl Angry Coop] §fBlocked Claim All because " + reason + " were detected. Hold §bCtrl§f to override.";
    }

    private String getBlockedClickMessage(AuctionScreenMode mode, String foreignName) {
        String action = mode == AuctionScreenMode.SELLER ? "listed by" : "bid on by";
        return "§c[SkyCofl Angry Coop] §fBlocked claiming auction " + action + " §e" + foreignName + "§f. Hold §bCtrl§f to override.";
    }

    private String stripFormatting(String text) {
        if (text == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder(text.length());
        boolean skip = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§') {
                skip = true;
                continue;
            }
            if (skip) {
                skip = false;
                continue;
            }
            builder.append(c);
        }
        return builder.toString();
    }
}
