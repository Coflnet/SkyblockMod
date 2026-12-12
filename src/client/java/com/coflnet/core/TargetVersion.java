package com.coflnet.core;

/** Decides whether a running Minecraft version id belongs to the release line the mod targets. */
public final class TargetVersion {
    private TargetVersion() {
    }

    /**
     * True for the target release ("26.4"), its patch releases ("26.4.1") and its pre/rc builds
     * ("26.4-rc-1"), matching the range accepted by fabric.mod.json. Other lines such as 26.5 or
     * 26.40 are rejected.
     */
    public static boolean accepts(String versionId, String target) {
        if (versionId == null || !versionId.startsWith(target)) return false;
        if (versionId.length() == target.length()) return true;
        char next = versionId.charAt(target.length());
        return next == '-' || next == '.';
    }
}
