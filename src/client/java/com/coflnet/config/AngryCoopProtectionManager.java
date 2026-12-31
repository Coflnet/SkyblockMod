package com.coflnet.config;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Utility class for managing the Angry Co-op protection configuration.
 */
public class AngryCoopProtectionManager {
    public static void reloadConfig() {
        CoflModConfig.reload();
    }

    public static CoflModConfig getConfig() {
        return CoflModConfig.get();
    }

    public static boolean isEnabled() {
        return getConfig().angryCoopProtectionEnabled;
    }

    public static void setEnabled(boolean enabled) {
        CoflModConfig cfg = getConfig();
        cfg.angryCoopProtectionEnabled = enabled;
        cfg.save();
    }

    /** Lower case names of the known co-op members. */
    public static Set<String> coopMembers() {
        Set<String> members = getConfig().coopMembers;
        return members == null ? Set.of() : members;
    }

    /** Remembers a co-op member across restarts; the config is only written for a new name. */
    public static void rememberCoopMember(String name) {
        CoflModConfig cfg = getConfig();
        if (cfg.coopMembers == null) {
            cfg.coopMembers = new LinkedHashSet<>();
        }
        if (cfg.coopMembers.add(name)) {
            cfg.save();
        }
    }
}
