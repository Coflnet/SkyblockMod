package com.coflnet.core;

import CoflCore.classes.Position;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InteractionPositionTest {
    private static final Position BLOCK = new Position(1, 64, 2);
    private static final Position ENTITY = new Position(10, 70, -3);
    private static final long WINDOW = InteractionPosition.WINDOW_MS;

    @Test
    void freshBlockClickAttaches() {
        var p = new InteractionPosition();
        p.recordBlock(BLOCK, 1000);
        assertSame(BLOCK, p.onScreenInit(true, 1500));
        assertSame(BLOCK, p.current());
    }

    @Test
    void staleBlockClickStillAttaches() {
        var p = new InteractionPosition();
        p.recordBlock(BLOCK, 0);
        assertSame(BLOCK, p.onScreenInit(true, WINDOW * 10));
    }

    @Test
    void freshEntityClickAttaches() {
        var p = new InteractionPosition();
        p.recordEntity(ENTITY, 0);
        assertSame(ENTITY, p.onScreenInit(true, WINDOW));
    }

    @Test
    void staleEntityClickIsDropped() {
        var p = new InteractionPosition();
        p.recordEntity(ENTITY, 1000);
        assertNull(p.onScreenInit(true, 1000 + WINDOW + 1));
        assertNull(p.current());
    }

    @Test
    void staleEntityClickIsNotRevivedByLaterScreen() {
        var p = new InteractionPosition();
        p.recordEntity(ENTITY, 0);
        p.onScreenInit(true, 10_000);
        assertNull(p.onScreenInit(true, 10_100));
    }

    @Test
    void lateStaleEntityClickClearsActivePosition() {
        var p = new InteractionPosition();
        p.recordBlock(BLOCK, 0);
        p.onScreenInit(true, 100);
        p.recordEntity(ENTITY, 200);
        assertNull(p.onScreenInit(true, 200 + WINDOW + 1));
        assertNull(p.current());
    }

    @Test
    void latestClickWins() {
        var p = new InteractionPosition();
        p.recordBlock(BLOCK, 0);
        p.recordEntity(ENTITY, 100);
        assertSame(ENTITY, p.onScreenInit(true, 200));
    }

    @Test
    void reInitWithoutClickKeepsPosition() {
        var p = new InteractionPosition();
        p.recordEntity(ENTITY, 0);
        p.onScreenInit(true, 100);
        assertSame(ENTITY, p.onScreenInit(true, 150));
        assertSame(ENTITY, p.onScreenInit(true, 60_000));
    }

    @Test
    void nonContainerScreenDoesNotConsumeClick() {
        var p = new InteractionPosition();
        p.recordEntity(ENTITY, 0);
        assertNull(p.onScreenInit(false, 100));
        assertSame(ENTITY, p.onScreenInit(true, 200));
    }

    @Test
    void clearedAfterClose() {
        var p = new InteractionPosition();
        p.recordBlock(BLOCK, 0);
        p.onScreenInit(true, 100);
        p.clear();
        assertNull(p.current());
        assertNull(p.onScreenInit(true, 200));
    }

    @Test
    void clearDropsPendingClick() {
        var p = new InteractionPosition();
        p.recordBlock(BLOCK, 0);
        p.clear();
        assertNull(p.onScreenInit(true, 100));
    }
}
