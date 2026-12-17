package com.coflnet.mixin;

import CoflCore.handlers.DescriptionHandler;
import com.coflnet.CoflModClient;
import com.coflnet.PerfTracer;
import com.coflnet.core.HighlightColor;
import com.coflnet.gui.BazaarAssist;
import com.coflnet.gui.HighlightRegistry;
import com.coflnet.gui.bazaar.BazaarCharts;
import com.coflnet.gui.sales.RecentSalesOverlay;
import com.coflnet.gui.RenderUtils;
import com.coflnet.gui.SlotWidgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(AbstractContainerScreen.class) // Target AbstractContainerScreen, which is the base for most container UIs
public abstract class ItemHighlightMixin {

    // You might need to shadow fields from AbstractContainerScreen to get context like x/y/width/height
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow protected int imageWidth;
    @Shadow protected int imageHeight;

    @Shadow @Nullable protected abstract SlotWidget getHoveredSlot();

    @Unique
    private Slot cofl$hoveredSlot() {
        SlotWidget widget = getHoveredSlot();
        return widget == null ? null : widget.slot();
    }

    // Per-screen-instance cache for extractSlots (called every frame): a slot's
    // highlight is only recomputed when its ItemStack identity changed or the
    // shared descriptionsVersion counter moved, instead of re-scanning tooltip
    // data and re-parsing the highlight color every frame for every slot.
    private ItemStack[] cofl_lastStack;
    private int[] cofl_highlightColor; // 0 means "no highlight"; real colors always have the alpha byte set (0xFF......)
    private boolean[] cofl_highlightOutline;
    private long cofl_lastDescriptionsVersion = -1;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onKeyPressed(KeyEvent input, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (BazaarCharts.handleKey((AbstractContainerScreen<?>) (Object) this, input,
                    cofl$hoveredSlot() == null ? ItemStack.EMPTY : cofl$hoveredSlot().getItem())) {
                cir.setReturnValue(true);
                return;
            }
            if (RecentSalesOverlay.handleKey((Screen) (Object) this, input,
                    cofl$hoveredSlot() == null ? ItemStack.EMPTY : cofl$hoveredSlot().getItem())) {
                cir.setReturnValue(true);
                return;
            }
            // The keyPressed method now receives a KeyInput record object.
            if (CoflModClient.uploadItemKeyBinding.matches(input)) {
                Slot hovered = cofl$hoveredSlot();
                if (hovered != null && hovered.hasItem()) {
                    CoflModClient.uploadItem(hovered.getItem());
                }
            }
        } catch (Exception e) {
            System.out.println("[ItemHighlightMixin] keyPressed failed: " + e.getMessage());
        }
    }

    @Inject(method = "slotClicked", at = @At("HEAD"))
    private void cofl_onSlotClicked(SlotWidget widget, int slotId, int button, ContainerInput input, CallbackInfo ci) {
        if (widget == null) return;
        try {
            BazaarAssist.onSlotClicked(((AbstractContainerScreen<?>) (Object) this).getMenu(), widget.slot());
        } catch (Exception e) {
            System.out.println("[ItemHighlightMixin] slotClicked failed: " + e.getMessage());
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onGraphMouseClicked(MouseButtonEvent input, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        try {
            Slot slot = SlotWidgets.slotAt((Screen) (Object) this, input.x(), input.y());
            ItemStack hovered = slot == null ? ItemStack.EMPTY : slot.getItem();
            if (BazaarCharts.handleMouse((AbstractContainerScreen<?>) (Object) this, input, hovered)
                    || RecentSalesOverlay.handleMouse((Screen) (Object) this, input, hovered)) cir.setReturnValue(true);
        } catch (Exception e) {
            System.out.println("[ItemHighlightMixin] mouseClicked failed: " + e.getMessage());
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void onGraphMouseReleased(MouseButtonEvent input, CallbackInfoReturnable<Boolean> cir) {
        BazaarCharts.releaseMouse(input);
    }

    @Inject(method = "extractSlots", at = @At("HEAD"))
    private void yourmodid_onDrawBackground(GuiGraphicsExtractor context, CallbackInfo ci) {
        long perfStart = PerfTracer.begin();
        try {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>)(Object)this;
            var slots = screen.getMenu().slots;
            int slotCount = slots.size();

            long currentVersion = CoflModClient.descriptionsVersion.get();
            boolean versionChanged = currentVersion != cofl_lastDescriptionsVersion;
            if (cofl_lastStack == null || cofl_lastStack.length != slotCount) {
                cofl_lastStack = new ItemStack[slotCount];
                cofl_highlightColor = new int[slotCount];
                cofl_highlightOutline = new boolean[slotCount];
                versionChanged = true;
            }
            cofl_lastDescriptionsVersion = currentVersion;
            boolean backendHighlight = false;

            var widgets = SlotWidgets.of(screen);
            for (SlotWidget widget : widgets) {
                Slot slot = widget.slot();
                int i = slot.index;
                if (i < 0 || i >= slotCount || !slot.isActive()) continue;
                ItemStack stack = slot.getItem();

                if (versionChanged || cofl_lastStack[i] != stack) {
                    cofl_lastStack[i] = stack;
                    cofl_highlightColor[i] = 0;
                    if (!stack.isEmpty()) {
                        DescriptionHandler.DescModification[] tooltips = CoflModClient.getMappedTooltipData(
                                CoflModClient.getIdFromStack(stack));
                        if (tooltips != null) {
                            for (DescriptionHandler.DescModification tooltip : tooltips) {
                                if (tooltip.type.equals("HIGHLIGHT")) {
                                    var color = HighlightColor.parse(tooltip.value);
                                    if (color.isEmpty()) continue; // malformed colour: skip this slot, don't throw every frame
                                    // The tooltip map is keyed by "name;count" and survives menu changes, so only
                                    // show highlights that were confirmed for this menu and this item name.
                                    if (HighlightRegistry.isStale(CoflModClient.getIdFromStack(stack),
                                            screen.getTitle().getString(), stack.getHoverName().getString())) continue;
                                    cofl_highlightColor[i] = color.getAsInt();
                                    cofl_highlightOutline[i] = tooltip.line < 0;
                                }
                            }
                        }
                    }
                }

                if (cofl_highlightColor[i] != 0) {
                    backendHighlight = true;
                    if (cofl_highlightOutline[i]) {
                        RenderUtils.drawRectOutline(context, SlotWidgets.itemX(widget), SlotWidgets.itemY(widget), 16, 16, 2, 0x00000000, cofl_highlightColor[i]);
                    } else {
                        RenderUtils.drawRect(context, SlotWidgets.itemX(widget), SlotWidgets.itemY(widget), 16, 16, cofl_highlightColor[i]);
                    }
                }
            }
            BazaarAssist.reportBackendHighlight(screen.getMenu(), backendHighlight);
            if (!BazaarAssist.hasVisibleGuidance(screen.getMenu())) return;

            int next = BazaarAssist.outlineSlot(screen.getMenu());
            for (SlotWidget widget : widgets) {
                Slot slot = widget.slot();
                if (slot.index < 0 || slot.index >= slotCount || !slot.isActive()) continue;
                int mark = BazaarAssist.markColor(screen.getMenu(), slot.index);
                if (mark != 0) RenderUtils.drawRect(context, SlotWidgets.itemX(widget), SlotWidgets.itemY(widget), 16, 16, mark);
                if (slot.index == next) {
                    RenderUtils.drawRectOutline(context, SlotWidgets.itemX(widget), SlotWidgets.itemY(widget),
                            16, 16, 2, 0x00000000, BazaarAssist.outlineColor());
                }
            }
        } catch (Exception e) {
            System.out.println("[ItemHighlightMixin] extractSlots failed: " + e.getMessage());
        } finally {
            PerfTracer.end("itemHighlightMixin.extractSlots", perfStart);
        }
    }
}
