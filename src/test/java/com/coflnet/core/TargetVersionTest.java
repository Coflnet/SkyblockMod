package com.coflnet.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetVersionTest {
    @Test
    void acceptsReleasePatchPreAndRc() {
        for (String id : new String[]{"26.4", "26.4-rc-1", "26.4-pre-3", "26.4-snapshot-2", "26.4.1"}) {
            assertTrue(TargetVersion.accepts(id, "26.4"), id);
        }
    }

    @Test
    void rejectsOtherLines() {
        for (String id : new String[]{"26.3", "26.5", "26.40", "26.41-rc-1", "126.4", "", "26"}) {
            assertFalse(TargetVersion.accepts(id, "26.4"), id);
        }
        assertFalse(TargetVersion.accepts(null, "26.4"));
    }
}
