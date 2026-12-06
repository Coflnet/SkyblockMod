package com.coflnet.core;

import CoflCore.classes.Position;

/**
 * Tracks the world position of the last block/entity the player right-clicked so the menu it opens
 * can be uploaded with that position. Not thread safe; use from the client thread.
 *
 * <ul>
 * <li>Block (container) clicks attach to the next container screen however long it takes to open,
 *     because the backend keys storage rows by position and a missing one collapses into a shared row.</li>
 * <li>Entity (armor stand) clicks only count when a container screen opens within {@link #WINDOW_MS};
 *     otherwise an armor stand that opened nothing would tag a later unrelated menu (e.g. /bz).
 *     Any armor stand counts, not only minions; the backend only uses positions for storage and
 *     minion menus, so the impact is small.</li>
 * </ul>
 *
 * Known limit: the active position is cleared by {@code Screen.onClose}. A server-side container
 * close (ClientboundContainerClosePacket, then setScreen(null)) skips it, so the active position can
 * carry to the next container opened without a click. This is the same as before this class existed.
 */
public class InteractionPosition {
    /** Server round trip plus slack; menus normally open within a few hundred ms of the click. */
    public static final long WINDOW_MS = 2000;

    private Position pending;
    private boolean pendingIsEntity;
    private long pendingAtMs;
    private Position active;

    /** Remember a container block click; it attaches to the next container screen at any age. */
    public void recordBlock(Position position, long nowMs) {
        record(position, false, nowMs);
    }

    /** Remember an entity click; it attaches only to a container screen opening within the window. */
    public void recordEntity(Position position, long nowMs) {
        record(position, true, nowMs);
    }

    private void record(Position position, boolean isEntity, long nowMs) {
        pending = position;
        pendingIsEntity = isEntity;
        pendingAtMs = nowMs;
    }

    /**
     * Called on every screen init (also re-init on resize). Non-container screens ignore and keep
     * a pending click. A container screen consumes it: a usable click becomes the active position,
     * a stale entity click is discarded and also clears the active one (the menu is unrelated).
     * Without a pending click the active position is kept (sub menus, resize).
     *
     * @return the position to attach to uploads of this screen, or null
     */
    public Position onScreenInit(boolean isContainer, long nowMs) {
        if (!isContainer || pending == null)
            return active;
        active = isUsable(nowMs) ? pending : null;
        pending = null;
        return active;
    }

    private boolean isUsable(long nowMs) {
        return !pendingIsEntity || nowMs - pendingAtMs <= WINDOW_MS;
    }

    /** Position to attach to uploads of the currently open menu, or null. */
    public Position current() {
        return active;
    }

    /** Called when a screen closes. */
    public void clear() {
        pending = null;
        active = null;
    }
}
