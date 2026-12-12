package com.coflnet.mixin;

import com.coflnet.CoflModClient;
import com.coflnet.core.SignGuidance;
import com.coflnet.core.SignGuidanceLayout;
import net.minecraft.client.gui.components.Button;
import com.coflnet.gui.BazaarAssist;
import com.coflnet.gui.SignPriceSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Selects an autofilled price so typing replaces it, and suppresses the sign editor's rendering
 * while a click-armed "buy max" fill is auto-opening and
 * immediately re-submitting a sign. Without this the sign editor would flash on screen for the ~200ms
 * between opening the sign and {@code scheduleSignClose} closing it. Cancelling the background
 * extraction hides the sign panel, and {@link ScreenMixin} cancels the widget (text) extraction; the flag is only set
 * when we knowingly auto-open a sign and is cleared as soon as it closes, so normal manual sign
 * editing is unaffected.
 */
@Mixin(AbstractSignEditScreen.class)
public class SignEditScreenMixin {
    @Shadow @Final private String[] messages;
    @Unique private final SignPriceSelection coflPriceSelection = new SignPriceSelection();

    @Inject(method = "init", at = @At("TAIL"))
    private void coflSelectSuggestedPrice(CallbackInfo ci) {
        coflPriceSelection.selectOnce(messages, CoflModClient.findPriceSuggestion(), firstLine());
    }

    @Unique
    private EditBox firstLine() {
        return ((Screen) (Object) this).children().stream()
                .filter(EditBox.class::isInstance)
                .map(EditBox.class::cast)
                .findFirst()
                .orElse(null);
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void coflSuppressAutoFillRender(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (CoflModClient.suppressSignRender) {
            ci.cancel();
        }
    }

    /** Shows what to type below the sign, between the sign and the Done button. */
    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void coflDrawGuidance(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (CoflModClient.suppressSignRender || messages.length != 4) return;
        long fillExpiresAt = CoflModClient.pendingSignFillExpiresAt;
        String fill = fillExpiresAt != 0 && System.currentTimeMillis() > fillExpiresAt
                ? null : CoflModClient.pendingSignFill;
        String expected = SignGuidance.expectedValue(fill, CoflModClient.pendingBazaarSearch,
                CoflModClient.findPriceSuggestion(), messages[3], BazaarAssist.expectedSignValue(messages[3]));
        SignGuidance.Guidance guidance = SignGuidance.compute(messages[0], expected);
        if (guidance.state() == SignGuidance.State.NONE) return;

        Screen screen = (Screen) (Object) this;
        Font font = Minecraft.getInstance().font;
        String[] parts = SignGuidance.displaySplit(guidance);
        String label = "Amount: ";
        int total = font.width(label + parts[0] + parts[1]);
        int x = (screen.width - total) / 2;
        int y = guidanceTop(screen);
        graphics.text(font, label + parts[0], x, y, 0xFFFFFFFF, true);
        graphics.text(font, parts[1], x + font.width(label + parts[0]), y, 0xFF888888, true);
        if (guidance.state() != SignGuidance.State.TYPING) {
            int color = guidance.state() == SignGuidance.State.DONE ? 0xFF55FF55 : 0xFFFF5555;
            graphics.centeredText(font, guidance.message(), screen.width / 2, y + 12, color);
        }
    }

    /** Below the last sign line and above the footer buttons, from the laid-out widgets. */
    @Unique
    private int guidanceTop(Screen screen) {
        int lastLineBottom = 0;
        int footerTop = screen.height;
        for (var child : screen.children()) {
            if (child instanceof EditBox line) lastLineBottom = Math.max(lastLineBottom, line.getBottom());
            if (child instanceof Button button) footerTop = Math.min(footerTop, button.getY());
        }
        return SignGuidanceLayout.top(lastLineBottom, footerTop);
    }
}
