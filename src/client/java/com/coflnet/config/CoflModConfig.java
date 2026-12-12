package com.coflnet.config;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.coflnet.core.InfoDisplayDefaults;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class CoflModConfig {
    private static final Gson gson = new Gson();
    private static File configFile() {
        return new File(Minecraft.getInstance().gameDirectory, "config/CoflSky/coflmod.json");
    }
    
    // Text widget position settings
    public int textWidgetOffsetX = -5;
    public int textWidgetOffsetY = 5;

    // Render the native Bazaar graph samples as a readable chart. Shift keeps the original tooltip.
    public boolean readableBazaarCharts = true;
    
    // Sell protection settings
    public boolean sellProtectionEnabled = true;
    public long sellProtectionThreshold = 1000000; // Default: 1 million coins

    public boolean angryCoopProtectionEnabled = true;

    // Creating a BIN auction at the price Hypixel pre-filled (10-5000 coins) needs Ctrl held.
    public boolean defaultBinPriceProtectionEnabled = true;

    // Developer mode: when on, container screens show a "Copy Dump" button that
    // copies the open container's title/size/slots to the clipboard. Off by default.
    public boolean devMode = false;

    // Trade overlay: when on, the SkyCofl TradeGUI replaces the Hypixel trade
    // window. Independent of dev mode (which only controls the Copy Dump button).
    public boolean tradeGuiEnabled = false;

    // Bazaar order guidance: outlines the next click while placing or relisting an order. Opt-in.
    public boolean bazaarOrderGuidanceEnabled = false;
    // Marks outbid own orders in the orders menu and suggests relisting slow ones. Opt-in.
    public boolean bazaarRelistSuggestionsEnabled = false;

    // TradeGUI item-list column count (1-3). Persisted so the user's choice
    // sticks across trades and restarts. Default 1 (the original look).
    public int tradeListColumns = 1;

    // Permanent, backend-updatable HUD "info displays" (1-3, fixed slots).
    // Always exactly 3 entries; see ensureInfoDisplays().
    public List<InfoDisplaySettings> infoDisplays;

    // Marker for one-time info display config migrations. Must stay 0 here: a file
    // written before the field existed has to read as "not migrated". Fresh configs
    // are stamped with the current version in load().
    public int infoDisplayDefaultsVersion = 0;

    // When true (default), the info displays stay visible even while a container/other
    // GUI is open, not just when no GUI (or only chat) is open - that's the point of
    // calling them "permanent". Off reverts to hiding behind any non-chat screen.
    public boolean infoDisplaysShowInGuis = true;

    /** Per-display layout/appearance, user-editable via /cofl displays or the settings GUI. */
    public static final class InfoDisplaySettings {
        public int id;
        public boolean enabled;
        // Fractions (0..1) of the scaled screen size; see com.coflnet.core.InfoDisplayLayout.
        public double x;
        public double y;
        public double scale = 1.0;
        public double backgroundAlpha = 0.35;
        public double textAlpha = 1.0;

        public InfoDisplaySettings() {
        }

        public InfoDisplaySettings(int id, boolean enabled, double x, double y) {
            this.id = id;
            this.enabled = enabled;
            this.x = x;
            this.y = y;
        }
    }

    /** Sensible default layout for a given display slot (top-right, stacked). */
    public static InfoDisplaySettings defaultInfoDisplay(int id) {
        return new InfoDisplaySettings(id, InfoDisplayDefaults.defaultEnabled(id), 0.62, 0.02 + (id - 1) * 0.30);
    }

    /**
     * Fills in the 3 fixed display slots with defaults if missing/corrupt: an
     * old config file (Gson leaves the field null), a hand-edited file with the
     * wrong number of entries, or a null entry inside the list.
     */
    public void ensureInfoDisplays() {
        if (infoDisplays == null || infoDisplays.size() != 3) {
            infoDisplays = new ArrayList<>();
            for (int id = 1; id <= 3; id++) {
                infoDisplays.add(defaultInfoDisplay(id));
            }
            return;
        }
        for (int i = 0; i < infoDisplays.size(); i++) {
            if (infoDisplays.get(i) == null) {
                infoDisplays.set(i, defaultInfoDisplay(i + 1));
            }
        }
    }

    /** Runs pending one-time migrations (slot 3 on by default); returns true if the config changed. */
    public boolean migrateInfoDisplays() {
        if (!InfoDisplayDefaults.needsMigration(infoDisplayDefaultsVersion)) {
            return false;
        }
        for (InfoDisplaySettings settings : infoDisplays) {
            settings.enabled = InfoDisplayDefaults.enabledAfterMigration(settings.id, settings.enabled, infoDisplayDefaultsVersion);
        }
        infoDisplayDefaultsVersion = InfoDisplayDefaults.CURRENT_VERSION;
        return true;
    }

    /** Looks up a display's settings by id (1-3); null if not present. */
    public InfoDisplaySettings displaySettings(int id) {
        if (infoDisplays == null) {
            return null;
        }
        for (InfoDisplaySettings settings : infoDisplays) {
            if (settings != null && settings.id == id) {
                return settings;
            }
        }
        return null;
    }

    // Single shared, lazily-loaded instance. All managers (DevManager,
    // TradeGuiManager, SellProtectionManager, ...) delegate to this so there is
    // exactly one in-memory copy of the config. Without it, each manager cached
    // its own copy and a save() from one could clobber a fresh change made
    // through another.
    private static CoflModConfig instance = null;

    /** Returns the shared config instance, loading it from disk on first use. */
    public static synchronized CoflModConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    /** Discards the cached instance and re-reads it from disk. */
    public static synchronized CoflModConfig reload() {
        instance = load();
        return instance;
    }

    public static CoflModConfig load() {
        return load(configFile());
    }

    static CoflModConfig load(File file) {
        if (file.exists()) {
            try (FileReader reader = new FileReader(file)) {
                CoflModConfig config = gson.fromJson(reader, CoflModConfig.class);
                if (config != null) {
                    config.ensureInfoDisplays();
                    if (config.migrateInfoDisplays()) {
                        config.save(file);
                    }
                    return config;
                }
            } catch (IOException | JsonParseException e) {
                System.err.println("[SkyCofl] Cannot read " + file + "; using defaults: " + e.getMessage());
            }
        }

        // Return default config if loading fails or file doesn't exist
        CoflModConfig config = new CoflModConfig();
        config.ensureInfoDisplays();
        config.infoDisplayDefaultsVersion = InfoDisplayDefaults.CURRENT_VERSION;
        return config;
    }
    
    public void save() {
        save(configFile());
    }

    private void save(File file) {
        try {
            file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                gson.toJson(this, writer);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
