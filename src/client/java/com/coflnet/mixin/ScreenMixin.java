package com.coflnet.mixin;

import com.coflnet.CoflModClient;
import com.coflnet.gui.hud.InfoDisplayRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenMixin {
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V"))
    private void coflnet$hoverInfoDisplay(GuiGraphicsExtractor context, CallbackInfo ci) {
        InfoDisplayRenderer.renderHover(context, context.mouseX(), context.mouseY());
    }

    /** Hides the text lines of a sign editor that is auto-opened and instantly re-submitted. */
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void coflnet$suppressAutoFilledSign(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (CoflModClient.suppressSignRender && (Object) this instanceof AbstractSignEditScreen) {
            ci.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "onClose")
    private void onClose(CallbackInfo ci){
        try {
            // Resend storage contents that may have changed after the on-open upload, while
            // the interaction position is still set (it is cleared just below).
            CoflModClient.resendStorageOnClose(this);
        } catch (Exception e) {
            System.out.println("[ScreenMixin] resend on close failed: " + e.getMessage());
        }
        try {
            CoflModClient.interactionPosition.clear();
        } catch (Exception e) {
            System.out.println("[ScreenMixin] close failed: " + e.getMessage());
        }
    }
}
