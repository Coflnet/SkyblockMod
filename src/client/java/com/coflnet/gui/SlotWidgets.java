package com.coflnet.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

/** Access to the slot widgets of a container screen, which vanilla groups into {@link SlotGroup}s. */
public final class SlotWidgets {
    private SlotWidgets() {
    }

    /** All slot widgets currently on the screen, in group order. */
    public static List<SlotWidget> of(Screen screen) {
        List<SlotWidget> widgets = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof SlotGroup group) {
                widgets.addAll(group.children());
            }
        }
        return widgets;
    }

    /** The active slot under the given screen coordinates, or null when there is none. */
    public static Slot slotAt(Screen screen, double x, double y) {
        for (SlotWidget widget : of(screen)) {
            if (widget.slot().isActive() && contains(widget, x, y)) {
                return widget.slot();
            }
        }
        return null;
    }

    /** The click button vanilla maps a slot-selection key to: right with Ctrl held, otherwise left. */
    public static int keyboardClickButton(KeyEvent event) {
        return event.hasControlDown() ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT;
    }

    /** Screen x of the item drawn in the slot; the widget includes a one pixel border. */
    public static int itemX(SlotWidget widget) {
        return widget.getX() + 1;
    }

    /** Screen y of the item drawn in the slot; the widget includes a one pixel border. */
    public static int itemY(SlotWidget widget) {
        return widget.getY() + 1;
    }

    private static boolean contains(SlotWidget widget, double x, double y) {
        return x >= widget.getX() && x < widget.getX() + widget.getWidth()
                && y >= widget.getY() && y < widget.getY() + widget.getHeight();
    }
}
