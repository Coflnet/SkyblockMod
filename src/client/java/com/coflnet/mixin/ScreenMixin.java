package com.coflnet.mixin;

import com.coflnet.CoflModClient;
import com.coflnet.gui.hud.InfoDisplayRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenMixin {
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
    private void coflnet$hoverInfoDisplay(GuiGraphicsExtractor context, int mouseX, int mouseY,
                                         float delta, CallbackInfo ci) {
        InfoDisplayRenderer.renderHover(context, mouseX, mouseY);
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
