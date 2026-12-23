package com.coflnet;

import com.mojang.blaze3d.Blaze3D;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.coflnet.core.BackgroundQueue;
import com.coflnet.core.BoundedLruMap;
import com.coflnet.core.FlipMessages;
import com.coflnet.core.DescriptionRequest;
import com.coflnet.core.MenuClassifier;
import com.coflnet.core.SynchronizedHashMap;

import CoflCore.classes.Position;
import CoflCore.classes.Settings;
import CoflCore.commands.models.HotkeyRegister;
import CoflCore.configuration.Config;
import CoflCore.configuration.GUIType;
import com.coflnet.gui.BinGUI;
import com.coflnet.gui.bazaar.BazaarCharts;
import com.coflnet.gui.sales.RecentSalesOverlay;
import com.coflnet.core.DescriptionEndpointOverride;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.DetectedVersion;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.nbt.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.*;
import net.minecraft.core.BlockPos;

import com.coflnet.gui.RenderUtils;
import com.coflnet.gui.cofl.CoflBinGUI;
import com.coflnet.gui.cofl.CoflSettingsScreen;
import com.coflnet.gui.tfm.TfmBinGUI;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.Message;
import com.mojang.brigadier.arguments.StringArgumentType;

import CoflCore.CoflCore;
import CoflCore.CoflSkyCommand;
import CoflCore.commands.Command;
import CoflCore.commands.CommandType;
import CoflCore.commands.RawCommand;
import CoflCore.commands.models.ModListData;
import CoflCore.handlers.DescriptionHandler;
import CoflCore.handlers.EventRegistry;
import CoflCore.network.WSClientWrapper;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.Holder;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Team;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionResult;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import oshi.util.tuples.Pair;

public class CoflModClient implements ClientModInitializer {
    public static final String targetVersion = "26.4";
    public static final int InventorysizeWithOffHand = 5 * 9 + 1;
    // Private-use marker rendered with a zero-width custom font so text_Tunnels
    // can match it without showing a missing-glyph box in chat.
    static final String TEXT_TUNNELS_MESSAGE_PREFIX = "\uE000";
    static final Identifier TEXT_TUNNELS_MESSAGE_FONT = Identifier.fromNamespaceAndPath("coflmod", "hidden_marker");
    public static Gson gson = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().create();
    private static boolean keyPressed = false;
    private static boolean coflInfoShown = false;
    private static int counter = 0;
    private static final KeyMapping.Category SKYCOFL_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("coflnet", "skycofl"));
    private static final KeyMapping.Category SKYCOFL_UNCHANGEABLE_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("coflnet", "skycofl_unchangeable"));
    public static KeyMapping bestflipsKeyBinding;
    public static KeyMapping uploadItemKeyBinding;
    public static KeyMapping openSettingsKeyBinding;
    public static List<KeyMapping> additionalKeyBindings = new ArrayList<KeyMapping>();
    public static Map<KeyMapping, HotkeyRegister> keybindingsToHotkeys = new HashMap<KeyMapping, HotkeyRegister>();
    // Bounded (LRU) instead of an unbounded Set: this is only used to dedupe repeated
    // "missing description" tooltip lookups and item-id scans within a play session.
    // It is already cleared per container-screen open (see ScreenEvents.AFTER_INIT
    // below); the LRU cap is defense in depth for long sessions that never trigger
    // that clear (e.g. only ever hovering the player inventory).
    public static final BoundedLruMap<String, Boolean> knownIds = new BoundedLruMap<>(5000);
    public static Pair<String, String> lastScoreboardUploaded = new Pair<>("","0");
    private String username = "";
    private String lastCheckedUsername = ""; // Track last username to detect account switches
    private boolean uploadedScoreboard = false;
    private static net.minecraft.world.inventory.AbstractContainerMenu highlightMenu = null;
    private static boolean popupShown = false;
    public static final com.coflnet.core.InteractionPosition interactionPosition = new com.coflnet.core.InteractionPosition();
    public static CoflModClient instance;
    public static SignBlockEntity sign = null;
    // Written from the render/client thread and consumed by ClientPlayerEntityMixin
    // on the network thread, so it must be volatile for the write to be visible.
    public static volatile String pendingBazaarSearch = null;
    // Trade coins input: when set, the next sign editor that opens (from clicking
    // the trade Coins-transaction slot) is auto-filled with this value, mirroring
    // the bazaar-search auto-fill flow. Format is a plain digit string.
    public static volatile String pendingCoinAmount = null;
    // Sign suggestion armed by clicking an InfoDisplay line (onClick "fillsign:<json>"). Unlike
    // findPriceSuggestion() (which auto-fills the next matching sign unprompted), this only fills
    // after the user clicks the info line - used by the Instant Buy "buy max" suggestion. Payload is
    // a JSON object: {"line":"<4th sign line to match>","value":"<text>","name":"<button item name>",
    // "slot":<gui index>}. line+value are required; name/slot pick the right button when several exist.
    public static volatile String pendingSignFill = null;
    // Epoch ms after which pendingSignFill is discarded unused; 0 = never (click-armed fills).
    public static volatile long pendingSignFillExpiresAt = 0;
    // Set while a click-armed sign fill auto-opens a sign, so SignEditScreenMixin can suppress the
    // sign editor's rendering and avoid it flashing on screen for the brief moment before it closes.
    // Cleared once the sign editor is closed (scheduleSignClose) or the fill is consumed/aborted.
    public static volatile boolean suppressSignRender = false;
    // Trade partner full name captured from chat. Hypixel truncates the name in
    // the trade window title (e.g. "VerticleFr"), but the trade-request chat line
    // carries the FULL name. TradeGUI prefers this over the truncated title.
    public static volatile String lastTradePartner = null;
    public static boolean flipperChatOnlyMode = false;
    
    // Scoreboard dirty flag - set by ScoreboardMixin when packets arrive
    private static volatile boolean scoreboardDirty = false;
    private static volatile long lastScoreboardProcessMs = 0L;
    private static final long SCOREBOARD_PROCESS_INTERVAL_MS = 250L;
    
    // Staggered refresh tracking: inventory name -> last request time. Bounded (LRU):
    // lastDescriptionLoadRequestByMenu in particular is keyed by title + menu identity
    // hash, so it gains one entry per container instance ever opened in the session -
    // truly unbounded otherwise. Only recent menus matter for the debounce these exist for.
    private static final BoundedLruMap<String, Long> lastDescriptionLoadRequestByMenu = new BoundedLruMap<>(500);
    private static final com.coflnet.core.LogDedupe invalidLineLogDedupe = new com.coflnet.core.LogDedupe(256);
    private static final com.coflnet.core.DescriptionQueue descriptionQueue =
            new com.coflnet.core.DescriptionQueue(task -> Minecraft.getInstance().execute(task), 500);
    private static final long DESCRIPTION_LOAD_TRIGGER_DEBOUNCE_MS = 250;
    private static final AtomicBoolean connectionStartInProgress = new AtomicBoolean(false);
    private static final ExecutorService connectionLifecycleExecutor =
    Executors.newSingleThreadExecutor(Thread.ofVirtual().name("cofl-connection-", 0).factory());
    private static final SecureRandom connectConfirmationRandom = new SecureRandom();
    private static final long UNTRUSTED_CONNECT_CONFIRMATION_TIMEOUT_MS = 30_000L;
    private static volatile String pendingUntrustedConnectToken;
    private static volatile String[] pendingUntrustedConnectArgs;
    private static volatile long pendingUntrustedConnectExpiresAtMs;
    private static volatile ServerContext currentServerContext = ServerContext.UNKNOWN;
    
    // Maps new UUIDs to original UUID when items update with new UUIDs but same title
    // This allows finding descriptions loaded for the original UUID when hovering an item with updated UUID.
    // Bounded (LRU): never explicitly cleared, so without a cap this grows for the whole client session.
    public static final BoundedLruMap<String, String> uuidToOriginalUuid = new BoundedLruMap<>(2000);

    // Single background worker for anything that can take the CoflSkyCore WSClientWrapper's
    // lock (SendMessage/processCommand/etc.) so a stuck reconnect attempt (which holds that
    // lock for up to the connect timeout) can never stall the render thread. See submit() call
    // sites below for what got moved off the render thread and why.
    public static final BackgroundQueue backgroundQueue = new BackgroundQueue("CoflSky-Background");

    // Bumped whenever loaded tooltip descriptions change (a fresh loadDescriptionForInventory
    // response lands, or a UUID gets remapped). Per-frame per-slot mixins (ItemHighlightMixin)
    // use this to know when their per-slot cache is stale, instead of recomputing every frame.
    public static final AtomicLong descriptionsVersion = new AtomicLong();

    private enum ServerContext {
        UNKNOWN(null),
        SKYBLOCK(null);

        private final String requestValue;

        ServerContext(String requestValue) {
            this.requestValue = requestValue;
        }

        private boolean isSupported() {
            return this != UNKNOWN;
        }
    }

    /**
     * Wraps a ScreenEvents.AFTER_INIT handler with dev-mode timing (see PerfTracer) so a slow
     * screen-init hook shows up in {@code /cofl perf} instead of being invisible.
     */
    private static net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit perfWrapAfterInit(
            String hookName, net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit delegate) {
        return (client, screen, scaledWidth, scaledHeight) -> {
            long start = PerfTracer.begin();
            try {
                delegate.afterInit(client, screen, scaledWidth, scaledHeight);
            } finally {
                PerfTracer.end(hookName, start);
            }
        };
    }

    public class TooltipMessage implements  Message{
        private final String text;

        public TooltipMessage(String text) {
            this.text = text != null ? text : "";
        }
        @Override
        public String getString() {
            return text;
        }
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        username = Minecraft.getInstance().getUser().getName();
        lastCheckedUsername = username; // Initialize with current username
        Path configDir = FabricLoader.getInstance().getConfigDir();
        CoflCore cofl = new CoflCore();
        cofl.init(configDir);
        DescriptionEndpointOverride.applySystemProperty();
        cofl.registerEventFile(new EventSubscribers());
        ensureTextTunnelsConfig();

        // Stopgap thread-safety: DescriptionHandler.tooltipItemIdMap is a bare
        // public static HashMap in CoflSkyCore, written from background description-load
        // threads and read every frame on the render thread. Swap in a synchronized
        // implementation until the library exposes a proper concurrent map.
        DescriptionHandler.tooltipItemIdMap = new SynchronizedHashMap<>();

        // Reflect any dev-mode setting already on disk into the perf tracer/watchdog.
        PerfTracer.setDevModeEnabled(com.coflnet.config.DevManager.isEnabled());

        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
            RenderUtils.init();
        });

        bestflipsKeyBinding = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "keybinding.coflmod.bestflips",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_B,
                SKYCOFL_CATEGORY));
        uploadItemKeyBinding = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "keybinding.coflmod.uploaditem",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_I,
                SKYCOFL_CATEGORY));
        openSettingsKeyBinding = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "keybinding.coflmod.opensettings",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_O,
            SKYCOFL_CATEGORY));

        BazaarCharts.initialize(SKYCOFL_CATEGORY);
        RecentSalesOverlay.initialize(SKYCOFL_CATEGORY);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Feeds the dev-mode render-thread stall watchdog; cheap even when off.
            PerfTracer.recordFrame();
            goalProgressTick(client);
            statsAutoCloseTick(client);
            BazaarCharts.tick(client);
            RecentSalesOverlay.tick(client);

            // Process scoreboard updates if dirty flag is set (set by ScoreboardMixin)
            if (scoreboardDirty && client.player != null) {
                long now = System.currentTimeMillis();
                if (now - lastScoreboardProcessMs >= SCOREBOARD_PROCESS_INTERVAL_MS) {
                    scoreboardDirty = false;
                    lastScoreboardProcessMs = now;
                    try {
                        processScoreboardUpdate();
                    } catch (Exception e) {
                        System.out.println("Error processing scoreboard update: " + e.getMessage());
                    }
                }
            }

            if (bestflipsKeyBinding.isDown()) {
                if (counter == 0) {
                    // EventRegistry.onOpenBestFlip ends in a direct (non-thread-hopping)
                    // WSClientWrapper.SendMessage call, which is synchronized on the
                    // wrapper's monitor - the same monitor a stuck reconnect attempt
                    // holds for up to its connect timeout. Never call it from the render
                    // thread directly.
                    String usernameSnapshot = username;
                    backgroundQueue.submit(() -> EventRegistry.onOpenBestFlip(usernameSnapshot, true));
                }
                if (counter < 2)
                    counter++;
            } else {
                counter = 0;
            }

            if(uploadItemKeyBinding.consumeClick())
                handleGetHoveredItem(client);

            if (openSettingsKeyBinding.consumeClick()) {
                String usernameSnapshot = username;
                backgroundQueue.submit(() -> CoflSkyCommand.processCommand(new String[]{"get", "json"}, usernameSnapshot));
                try {
                    client.gui.setScreen(CoflSettingsScreen.create(client.gui.screen()));
                } catch (Throwable t) {
                    sendChatMessage("§cFailed to open settings GUI. YACL is missing or failed to load (please add the lastest version of YACL mod to your mods).");
                    System.out.println("Failed to open settings GUI: " + t.getMessage());
                    t.printStackTrace();
                }
            }

            if (additionalKeyBindings == null) return;
            try{
                for (KeyMapping additionalKeyBinding : additionalKeyBindings) {
                    if(additionalKeyBinding.consumeClick()){
                        String keyName = keybindingsToHotkeys.get(additionalKeyBinding).Name;
                        // Reading the hovered stack's NBT touches Minecraft state, so it must
                        // stay on the render thread; only the network send is deferred.
                        String toAppend = getContextToAppend(client.player.getInventory().getItem(client.player.getInventory().getSelectedSlot()));
                        String usernameSnapshot = Minecraft.getInstance().getUser().getName();

                        System.out.println("Exec hotkey "+ keyName + toAppend);
                        backgroundQueue.submit(() -> CoflSkyCommand.processCommand(
                                new String[]{"hotkey", keyName+toAppend}, usernameSnapshot));
                    }
                }
            } catch (ConcurrentModificationException e) {
                System.out.println("Additional Keybindings currently in use somewhere else, retrying...");
            }
        });

        ClientPlayConnectionEvents.JOIN.register(this::onWorldJoin);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            com.coflnet.config.TradeGuiManager.clearAccountTier();
            applyServerContext(ServerContext.UNKNOWN);
            onBackendDisconnected();
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper != null || connectionStartInProgress.get()) {
                System.out.println("Disconnected from server");
                stopConnectionAsync();
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            registerDefaultCommands(dispatcher, "cofl");
            registerDefaultCommands(dispatcher, "cl");



            dispatcher.register(ClientCommands.literal("fc")
                .executes(context -> {
                    // /fc with no arguments (toggles the chat server side)
                    String usernameSnapshot = username;
                    backgroundQueue.submit(() -> CoflSkyCommand.processCommand(new String[]{"chat"}, usernameSnapshot));
                    return 1;
                })
                .then(ClientCommands.literal("toggle")
                    .executes(context -> {
                        // /fc toggle - toggles flipper chat only mode
                        flipperChatOnlyMode = !flipperChatOnlyMode;
                        String message = flipperChatOnlyMode ? 
                            "§aFlipper Chat Only Mode enabled. All messages will be sent to flipper chat." : 
                            "§cFlipper Chat Only Mode disabled.";
                        sendChatMessage(message);
                        return 1;
                    })
                )
                .then(ClientCommands.argument("args", StringArgumentType.greedyString())
                    .suggests((context, builder) -> {
                        String[] suggestions = {":tableflip:", ":sad:", ":smile:", ":grin:", ":heart:", ":skull:", ":airplane:", ":check:", "<3",
                                ":star:", ":yes:", ":no:", ":java:", ":arrow", ":shrug:", "o/", ":123:", ":totem:", ":typing:",
                                ":maths:", ":snail:", ":thinking:", ":gimme:", ":wizard:", ":pvp:", ":peace:", ":oof:", ":puffer:",
                                ":yey:", ":cat:", ":dab:", ":dj:", ":snow:", ":^_^:", ":^-^:", ":sloth:", ":cute:", ":dog:",
                                ":fyou:", ":angwyflip:", ":snipe:", ":preapi:", ":tm:", ":r:", ":c:", ":crown:", ":fire:",
                                ":sword:", ":shield:", ":cross:", ":star1:", ":star2:", ":star3:", ":star4:", ":rich:", ":boop:",
                                ":yay:", ":gg:"};
                        String input = context.getInput();
                        String[] inputParts = input.split(" ");
                        String currentWord = inputParts.length > 0 ? inputParts[inputParts.length - 1] : "";

                        for (String suggestion : suggestions) {
                            if (suggestion.toLowerCase().startsWith(currentWord.toLowerCase())) {
                                builder.suggest(suggestion, new TooltipMessage("Will be replaced with the emoji"));
                            }
                        }
                        return builder.buildFuture();
                    })
                    .executes(context -> {
                        String[] args = context.getArgument("args", String.class).split(" ");
                        String[] newArgs = new String[args.length + 1];
                        System.arraycopy(args, 0, newArgs, 1, args.length);
                        newArgs[0] = "chat";
                        String usernameSnapshot = username;
                        backgroundQueue.submit(() -> CoflSkyCommand.processCommand(newArgs, usernameSnapshot));
                        return 1;
                    })
                )
            );
        });

        // Registered before the other AFTER_INIT hooks so they see the position: hands the
        // clicked block/entity position to the container screen that opens after the click.
        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.interactionPosition", (client, screen, scaledWidth, scaledHeight) ->
                interactionPosition.onScreenInit(screen instanceof AbstractContainerScreen<?>, System.currentTimeMillis())));

        // Dev mode: inject a "Copy Dump" button into any container screen so the
        // open container's signature can be copied to the clipboard (you cannot
        // type chat commands while a container GUI has focus). Only added when
        // dev mode is enabled via /cofl dev on.
        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.copyDumpButton", (client, screen, scaledWidth, scaledHeight) -> {
            if (!com.coflnet.config.DevManager.isEnabled()) {
                return;
            }
            if (!(screen instanceof ContainerScreen)) {
                return;
            }
            // AFTER_INIT also fires on window resize; on resize Minecraft clears the
            // widget list before calling init() again, so a fresh add is normally
            // correct - but guard against a duplicate button in case something
            // triggers a second init() without clearing widgets first.
            var widgets = net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen);
            boolean alreadyAdded = widgets.stream().anyMatch(widget ->
                    widget instanceof net.minecraft.client.gui.components.Button button
                            && button.getMessage() != null
                            && "Copy Dump".contentEquals(button.getMessage().getString()));
            if (alreadyAdded) {
                return;
            }
            net.minecraft.client.gui.components.Button dumpButton =
                    net.minecraft.client.gui.components.Button.builder(
                            Component.literal("Copy Dump"),
                            btn -> copyOpenContainerDumpToClipboard()
                    ).bounds(2, 2, 80, 16).build();
            widgets.add(dumpButton);
        }));

        // Trade pricing: when a Hypixel trade window opens, trigger the existing
        // description/price pipeline for its items so worth data is available.
        // The trade title is not in the SKYBLOCK_MENU allowlist that
        // loadDescriptionsForInv gates on, so we trigger the price load directly.
        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.tradePricing", (client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof ContainerScreen cs && isTradeScreenByTitle(cs)) {
                com.coflnet.gui.trade.TradePriceCache.clear();
                // AFTER_INIT usually runs before the first content packet. Only
                // price here when the divider layout is already populated; the
                // packet hook handles the normal delayed-population path.
                if (isTradeScreen(cs)) {
                    com.coflnet.gui.trade.TradePriceCache.request(cs);
                    openTradeOverlayIfReady(cs.getMenu().containerId);
                }
            }
        }));

        // General screen event to check for account switches in menus
        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.accountSwitchCheck", (client, screen, scaledWidth, scaledHeight) -> {
            // Only check for account switches when not connected to a server
            if (client.player == null) {
                checkAndHandleAccountSwitch();
            }
        }));

        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.binPurchaseOverlay", (client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof AbstractContainerScreen<?> acs) {
                boolean auctionScreen = screen instanceof ContainerScreen cs && cs.getTitle() != null && isBINAuction(cs);
                FlipMessages.containerOpened(acs.getMenu(), auctionScreen);
            }
            if (screen instanceof ContainerScreen gcs && CoflCore.config.purchaseOverlay != null && gcs.getTitle() != null ) {
                // System.out.println(gcs.getTitle().getString());
                if (!(client.gui.screen() instanceof BinGUI) && isBINAuction(gcs)) {
                    if (CoflCore.config.purchaseOverlay == GUIType.COFL) client.gui.setScreen(new CoflBinGUI(gcs));
                    if (CoflCore.config.purchaseOverlay == GUIType.TFM) client.gui.setScreen(new TfmBinGUI(gcs));
                }
            }
        }));

        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.loadDescriptions", (client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof AbstractContainerScreen<?> hs) {
                knownIds.clear();
                // AFTER_INIT also fires on resize; only a different menu re-checks highlight records.
                if (hs.getMenu() != highlightMenu) {
                    highlightMenu = hs.getMenu();
                    invalidateDescriptionRequest();
                    com.coflnet.core.HighlightRegistry.menuOpened(hs.getTitle().getString());
                }
                // A fresh order view confirms state even when its items have not changed.
                if (com.coflnet.core.MenuClassifier.isBazaarOrders(hs.getTitle().getString())) {
                    invalidateDescriptionRequest();
                }
                loadDescriptionsForInv(hs);
                if(!uploadedScoreboard)
                {
                    uploadScoreboard();
                    uploadTabList();
                    uploadedScoreboard = true;
                }
            }
        }));

        ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
            long perfStart = PerfTracer.begin();
            try {
                // Computed once and reused below instead of recomputing per branch.
                String stackId = getIdFromStack(stack);
                boolean devMode = com.coflnet.config.DevManager.isEnabled();

                // Check if this UUID maps to an original UUID that has descriptions
                String lookupId = uuidToOriginalUuid.getOrDefault(stackId, stackId);

                if (!knownIds.containsKey(stackId) && !knownIds.containsKey(lookupId)
                        && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> hs) {

                    if(!stack.isEmpty() && !stackId.equals("Go Back;1"))
                        loadDescriptionsForInv(hs);
                    knownIds.put(stackId, Boolean.TRUE);
                    if (devMode) {
                        System.out.println("Missing descriptions for " + stackId);
                    }
                    return;
                }

                var screen = Minecraft.getInstance().gui.screen();
                DescriptionHandler.DescModification[] tooltips = screen instanceof com.coflnet.gui.trade.TradeGUI
                        || screen instanceof com.coflnet.gui.trade.CoinInputGUI
                        ? com.coflnet.gui.trade.TradePriceCache.tooltipData(stack, stackId)
                        : getMappedTooltipData(stackId);
                if(tooltips == null)
                    return;

                var text = stack.get(DataComponents.LORE);
                List<Component> ogLoreLines = text == null ? new ArrayList<>() : text.lines();

                for (DescriptionHandler.DescModification tooltip : tooltips) {
                    switch (tooltip.type) {
                        case "APPEND":
                            lines.add(Component.literal(tooltip.value + " "));
                            break;
                        case "REPLACE":
                            if (tooltip.line < 0 || tooltip.line >= lines.size() || tooltip.line >= ogLoreLines.size()) {
                                if (devMode && invalidLineLogDedupe.shouldLog("Invalid line index: " + tooltip.line + " for tooltip: " + tooltip.value)) {
                                    System.out.println("Invalid line index: " + tooltip.line + " for tooltip: " + tooltip.value);
                                }
                                continue; // Skip if the line index is invalid
                            }
                            int targetLine = tooltip.line;
                            if(targetLine > 0
                                    && targetLine + 1 < ogLoreLines.size()
                                    && ChatFormatting.stripFormatting(ogLoreLines.get(targetLine).toString()).equals(ChatFormatting.stripFormatting(lines.get(targetLine).toString()))) {
                                if (devMode && invalidLineLogDedupe.shouldLog("lines differ " + targetLine + stack.getHoverName().getString())) {
                                    System.out.println("lines differ `" + ChatFormatting.stripFormatting(ogLoreLines.get(targetLine + 1).toString()) + "` to `" + ChatFormatting.stripFormatting(lines.get(targetLine).toString())  + "`");
                                }
                                targetLine++; // assume another mod added a line and move this down
                            }
                            lines.remove(targetLine);
                            lines.add(targetLine, Component.literal(tooltip.value));
                            break;
                        case "INSERT":
                            int insertAt = Math.max(0, Math.min(tooltip.line, lines.size()));
                            lines.add(insertAt, Component.literal(tooltip.value));
                            break;
                        case "DELETE":
                            if (tooltip.line < 0 || tooltip.line >= lines.size()) {
                                if (devMode && invalidLineLogDedupe.shouldLog("Invalid delete line index: " + tooltip.line)) {
                                    System.out.println("Invalid delete line index: " + tooltip.line);
                                }
                                continue;
                            }
                            lines.remove(tooltip.line);
                            break;
                        case "HIGHLIGHT":
                            // handled in mixin
                            break;
                        default:
                            if (devMode && invalidLineLogDedupe.shouldLog("Unknown type: " + tooltip.type)) {
                                System.out.println("Unknown type: " + tooltip.type);
                            }
                    }
                }

                // Add sell protection warnings to tooltips
                addSellProtectionTooltip(stack, lines);
            } finally {
                PerfTracer.end("itemTooltipCallback", perfStart);
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("coflnet", "countdown_hud"), (drawContext) -> {
            long perfStart = PerfTracer.begin();
            try {
                if (EventSubscribers.showCountdown && EventSubscribers.countdownData != null
                        && (Minecraft.getInstance().gui.screen() == null
                                || Minecraft.getInstance().gui.screen() instanceof ChatScreen)) {
                    int heightPercentage = EventSubscribers.countdownData.getHeightPercentage();
                    int widthPercentage = EventSubscribers.countdownData.getWidthPercentage();
                    int screenWidth = drawContext.guiWidth();
                    int screenHeight = drawContext.guiHeight();

                    int x = (screenWidth * widthPercentage) / 100;
                    int y = (screenHeight * heightPercentage) / 100;

                    RenderUtils.drawStringWithShadow(
                            drawContext,
                            EventSubscribers.countdownData.getPrefix()
                                    + getStringFromDouble(EventSubscribers.getCountdown(), EventSubscribers.countdownData.getMaxPrecision()),
                            x,
                            y,
                            0xFFFFFFFF, EventSubscribers.countdownData.getScale().intValue());
                }
            } finally {
                PerfTracer.end("hud.countdown", perfStart);
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("coflnet", "info_displays"),
                com.coflnet.gui.hud.InfoDisplayRenderer.INSTANCE);

        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            String messageText = message.getString();
            if (!overlay)
                onPossibleGoalProgressMessage(messageText);
            // Capture the full trade-partner name from trade-request chat lines
            // (Hypixel truncates it in the trade window title).
            captureTradePartner(messageText);
            // Skip backend processing for our own display messages to avoid a feedback loop.
            if (!messageText.startsWith(TEXT_TUNNELS_MESSAGE_PREFIX)) {
                List<String> lines = chatLinesForBackend(message, messageText);
                Runnable forward = () -> lines.forEach(EventRegistry::onChatMessage);
                // The backend stores a trade from the last trade-window upload before this line.
                if (!com.coflnet.gui.trade.TradePriceCache.holdUntilUploaded(messageText, forward))
                    forward.run();
                if(EventRegistry.shouldBlockChatMessage(messageText))
                    return false;
            }
            return true;
        });

        ScreenEvents.AFTER_INIT.register(perfWrapAfterInit("afterInit.titleScreenPopup", (minecraftClient, screen, i, i1) -> {
            if(!(Minecraft.getInstance().gui.screen() instanceof TitleScreen)) return;
            
            // Check for account switches in the title screen
            checkAndHandleAccountSwitch();
            
            if (!popupShown && !checkVersionCompability()) {
                popupShown = true;
                Screen currentScreen = Minecraft.getInstance().gui.screen();
                Minecraft.getInstance().gui.setScreen(
                        new PopupScreen.Builder(currentScreen, Component.literal("Warning"))
                                .addButton(Component.literal("Modrinth"), popupScreen -> {
                                    Blaze3D.openUri(URI.create("https://modrinth.com/mod/skycofl/versions"));
                                })
                                .addButton(Component.literal("Curseforge"), popupScreen -> {
                                    Blaze3D.openUri(URI.create("https://www.curseforge.com/minecraft/mc-mods/skycofl/files/all?page=1&pageSize=20"));
                                })
                                .addButton(Component.literal("dismiss"), popupScreen -> popupScreen.onClose())
                                .addMessage(Component.literal(
                                        "This version of the SkyCofl mod is meant for use in Minecraft "+
                                                targetVersion+" and likely won't work on this version."+
                                                "\nYou can find other versions of SkyCofl here:"
                                ))
                                .build()
                );
            }
        }));

        UseBlockCallback.EVENT.register((playerEntity, world, hand, blockHitResult) -> {
            if (world.isClientSide() && world.getBlockEntity(blockHitResult.getBlockPos()) instanceof RandomizableContainerBlockEntity) {
                interactionPosition.recordBlock(toPosition(blockHitResult.getBlockPos()), System.currentTimeMillis());
            }
            return InteractionResult.PASS;
        });

        // Minions are armor stands, not blocks: remember where the clicked one stands.
        UseEntityCallback.EVENT.register((playerEntity, world, hand, entity, hitResult) -> {
            if (world.isClientSide() && entity instanceof ArmorStand) {
                interactionPosition.recordEntity(toPosition(entity.blockPosition()), System.currentTimeMillis());
            }
            return InteractionResult.PASS;
        });
    }

    private static Position toPosition(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * Fabric {@code ClientPlayConnectionEvents.JOIN} hook. Island switches and lobby hops
     * fire it again without a new backend session, so the account tier set by the last
     * loggedIn command is kept; only a closed backend session clears it.
     */
    void onWorldJoin(ClientPacketListener handler, PacketSender sender, Minecraft client) {
        ServerContext detectedServerContext = detectServerContext(null);
        applyServerContext(detectedServerContext);
        lastScoreboardProcessMs = 0L;
        if (detectedServerContext.isSupported()) {
            System.out.println("Connected to " + detectedServerContext.name().toLowerCase(Locale.ROOT));

            // Ensure the SkyCofl tunnel is present in text_Tunnels' config before
            // text_Tunnels loads its server-specific config.
            if (detectedServerContext == ServerContext.SKYBLOCK) {
                ensureTextTunnelsConfig();
            }

            // Delay startup slightly so the join flow can finish before background
            // initialization begins.
            scheduleAutoStartAfterJoin();
        }
        // reset cached data for different island
        resetDescriptions();
        uploadedScoreboard = false;
        EventSubscribers.positions = null;
    }

    /**
     * Called by ScoreboardMixin when scoreboard packets are received.
     * Sets a dirty flag that will be processed on the next tick.
     * This batches multiple rapid updates into a single processing call.
     */
    public static void markScoreboardDirty() {
        scoreboardDirty = true;
    }

    /**
     * Processes scoreboard updates when the dirty flag is set.
     * Called from the tick event to ensure thread safety.
     */
    private static void processScoreboardUpdate() {
        try {
            String[] scores = getScoreboard().toArray(new String[0]);
            ServerContext detectedServerContext = detectServerContext(scores);
            applyServerContext(detectedServerContext);
            if (scores == null || scores.length < 7) 
                return;
            Pair<String,String> newData = getRelevantLinesFromScoreboard(scores);
            
            // Only upload if scoreboard has actually changed
            if (newData.getA().equals(lastScoreboardUploaded.getA()) && 
                newData.getB().equals(lastScoreboardUploaded.getB()) 
                || newData.getA().contains(" (+")) // additive updates are ignored, a second later the correct new value will be shown
                    return;
                    
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper == null || !wrapper.isRunning) {
                if (currentServerContext.isSupported() && instance != null) {
                    instance.autoStart();
                }
            }
            uploadScoreboard();
        } catch (Exception e) {
            System.out.println("Error processing scoreboard update: " + e.getMessage());
        }
    }

    private void autoStart(){
        WSClientWrapper wrapper = CoflCore.Wrapper;
        if ((wrapper != null && wrapper.isRunning) || connectionStartInProgress.get()
                || CoflCore.config == null || !CoflCore.config.autoStart
                || !currentServerContext.isSupported())
            return;
        String currentUsername = Minecraft.getInstance().getUser().getName();
        if (!currentUsername.equals(username)) {
            System.out.println("Account changed before joining server: " + username + " -> " + currentUsername);
            username = currentUsername;
            lastCheckedUsername = currentUsername;
        }
        
        startConnectionAsync(username);
        Thread.startVirtualThread(() -> {
            try {
                Thread.sleep(5000); // wait 5 seconds for the scoreboard to be populated
                WSClientWrapper w = CoflCore.Wrapper;
                if(w == null || !w.isRunning)
                    return;
                uploadScoreboardAndTabList();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        });
    }

    private void scheduleAutoStartAfterJoin() {
        Thread.startVirtualThread(() -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null) {
                return;
            }
            autoStart();
        });
    }

    private static String getStringFromDouble(double seconds, int currentPrecision) {
        return com.coflnet.core.CountdownFormatter.format(seconds, currentPrecision);
    }

    // ===== Hypixel trade window (confirmed via dev Copy Dump) =====
    // 45-slot ContainerScreen, title starts with "You", divider column (index 4)
    // is gray_stained_glass_pane named "⇦ Your stuff".
    public static final int[] TRADE_YOUR_SLOTS  = {0,1,2,3, 9,10,11,12, 18,19,20,21, 27,28,29,30};
    public static final int[] TRADE_THEIR_SLOTS = {5,6,7,8, 14,15,16,17, 23,24,25,26, 32,33,34,35};
    private static final int[] TRADE_DIVIDER_SLOTS = {4,13,22,31,40};

    /**
     * Detects the Hypixel trade window. Multi-signal gate: 45-slot container,
     * title starts with "You", and the center divider column is glass panes.
     */
    @Deprecated
    public static boolean isTradeScreen(ContainerScreen cs) {
        net.minecraft.world.Container container = cs.getMenu().getContainer();
        boolean[] dividerGlassPanes = new boolean[TRADE_DIVIDER_SLOTS.length];
        int dividerIndex = 0;
        for (int slot : TRADE_DIVIDER_SLOTS) {
            ItemStack pane = container.getItem(slot);
            if (pane.isEmpty()) {
                continue;
            }
            String key = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getKey(pane.getItem()).getPath();
            dividerGlassPanes[dividerIndex++] = key.contains("glass_pane");
        }
        return com.coflnet.core.MenuClassifier.isTradeMenu(
                container.getContainerSize(), cs.getTitle().getString(), dividerGlassPanes);
    }

    /**
     * Lightweight trade gate for the overlay swap: 45-slot container whose title
     * starts with "You". Unlike {@link #isTradeScreen}, this does NOT require the
     * divider glass panes (Hypixel sends those a few ticks after the screen opens),
     * so the swap can fire on the very first init instead of lagging.
     */
    @Deprecated
    public static boolean isTradeScreenByTitle(ContainerScreen cs) {
        return com.coflnet.core.MenuClassifier.isTradeTitle(
                cs.getMenu().getContainer().getContainerSize(), cs.getTitle().getString());
    }

    /** Replace only a verified, active raw trade container with the custom overlay. */
    public static void openTradeOverlayIfReady(int packetContainerId) {
        Minecraft client = Minecraft.getInstance();
        if (!(client.gui.screen() instanceof ContainerScreen cs)
                || client.player == null
                || client.player.containerMenu != cs.getMenu()
                || cs.getMenu().containerId != packetContainerId
                || !isTradeScreen(cs)
                || !com.coflnet.config.TradeGuiManager.isEnabled()) {
            return;
        }
        client.gui.setScreen(new com.coflnet.gui.trade.TradeGUI(cs));
    }

    /** Worth basis selectable by the user. */
    public enum WorthBasis { LBIN, MEDIAN, AI_ESTIMATE }

    /**
     * Extracts a PER-ITEM coin worth from the backend tooltip lines.
     * <p>
     * Prefers the selected matching market quote, then falls back to the other
     * market quote or item estimates. Explicit per-item values are used for stacks.
     * Returns null when no usable quote is available.
     */
    @Deprecated
    public static Long parseWorthFromTips(DescriptionHandler.DescModification[] tips, WorthBasis basis) {
        String[] values = tips == null ? null : java.util.Arrays.stream(tips)
                .map(tip -> tip == null ? null : tip.value).toArray(String[]::new);
        return com.coflnet.core.TradeValuation.parseWorthFromTips(values,
                com.coflnet.core.TradeValuation.WorthBasis.valueOf(basis.name()));
    }

    /** The chat line followed by its distinct hover texts, as the backend receives them. */
    private static List<String> chatLinesForBackend(Component message, String messageText) {
        List<String> lines = new ArrayList<>();
        lines.add(messageText);
        String previousHover = null;
        for (Component component : message.getSiblings()) {
            if (component.getStyle().getHoverEvent() instanceof HoverEvent.ShowText hest) {
                String text = hest.value().getString();
                if (text.equals(previousHover))
                    continue; // skip if the text is the same as the previous one, different colored text often has the same hover text
                previousHover = text;
                lines.add(text);
            }
        }
        return lines;
    }

    /**
     * Captures the full trade-partner IGN from Hypixel trade-request chat lines,
     * which carry the un-truncated name (the trade window title shortens it):
     *   "You have sent a trade request to NAME."
     *   "NAME has sent you a trade request. Click here to accept!"
     */
    public static void captureTradePartner(String message) {
        if (message == null) {
            return;
        }
        String plain = ChatFormatting.stripFormatting(message).trim();
        java.util.regex.Matcher sent = java.util.regex.Pattern
                .compile("You have sent a trade request to ([A-Za-z0-9_]{1,16})")
                .matcher(plain);
        if (sent.find()) {
            lastTradePartner = sent.group(1);
            return;
        }
        java.util.regex.Matcher recv = java.util.regex.Pattern
                .compile("([A-Za-z0-9_]{1,16}) has sent you a trade request")
                .matcher(plain);
        if (recv.find()) {
            lastTradePartner = recv.group(1);
        }
    }

    /**
     * If the stack is an offered-coins player head, returns the amount, else null.
     * Hypixel renders the offered amount either in full ("67 coins", "1,234 coins")
     * OR abbreviated with a k/m/b suffix ("200k coins", "1.5m coins") — both must
     * be parsed or coin offers show as 0 value.
     */
    @Deprecated
    public static Long parseCoinStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return com.coflnet.core.TradeValuation.parseCoinOffer(stack.getHoverName().getString());
    }

    /** Parses a coin amount token like "200k", "1.5m", "1,234", "67". */
    @Deprecated
    private static Long parseCoinNumber(String token) {
        return com.coflnet.core.NumberParser.parseCoinNumber(token);
    }

    /**
     * Sums the worth of one trade side. Offered coins count at face value;
     * other items are priced via their backend worth line (× stack count).
     * @return [totalWorth, unpricedItemCount]
     */
    @Deprecated
    public static long[] valuateTradeSide(net.minecraft.world.Container container, int[] slots, WorthBasis basis) {
        java.util.List<Long> offeredValues = new java.util.ArrayList<>();
        for (int slot : slots) {
            if (slot < 0 || slot >= container.getContainerSize()) continue;
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            Long coins = parseCoinStack(stack);
            offeredValues.add(coins != null ? coins
                    : com.coflnet.gui.trade.TradePriceCache.stackWorth(stack, basis));
        }
        var value = com.coflnet.core.TradeValuation.sum(offeredValues);
        return new long[]{value.total(), value.unpriced()};
    }

    /**
     * Step C diagnostic: computes and logs each side's total worth (all bases)
     * plus the net difference. Triggered from the Copy Dump button on a trade
     * screen, so prices have had time to load. No overlay yet.
     */
    private static void logTradeValuation(ContainerScreen cs) {
        net.minecraft.world.Container container = cs.getMenu().getContainer();
        sendChatMessage("§6§l=== Trade Valuation ===");
        for (WorthBasis basis : WorthBasis.values()) {
            long[] you = valuateTradeSide(container, TRADE_YOUR_SLOTS, basis);
            long[] them = valuateTradeSide(container, TRADE_THEIR_SLOTS, basis);
            long net = them[0] - you[0]; // positive => you come out ahead
            String netStr = (net >= 0)
                    ? "§a+" + formatCoins(net) + " (you gain)"
                    : "§c-" + formatCoins(-net) + " (you lose)";
            String label = switch (basis) {
                case LBIN -> "LBIN ";
                case MEDIAN -> "Med  ";
                case AI_ESTIMATE -> "AI   ";
            };
            sendChatMessage("§e" + label + "§7YOU §f" + formatCoins(you[0])
                    + " §7| THEY §f" + formatCoins(them[0])
                    + " §7| NET " + netStr
                    + ((you[1] + them[1] > 0) ? " §8(" + (you[1] + them[1]) + " unpriced)" : ""));
        }
    }

    /**
     * Dev-mode diagnostic: builds a text dump of the currently open container
     * screen (title, container size, and every non-empty slot with index,
     * display name, count, and whether it is a glass pane) and copies it to the
     * system clipboard. Triggered by the "Copy Dump" button shown in container
     * screens while dev mode is on. Reads only; sends no packets.
     */
    private static void copyOpenContainerDumpToClipboard() {
        Minecraft client = Minecraft.getInstance();
        Screen screen = client.gui.screen();
        if (!(screen instanceof ContainerScreen acs)) {
            sendChatMessage("§c[dump] No container screen is open.");
            return;
        }

        net.minecraft.world.Container container = acs.getMenu().getContainer();
        int size = container.getContainerSize();
        boolean trade = isTradeScreen(acs);
        StringBuilder sb = new StringBuilder();
        sb.append("title=\"").append(acs.getTitle().getString()).append("\"\n");
        sb.append("containerSize=").append(size).append("\n");
        sb.append("screenClass=").append(screen.getClass().getName()).append("\n");
        sb.append("isTradeScreen=").append(trade).append("\n");

        int shown = 0;
        for (int i = 0; i < size; i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty() || stack.getItem() == Items.AIR) {
                continue;
            }
            String itemKey = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getKey(stack.getItem()).getPath();
            boolean isPane = itemKey.contains("glass_pane");
            sb.append("slot ").append(i)
                    .append(" x").append(stack.getCount())
                    .append(isPane ? " [PANE]" : "")
                    .append(" \"").append(stack.getHoverName().getString()).append("\"")
                    .append(" (").append(itemKey).append(")")
                    .append("\n");
            // Dev diagnostic: include the computed item id and any backend
            // tooltip (DescModification) lines so we can see the exact worth
            // line wording (median / lowest BIN) the parser must read.
            if (!isPane) {
                String id = getIdFromStack(stack);
                sb.append("    id=").append(id).append("\n");
                DescriptionHandler.DescModification[] tips = getMappedTooltipData(id);
                if (tips == null) {
                    sb.append("    tips=<none>\n");
                } else {
                    for (DescriptionHandler.DescModification t : tips) {
                        sb.append("    tip ").append(t.type)
                                .append("|line=").append(t.line)
                                .append("|value=\"").append(t.value).append("\"\n");
                    }
                }
            }
            shown++;
        }
        sb.append("non-empty slots: ").append(shown).append("\n");

        String dump = sb.toString();
        client.keyboardHandler.setClipboard(dump);
        sendChatMessage("§a[dump] Copied container dump to clipboard §7(" + shown
                + " items, size " + size + (trade ? ", TRADE" : "") + ")");

        // Step C diagnostic: if this is a trade, also log the per-side valuation.
        if (trade) {
            logTradeValuation(acs);
        }
    }

    private void registerDefaultCommands(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
        dispatcher.register(ClientCommands.literal(name)
                .executes(context -> {
                    Minecraft client = Minecraft.getInstance();
                    if (!coflInfoShown) {
                        coflInfoShown = true;
                        sendChatMessage("§6§l=== SkyCofl Mod ===");
                        sendChatMessage("§7Powered by §bsky.coflnet.com §7- real-time AH data,");
                        sendChatMessage("§7price checking, flip finding, and more.");
                        sendChatMessage("§eUse §a/cofl help §efor a list of available commands.");
                        sendChatMessage("§7Commands have §aautocompletion§7 - start typing to see suggestions.");
                        sendChatMessage("§7Hover over suggestions for §amore information§7.");
                    }
                    // Open YACL settings UI if available (scheduled to next tick so chat screen closes first)
                    client.execute(() -> {
                        try {
                            backgroundQueue.submit(() -> CoflSkyCommand.processCommand(new String[]{"get", "json"}, username));
                            client.gui.setScreen(CoflSettingsScreen.create(client.gui.screen()));
                        } catch (Throwable t) {
                            sendChatMessage("§7Install §eYACL §7mod to access the settings GUI with §a/cofl§7.");
                        }
                    });
                    return 1;
                })
                .then(ClientCommands.argument("args", StringArgumentType.greedyString())
                .suggests((context, builder) -> {
                    String remaining = builder.getRemainingLowerCase();
                    if (remaining.startsWith("tradegui ")) {
                        if ("tradegui on".startsWith(remaining)) {
                            builder.suggest("tradegui on", () -> "Enable the trade overlay");
                        }
                        if ("tradegui off".startsWith(remaining)) {
                            builder.suggest("tradegui off", () -> "Disable the trade overlay");
                        }
                        return builder.buildFuture();
                    }
                    if ("tradegui".startsWith(remaining)) {
                        builder.suggest("tradegui", () -> "Toggle the trade overlay: /cofl tradegui <on/off>");
                    }
                    String input = context.getInput();
                    String[] inputArgs = input.split(" ");;
                    String currentWord = inputArgs.length > 0 ? inputArgs[inputArgs.length - 1] : "";

                    // Check if the command is "s" or "set" and suggest specific subcommands
                    if (inputArgs.length == 2 && (input.contains("set ") || input.equals("s "))
                        || inputArgs.length == 3 && (inputArgs[1].equals("s") || inputArgs[1].equals("set"))) {
                        if("sellprotectionenabled".contains(currentWord.toLowerCase()) || currentWord.equals("set"))
                            builder.suggest("set sellProtectionEnabled", new Message() {
                                @Override
                                public String getString() {
                                    return "Enable or disable sell protection (true/false)";
                                }
                            });
                        if("sellprotectionthreshold".contains(currentWord.toLowerCase()) || currentWord.equals("set"))
                            builder.suggest("set sellProtectionThreshold", new Message() {
                                @Override
                                public String getString() {
                                    return "Set max coin amount before sell protection blocks sells (e.g. 1000, 2k, 3m)";
                                }
                            });
                        if("angrycoopprotectionenabled".contains(currentWord.toLowerCase()) || currentWord.equals("set"))
                            builder.suggest("set angryCoopProtectionEnabled", new Message() {
                                @Override
                                public String getString() {
                                    return "Enable or disable angry co-op protection (true/false)";
                                }
                            });
                        for (Settings suggestion : CoflCore.config.knownSettings) {
                            if (suggestion.getSettingKey().toLowerCase().contains(currentWord.toLowerCase()) || currentWord.equals("set") || currentWord.equals("s")) {
                                String settingInfo = suggestion.getSettingInfo();
                                if (settingInfo == null) {
                                    builder.suggest("set " + suggestion.getSettingKey());
                                } else {
                                    builder.suggest("set " + suggestion.getSettingKey(), new Message() {
                                        @Override
                                        public String getString() {
                                            return settingInfo;
                                        }
                                    });
                                }
                            }
                        }
                    } else if(inputArgs.length > 3)
                        return builder.buildFuture();
                    else {
                        // Local-only commands; not in the server-pushed knownCommands map below,
                        // so they must be suggested here rather than via CoflCore.config.knownCommands.
                        if (inputArgs.length == 1 || "perf".startsWith(currentWord.toLowerCase())) {
                            builder.suggest("perf", new Message() {
                                @Override
                                public String getString() {
                                    return "Show dev-mode hook timing/stall diagnostics (/cofl perf reset to clear)";
                                }
                            });
                        }
                        if (inputArgs.length == 1 || "bzorder".startsWith(currentWord.toLowerCase())) {
                            builder.suggest("bzorder", new Message() {
                                @Override
                                public String getString() {
                                    return "Pre-set the bazaar order amount: /cofl bzorder [search] <amount> <item>";
                                }
                            });
                        }
                        if (inputArgs.length == 1 || "sales".startsWith(currentWord.toLowerCase())) {
                            builder.suggest("sales", new Message() {
                                @Override
                                public String getString() {
                                    return "Look up recent sales in game: /cofl sales [item]";
                                }
                            });
                        }
                        if (inputArgs.length == 1 || "ah".startsWith(currentWord.toLowerCase())) {
                            builder.suggest("ah", new Message() {
                                @Override
                                public String getString() {
                                    return "Search active auctions in game: /cofl ah [search]";
                                }
                            });
                        }
                        if (inputArgs.length == 1 || "displays".startsWith(currentWord.toLowerCase())) {
                            builder.suggest("displays", new Message() {
                                @Override
                                public String getString() {
                                    return "Open the info-display layout editor";
                                }
                            });
                        }
                        if (inputArgs.length == 1 || "display".startsWith(currentWord.toLowerCase())) {
                            builder.suggest("display", new Message() {
                                @Override
                                public String getString() {
                                    return "Push/clear info-display content: /cofl display <json>|clear|demo|help";
                                }
                            });
                        }
                        if(CoflCore.config.knownCommands == null)
                        {
                            System.out.println("No known commands loaded yet, cannot suggest");
                            return builder.buildFuture();
                        }
                        for (String suggestion : CoflCore.config.knownCommands.keySet()) {
                            if (suggestion.toLowerCase().startsWith(currentWord.toLowerCase())
                                    || inputArgs.length == 1 // just /cofl should show all
                            ){
                                String messageText = CoflCore.config.knownCommands.get(suggestion);
                                if(messageText == null)
                                    builder.suggest(suggestion);
                                else
                                    builder.suggest(suggestion, new Message() {
                                        @Override
                                        public String getString() {
                                            // Replace line breaks with spaces for single-line display
                                            String[] parts = messageText.split("\n");
                                            return parts.length > 0 ? parts[0] : "";
                                        }
                                    });
                            }
                        }
                    }
                    return builder.buildFuture();
                })
                .executes(context -> {
                    String[] args = context.getArgument("args", String.class).split(" ");
                    
                    // Preserve CoflSkyCore's original bare /cofl dev command, which
                    // switches both the API and ModSocket between local and production.
                    if (args.length == 1 && args[0].equalsIgnoreCase("dev")) {
                        onBackendDisconnected();
                        String usernameSnapshot = username;
                        runConnectionLifecycleTask("toggle developer connection", () -> {
                            if (Config.BaseUrl.contains("localhost")) {
                                CoflCore.getWrapper().stop();
                            }
                            CoflSkyCommand.dev(usernameSnapshot);
                            CoflCore.CommandUri = Config.BaseUrl + "/api/mod/commands";
                        });
                        return 1;
                    }

                    // /cofl dev on|off controls the Copy Dump button in containers.
                    if (args.length >= 1 && args[0].equalsIgnoreCase("dev")) {
                        if (args.length >= 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
                            boolean enabled = args[1].equalsIgnoreCase("on");
                            com.coflnet.config.DevManager.setEnabled(enabled);
                            sendChatMessage("§aDeveloper mode " + (enabled ? "§aenabled" : "§cdisabled")
                                    + "§7. Open any container to " + (enabled ? "see" : "hide") + " the §eCopy Dump §7button."
                                    + (enabled ? " §7Use §e/cofl perf §7to see hook timings and stalls." : ""));
                        } else {
                            boolean current = com.coflnet.config.DevManager.isEnabled();
                            sendChatMessage("§7Developer mode is currently " + (current ? "§aon" : "§coff"));
                            sendChatMessage("§7Usage: §e/cofl dev <on/off>");
                        }
                        return 1;
                    }

                    // /cofl perf [reset]: dev-mode diagnostics - see PerfTracer/PerfStats.
                    if (args.length >= 1 && args[0].equalsIgnoreCase("perf")) {
                        if (args.length >= 2 && args[1].equalsIgnoreCase("reset")) {
                            PerfTracer.stats().reset();
                            sendChatMessage("§aPerf stats reset.");
                            return 1;
                        }
                        String table = PerfTracer.stats().format();
                        if (table.isBlank()) {
                            sendChatMessage("§7No perf samples recorded yet. Enable §e/cofl dev on §7and play for a bit.");
                        } else {
                            sendChatMessage("§6§l=== SkyCofl Perf ===");
                            for (String line : table.split("\n")) {
                                sendChatMessage("§7" + line);
                            }
                        }
                        return 1;
                    }

                    // Toggle the trade overlay (replaces the Hypixel trade window)
                    if (args.length >= 1 && args[0].equalsIgnoreCase("tradegui")) {
                        if (args.length >= 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
                            boolean enabled = args[1].equalsIgnoreCase("on");
                            com.coflnet.config.TradeGuiManager.setEnabled(enabled);
                            sendChatMessage("§aTrade overlay " + (enabled ? "§aenabled" : "§cdisabled")
                                    + "§7. Open a trade to " + (enabled ? "use the SkyCofl trade GUI." : "use the normal Hypixel window."));
                        } else {
                            boolean current = com.coflnet.config.TradeGuiManager.isEnabled();
                            sendChatMessage("§7Trade overlay is currently " + (current ? "§aon" : "§coff"));
                            sendChatMessage("§7Usage: §e/cofl tradegui <on/off>");
                        }
                        return 1;
                    }

                    // Recent sales of an item, with the filters of the website.
                    if (args.length >= 1 && args[0].equalsIgnoreCase("sales")) {
                        String search = context.getArgument("args", String.class).substring("sales".length()).trim();
                        Minecraft.getInstance().execute(() -> RecentSalesOverlay.openCommand(search));
                        return 1;
                    }

                    // Active auctions that match a text such as "hyp sharp 7".
                    if (args.length >= 1 && args[0].equalsIgnoreCase("ah")) {
                        String search = context.getArgument("args", String.class).substring("ah".length()).trim();
                        Minecraft.getInstance().execute(() -> RecentSalesOverlay.openAuctions(search));
                        return 1;
                    }

                    // Opens the permanent HUD info-display layout editor (drag/scroll/arrow keys to position).
                    if (args.length >= 1 && args[0].equalsIgnoreCase("displays")) {
                        Minecraft.getInstance().execute(() -> {
                            Screen current = Minecraft.getInstance().gui.screen();
                            Minecraft.getInstance().gui.setScreen(new com.coflnet.gui.hud.InfoDisplayEditScreen(current));
                        });
                        return 1;
                    }

                    // Local testing command; backend updates arrive through the infoDisplay websocket message.
                    if (args.length >= 1 && args[0].equalsIgnoreCase("display")) {
                        return handleDisplayCommand(args, context.getArgument("args", String.class));
                    }

                    // Handle sell protection commands locally
                    if (args.length >= 2 && args[0].equals("set")) {
                        if (args[1].equals("sellProtectionEnabled")) {
                            if (args.length >= 3) {
                                boolean enabled = args[2].equalsIgnoreCase("true") || args[2].equals("1");
                                com.coflnet.config.SellProtectionManager.setEnabled(enabled);
                                sendChatMessage("§aSell Protection " + (enabled ? "enabled" : "disabled"));
                                return 1;
                            } else {
                                sendChatMessage("§cUsage: /cofl set sellProtectionEnabled <true/false>");
                                return 1;
                            }
                        } else if (args[1].equals("sellProtectionThreshold")) {
                            if (args.length >= 3) {
                                try {
                                    long amount = parseAmountString(args[2]);
                                    com.coflnet.config.SellProtectionManager.setMaxAmount(amount);
                                    sendChatMessage("§aSell Protection max amount set to " + formatCoins(amount) + " coins");
                                    return 1;
                                } catch (NumberFormatException e) {
                                    sendChatMessage("§cInvalid number: " + args[2] + ". Use formats like: 1000, 2k, 3m, 1.5b");
                                    return 1;
                                }
                            } else {
                                sendChatMessage("§cUsage: /cofl set sellProtectionThreshold <amount>");
                                sendChatMessage("§7Examples: 1000, 2k, 3m, 1.5b");
                                return 1;
                            }
                        } else if (args[1].equals("angryCoopProtectionEnabled")) {
                            if (args.length >= 3) {
                                boolean enabled = args[2].equalsIgnoreCase("true") || args[2].equals("1");
                                com.coflnet.config.AngryCoopProtectionManager.setEnabled(enabled);
                                sendChatMessage("§aAngry Co-op Protection " + (enabled ? "enabled" : "disabled"));
                                return 1;
                            } else {
                                sendChatMessage("§cUsage: /cofl set angryCoopProtectionEnabled <true/false>");
                                return 1;
                            }
                        }
                    } else if (args.length >= 1 && args[0].equals("sellprotection")) {
                        if (args.length == 1) {
                            // Show current settings
                            com.coflnet.config.CoflModConfig config = com.coflnet.config.SellProtectionManager.getConfig();
                            sendChatMessage("§6=== Sell Protection Settings ===");
                            sendChatMessage("§7Enabled: " + (config.sellProtectionEnabled ? "§aYes" : "§cNo"));
                            sendChatMessage("§7Max Amount: §6" + formatCoins(config.sellProtectionThreshold) + " coins");
                            sendChatMessage("§7Usage: §e/cofl set sellProtectionEnabled <true/false>");
                            sendChatMessage("§7Usage: §e/cofl set sellProtectionThreshold <amount>");
                            sendChatMessage("§7Examples: §e1000§7, §e2k§7, §e3m§7, §e1.5b");
                            return 1;
                        }
                    } else if (args.length >= 1 && args[0].equals("angrycoop")) {
                        if (args.length == 1) {
                            com.coflnet.config.CoflModConfig config = com.coflnet.config.AngryCoopProtectionManager.getConfig();
                            sendChatMessage("§6=== Angry Co-op Protection Settings ===");
                            sendChatMessage("§7Enabled: " + (config.angryCoopProtectionEnabled ? "§aYes" : "§cNo"));
                            sendChatMessage("§7Usage: §e/cofl set angryCoopProtectionEnabled <true/false>");
                            return 1;
                        }
                    }
                    
                    // Special internal-only commands
                    if (args.length >= 1 && args[0].equalsIgnoreCase("bazaarsearch")) {
                        if (args.length >= 2) {
                            // Join remaining args as the search term
                            String[] part = new String[args.length - 1];
                            System.arraycopy(args, 1, part, 0, part.length);
                            String searchTerm = String.join(" ", part);
                            searchInBazaarSmart(searchTerm);
                            return 1;
                        } else {
                            sendChatMessage("§cUsage: /cofl bazaarsearch <item>");
                            return 1;
                        }
                    }

                    if (args.length >= 1 && args[0].equalsIgnoreCase("bzorder")) {
                        com.coflnet.core.BazaarOrderCommand.Parsed order;
                        try {
                            order = com.coflnet.core.BazaarOrderCommand.parse(java.util.Arrays.copyOfRange(args, 1, args.length));
                        } catch (IllegalArgumentException e) {
                            sendChatMessage("§c" + e.getMessage());
                            return 1;
                        }
                        Minecraft mc = Minecraft.getInstance();
                        if (order.search()) {
                            if (!(mc.gui.screen() instanceof ContainerScreen bzScreen) || !isBazaar(bzScreen)) {
                                sendChatMessage("§cOpen the bazaar first, then run this again");
                                return 1;
                            }
                            armBazaarOrderAmount(order.amount());
                            searchInBazaarSmart(order.itemName());
                        } else if (mc.player != null) {
                            armBazaarOrderAmount(order.amount());
                            mc.player.connection.sendCommand("bz " + order.itemName());
                        }
                        return 1;
                    }

                    if (handlePendingConnectConfirmation(args, username)) {
                        return 1;
                    }

                    if (queueUntrustedConnectConfirmation(args)) {
                        return 1;
                    }

                    // Core stop/start clear socket listeners, so they cannot raise SocketClose.
                    if (args[0].equalsIgnoreCase("stop") || args[0].equalsIgnoreCase("start"))
                        onBackendDisconnected();
                    com.coflnet.core.PurchaseOverlayNotice.forCommand(args).ifPresent(CoflModClient::sendChatMessage);
                    // Pass to CoflSkyCommand for other commands
                    String usernameSnapshot = username;
                    String[] sentArgs = com.coflnet.core.UnreadableSellPrice.attachTo(args, System.currentTimeMillis());
                    backgroundQueue.submit(() -> CoflSkyCommand.processCommand(sentArgs, usernameSnapshot));
                    return 1;
                })));
    }

    /**
     * Handles {@code /cofl display ...}: {@code clear [id]}, {@code demo}, {@code help}, or a raw JSON
     * payload. The JSON case needs the *unsplit* raw string (JSON commonly contains spaces), which is why
     * this takes {@code rawArgs} (the greedy "args" argument before it was split on spaces) rather than
     * relying on the pre-split {@code args} array for anything past the subcommand itself.
     */
    private int handleDisplayCommand(String[] args, String rawArgs) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("clear")) {
            if (args.length >= 3) {
                try {
                    int id = Integer.parseInt(args[2]);
                    com.coflnet.gui.hud.InfoDisplayManager.clear(id);
                    sendChatMessage("§aCleared info display #" + id);
                } catch (NumberFormatException e) {
                    sendChatMessage("§cUsage: /cofl display clear [id]");
                }
            } else {
                com.coflnet.gui.hud.InfoDisplayManager.clearAll();
                sendChatMessage("§aCleared all info displays");
            }
            return 1;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("demo")) {
            com.coflnet.gui.hud.InfoDisplayManager.demo();
            sendChatMessage("§aFilled all 3 info displays with demo content. Use §e/cofl displays §ato position them.");
            return 1;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("help")) {
            sendDisplayHelp();
            return 1;
        }

        String json = rawArgs.length() > args[0].length() ? rawArgs.substring(args[0].length()).trim() : "";
        if (json.isEmpty()) {
            sendChatMessage("§cUsage: /cofl display <json> | clear [id] | demo | help");
            return 1;
        }
        try {
            com.coflnet.core.InfoDisplayPayload payload = com.coflnet.core.InfoDisplayPayloadParser.parse(json);
            com.coflnet.gui.hud.InfoDisplayManager.apply(payload);
        } catch (com.coflnet.core.InfoDisplayPayloadParser.ParseException e) {
            sendChatMessage("§c[display] " + e.getMessage());
        }
        return 1;
    }

    private void sendDisplayHelp() {
        sendChatMessage("§6=== /cofl display(s) ===");
        sendChatMessage("§7/cofl displays §f- open the layout editor (drag/scroll/arrow keys to position)");
        sendChatMessage("§7/cofl display <json> §f- push content to a display");
        sendChatMessage("§7/cofl display clear [id] §f- clear one display, or all if id omitted");
        sendChatMessage("§7/cofl display demo §f- fill all 3 with sample content");
        sendChatMessage("§7JSON shape: {\"id\":1-3,\"title\":\"...\",\"lines\":[\"...\" or "
                + "{\"text\":\"...\",\"hover\":\"...\",\"onClick\":\"...\"}],\"ttl\":seconds,\"clear\":true|false}");
    }

    private void handleGetHoveredItem(Minecraft client) {
         uploadItem(client.player.getInventory().getItem(client.player.getInventory().getSelectedSlot()));
    }

    public static void uploadItem(ItemStack hoveredStack) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || hoveredStack == null) return;

        // Snapshot the item's NBT (Minecraft state) here on the calling (render) thread;
        // only the actual network send is deferred to the background queue.
        RawCommand data = new RawCommand("hotkey", gson.toJson("upload_item" + getContextToAppend(hoveredStack)));
        backgroundQueue.submit(() -> {
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper != null) wrapper.SendMessage(data);
        });
    }

    private static String getContextToAppend(ItemStack hoveredStack) {
        String toAppend = "";
        Minecraft client = Minecraft.getInstance();
        if (client.player == null)
            return "";

        NonNullList<ItemStack> mockList = NonNullList.create();
        mockList.add(hoveredStack);
        return "|" + inventoryToNBT(mockList);
    }

    // Latest tab-list header/footer text (plain, newlines kept), appended to every tab-list upload.
    private static volatile String lastTabHeader = null;
    private static volatile String lastTabFooter = null;
    private static final com.coflnet.core.TabFooterUploadGate tabFooterGate = new com.coflnet.core.TabFooterUploadGate(2000);
    private static com.coflnet.core.CookieWarningPolicy.Level lastCookieLevel = com.coflnet.core.CookieWarningPolicy.Level.UNKNOWN;

    /** Called from the end of ClientPacketListener.handleTabListCustomisation (client thread). */
    public static void onTabListCustomisation(String headerPlain, String footerPlain) {
        lastTabHeader = headerPlain;
        lastTabFooter = footerPlain;
        try {
            var buff = com.coflnet.core.CookieBuffParser.parse(footerPlain);
            var level = com.coflnet.core.CookieWarningPolicy.classify(buff);
            if (level != com.coflnet.core.CookieWarningPolicy.Level.UNKNOWN) {
                // Compared against the last known state so leaving/entering the hub does not repeat a warning.
                if (com.coflnet.core.CookieWarningPolicy.shouldWarn(lastCookieLevel, level)) {
                    var remaining = buff.map(com.coflnet.core.CookieBuffParser.CookieBuff::remaining)
                            .orElse(java.time.Duration.ZERO);
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player != null) {
                        mc.player.sendSystemMessage(Component.literal(
                                com.coflnet.core.CookieWarningPolicy.message(level, remaining)));
                    }
                }
                lastCookieLevel = level;
            }
            if (tabFooterGate.shouldUpload(footerPlain, System.currentTimeMillis())) {
                uploadTabList();
            }
        } catch (Exception e) {
            System.out.println("[tabList] header/footer handling failed: " + e);
        }
    }

    private static void uploadTabList() {
        // Reading the network handler's player list is Minecraft state - snapshot it here
        // on the calling (render) thread, then only defer the network send.
        List<String> entries = CoflModClient.getTabList();
        if (lastTabHeader != null) entries.add("\u00a7header:" + lastTabHeader);
        if (lastTabFooter != null) entries.add("\u00a7footer:" + lastTabFooter);
        Command<String[]> data = new Command<>(CommandType.uploadTab, entries.toArray(new String[0]));
        backgroundQueue.submit(() -> {
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper != null && wrapper.isRunning) wrapper.SendMessage(data);
        });
    }

    private static void uploadScoreboard() {
        // Reading the scoreboard is Minecraft state - snapshot it here on the calling
        // (render) thread, then only defer the network send.
        String[] scores = CoflModClient.getScoreboard().toArray(new String[0]);
        lastScoreboardUploaded = getRelevantLinesFromScoreboard(scores);
        Command<String[]> data = new Command<>(CommandType.uploadScoreboard, scores);
        backgroundQueue.submit(() -> {
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper != null && wrapper.isRunning) wrapper.SendMessage(data);
        });
    }

    /**
     * Public method to upload both scoreboard and tab list.
     * Called by EventSubscribers when the backend signals it's ready (OnLoggedIn event).
     */
    public static void uploadScoreboardAndTabList() {
        runOnClientThread(() -> {
            uploadScoreboard();
            uploadTabList();
        });
    }

    /** Resolves a sound name sent by the backend; unknown names play the bell. */
    public static SoundEvent findByName(String backendName) {
        String name = com.coflnet.core.BackendSounds.soundEventField(backendName);
        SoundEvent result = SoundEvents.NOTE_BLOCK_BELL.value();

        for (Field f : SoundEvents.class.getDeclaredFields()) {
            if (f.getName().equalsIgnoreCase(name)) {
                try {
                    try {
                        result = (SoundEvent) f.get(SoundEvent.class);
                    } catch (ClassCastException e) {
                        result = (SoundEvent) ((Holder.Reference) f.get(Holder.Reference.class)).value();
                    }
                } catch (IllegalAccessException e) {
                    System.out.println("SoundEvent inaccessible. This shouldn't happen");
                }
                break;
            }
        }
        return result;
    }

    public static NonNullList<ItemStack> inventoryToItemStacks(Inventory inventory) {
        NonNullList<ItemStack> itemStacks = NonNullList.create();

        for (int i = 0; i < inventory.getContainerSize(); i++) {
            itemStacks.add(inventory.getItem(i));
        }

        return itemStacks;
    }

    public static String inventoryToNBT(Inventory inventory) {
        return inventoryToNBT(inventoryToItemStacks(inventory));
    }

    public static String[] getItemIdsFromInventory(Inventory inventory) {
        return getItemIdsFromInventory(inventoryToItemStacks(inventory));
    }

    public static String inventoryToNBT(NonNullList<ItemStack> itemStacks) {
        CompoundTag nbtCompound = new CompoundTag();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Player player = Minecraft.getInstance().player;

        try {
            nbtCompound = writeNbt(nbtCompound, itemStacks, player.registryAccess());
            NbtIo.writeCompressed(nbtCompound, baos);
            return Base64.getEncoder().encodeToString(baos.toByteArray());

        } catch (IOException e) {
            e.printStackTrace();
        }
        return "";
    }

    public static CompoundTag writeNbt(CompoundTag nbt, NonNullList<ItemStack> stacks, HolderLookup.Provider registries) {
        ListTag nbtList = new ListTag();

        for(int i = 0; i < stacks.size(); ++i) {
            ItemStack itemStack = (ItemStack)stacks.get(i);
            if (!itemStack.isEmpty()) {
                CompoundTag nbtCompound = new CompoundTag();
                nbtCompound.putByte("Slot", (byte)i);
                nbtList.add((Tag)ItemStack.CODEC.encode(itemStack, registries.createSerializationContext(NbtOps.INSTANCE), nbtCompound).getOrThrow());
            } else {
                // If the stack is empty, we can still add an empty CompoundTag to keep the slot index and give the backend an easier time figuring out the structure
                CompoundTag nbtCompound = new CompoundTag();
                nbtList.add(nbtCompound);
            }
        }

        if (!nbtList.isEmpty()) {
            nbt.put("i", nbtList);
        }

        return nbt;
    }

    public static String[] getItemIdsFromInventory(NonNullList<ItemStack> itemStacks) {
        ArrayList<String> res = new ArrayList<>();

        for (int i = 0; i < itemStacks.size(); i++) {
            ItemStack stack = itemStacks.get(i);
            if (stack.getItem() != Items.AIR) {
                String id = getIdFromStack(stack);
                knownIds.put(id, Boolean.TRUE);
                res.add(id);
            } else
                res.add("EMPTY_SLOT_" + i); // Add a placeholder for empty slots
        }

        return res.toArray(String[]::new);
    }

    public static String getUuidFromStack(ItemStack stack) {
        // O(1) direct component access instead of O(n) iteration + toString + contains
        var customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null || customData.isEmpty()) return null;
        CompoundTag tag = customData.copyTag();
        // Fast path: string uuid (most common case, no serialization needed)
        String uuid = tag.getString("uuid").orElse(null);
        if (uuid != null) return uuid;
        // Slow path: complex uuid type (object/list) — use NBT directly, not Gson+SNBT
        Tag uuidTag = tag.get("uuid");
        if (uuidTag == null) return null;
        return uuidTag.toString();
    }

    public static String getIdFromStack(ItemStack stack) {
        String itemName = stack.getCustomName() == null ? stack.getItem().getName(stack).getString() : stack.getCustomName().getString();
        if(itemName.contains("BUY") || itemName.contains("SELL"))
        {
            // bazaar order, separate by price per unit as well
            for (Component line : stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).lines()) {
                if(line.getString().contains("Price per unit"))
                {
                    return itemName + line.getString();
                }
            }
        }
        String uuid = getUuidFromStack(stack);
        if (uuid != null)
            return uuid;
        // If "id" is not present, use the item's name
        return itemName + ";" + stack.getCount();
    }

    /** Use the same UUID alias fallback everywhere descriptions are consumed. */
    public static DescriptionHandler.DescModification[] getMappedTooltipData(String stackId) {
        String lookupId = uuidToOriginalUuid.getOrDefault(stackId, stackId);
        DescriptionHandler.DescModification[] tooltips = DescriptionHandler.getTooltipData(lookupId);
        if (tooltips == null && !lookupId.equals(stackId)) {
            tooltips = DescriptionHandler.getTooltipData(stackId);
        }
        return tooltips;
    }

    public void loadDescriptionsForInv(AbstractContainerScreen screen) {
        if (screen == null || Minecraft.getInstance().player == null
                || !isDescriptionContext()) return;
        String title = screen.getTitle().getString();
        if (com.coflnet.core.MenuClassifier.isBazaarOrders(title)) {
            if (com.coflnet.core.MenuClassifier.shouldLoadDescriptionsOnOpen(title,
                    screen instanceof ContainerScreen chest && chest.getMenu().getContainer().isEmpty()))
                onChestContentChanged(screen);
            return;
        }
        if (!shouldTriggerDescriptionLoad(screen)) return;
        // Hypixel sends slot contents after the open packet: an all-empty chest part is deferred to
        // the debouncer (one upload after the quiet period, empty or filled) instead of uploaded now.
        var slots = screen.getMenu().slots;
        boolean[] slotEmpty = new boolean[slots.size()];
        for (int i = 0; i < slotEmpty.length; i++) slotEmpty[i] = slots.get(i).getItem().isEmpty();
        boolean playerInv = screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen;
        boolean trade = com.coflnet.core.MenuClassifier.isTradeTitle(slots.size() - 36, title);
        if (com.coflnet.core.ChestOpenPolicy.shouldUploadOnOpen(slotEmpty, playerInv, trade))
            refreshOpenDescriptions(screen);
        else
            onChestContentChanged(screen);
    }

    /** Full content packets can populate any container after its screen has already opened. */
    public static void refreshDescriptionContainer(int containerId) {
        var screen = descriptionScreen(Minecraft.getInstance().gui.screen());
        if (screen != null && screen.getMenu().containerId == containerId
                && !com.coflnet.core.MenuClassifier.isTradeTitle(screen.getMenu().slots.size() - 36,
                        screen.getTitle().getString()))
            instance.onChestContentChanged(screen);
    }

    private static AbstractContainerScreen<?> descriptionScreen(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof AbstractContainerScreen<?> container ? container
                : screen instanceof com.coflnet.gui.BinGUI bin ? bin.getBacking()
                : screen instanceof com.coflnet.gui.trade.TradeGUI trade ? trade.getBacking()
                : screen instanceof com.coflnet.gui.trade.CoinInputGUI coins ? coins.getBacking() : null;
    }

    private static void refreshOpenDescriptions(AbstractContainerScreen<?> screen) {
        var current = descriptionScreen(Minecraft.getInstance().gui.screen());
        if (Minecraft.getInstance().player != null && current != null
                && current.getMenu() == screen.getMenu() && isDescriptionContext())
            loadDescriptionsForMenu(screen.getTitle().getString(), screen.getMenu());
    }

    // Goal progress: a confirming chat line or a changed main inventory re-uploads the inventory so
    // the backend moves the tracked goal on without the player having to open a screen.
    private static final com.coflnet.core.GoalProgressTrigger goalTrigger = new com.coflnet.core.GoalProgressTrigger();
    private static final int GOAL_INFO_DISPLAY_ID = 3;

    /** Login is the core's ready event, including reconnects; the old goal HUD may be empty. */
    public static void refreshGoalAfterLogin() {
        runOnClientThread(() -> goalTrigger.forceRefresh(System.currentTimeMillis()));
    }

    public static void onBackendDisconnected() {
        // The tier belongs to the backend session; the next loggedIn sets it again.
        com.coflnet.config.TradeGuiManager.clearAccountTier();
        runOnClientThread(() -> {
            goalTrigger.reset();
            com.coflnet.core.ExpectedCommandState.clear();
            resetDescriptions();
            com.coflnet.gui.hud.InfoDisplayManager.clearAll();
        });
    }

    /** True while the backend holds a non-empty, non-expired goal step on the HUD display. */
    private static boolean isGoalTracked() {
        var snapshot = com.coflnet.gui.hud.InfoDisplayManager.snapshot(GOAL_INFO_DISPLAY_ID);
        return snapshot != null && !snapshot.lines.isEmpty();
    }

    private static void onPossibleGoalProgressMessage(String messageText) {
        if (!com.coflnet.core.GoalProgressTrigger.isProgressMessage(messageText) || !isGoalTracked())
            return;
        long now = System.currentTimeMillis();
        goalTrigger.openWatch(now);
        goalTrigger.forceRefresh(now);
    }

    private static long mainInventoryFingerprint(LocalPlayer player) {
        int size = com.coflnet.core.GoalProgressTrigger.MAIN_INVENTORY_SLOTS;
        String[] keys = new String[size];
        int[] counts = new int[size];
        Inventory inventory = player.getInventory();
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty())
                continue;
            String uuid = getUuidFromStack(stack);
            keys[i] = uuid != null ? uuid : stack.getItem().getDescriptionId() + "|"
                    + (stack.getCustomName() == null ? "" : stack.getCustomName().getString());
            counts[i] = stack.getCount();
        }
        return com.coflnet.core.GoalProgressTrigger.fingerprint(keys, counts);
    }

    /** Client tick; inventory work stays idle without a goal or a forced login refresh. */
    private static void goalProgressTick(Minecraft client) {
        // Login may arrive before the player inventory is ready. Retain the pending refresh.
        if (client.player == null) return;
        if (!isGoalTracked() && !goalTrigger.hasForcedRefresh()) {
            goalTrigger.reset();
            return;
        }
        long now = System.currentTimeMillis();
        var open = descriptionScreen(client.gui.screen());
        Object watchedMenu = open != null ? open.getMenu()
                : goalTrigger.isWatching(now) ? com.coflnet.core.GoalProgressTrigger.NO_SCREEN : null;
        if (watchedMenu != null) {
            if (goalTrigger.shouldCheckFingerprint(now)
                    && goalTrigger.observeInventory(watchedMenu, mainInventoryFingerprint(client.player)))
                goalTrigger.trigger(now);
        } else {
            goalTrigger.menuClosed();
        }
        if (!isDescriptionContext())
            return;
        if (open != null && com.coflnet.core.MenuClassifier.isBazaarOrders(open.getTitle().getString())) {
            // Keep forced goal refreshes pending until the order snapshot has settled too.
            if (!com.coflnet.core.MenuClassifier.shouldLoadDescriptionsOnOpen(open.getTitle().getString(),
                    open instanceof ContainerScreen chest && chest.getMenu().getContainer().isEmpty())
                    || (chestChangeScreen != null && chestChangeScreen.getMenu() == open.getMenu()
                            && chestChangeDebouncer.isPending()))
                return;
        }
        if (!goalTrigger.pollDue(now))
            return;
        boolean forceRefresh = goalTrigger.consumeForcedRefresh();
        if (forceRefresh) {
            invalidateDescriptionRequest(); // login/chat is news even if inventory is unchanged
            com.coflnet.gui.trade.TradePriceCache.requestCurrentTrade(client.player.containerMenu.containerId);
        }
        if (open != null) {
            loadDescriptionsForItems(open.getTitle().getString(), open.getMenu().getItems(), forceRefresh,
                    menuHeldSlot(open.getMenu()));
        } else {
            // Same title and slot layout as the player's own inventory screen (InventoryScreen).
            // Description application rejects this result if another menu opens while it loads.
            loadDescriptionsForItems(Component.translatable("container.crafting").getString(),
                    client.player.inventoryMenu.getItems(), forceRefresh, menuHeldSlot(client.player.inventoryMenu));
        }
    }

    private static final com.coflnet.core.StatsAutoClose statsAutoClose = new com.coflnet.core.StatsAutoClose();

    /** The backend asked for /stats; the Stats & Equipment menu it opens is closed again after its upload. */
    public static void armStatsAutoClose() { statsAutoClose.arm(System.currentTimeMillis()); }

    /** Client thread only. Closes the backend-requested stats menu 500 ms after it opened. */
    private static void statsAutoCloseTick(Minecraft client) {
        if (client.player == null) return;
        long now = System.currentTimeMillis();
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            statsAutoClose.onNoScreen();
            return;
        }
        statsAutoClose.onContainerScreen(screen.getTitle().getString(), now);
        if (statsAutoClose.shouldClose(now)) client.player.closeContainer();
    }

    /** True when the player is in a SkyBlock-like context (menu item in hotbar slot 9). Call on the client thread. */
    private static boolean isDescriptionContext() {
        String menuSlot = Minecraft.getInstance().player.getInventory().getItem(8).getComponents().toString();
        return menuSlot.contains("minecraft:custom_data=>{id:\"SKYBLOCK_MENU\"}")
                || menuSlot.contains("Scaffolding") || menuSlot.contains("Quiver")
                || menuSlot.contains("Your Score Summary"); // dungeon completion
    }

    // Chest content changes (e.g. a new item put into the create-auction listing slot of the already
    // open menu): bursts of slot packets are coalesced, then descriptions are reloaded.
    private static final com.coflnet.core.ChestChangeDebouncer chestChangeDebouncer =
            new com.coflnet.core.ChestChangeDebouncer(150, 600);
    private static volatile AbstractContainerScreen<?> chestChangeScreen;

    /**
     * Called on the client thread when a chest slot of the open menu changed. Only marks the change;
     * waiting and the (network) request run on a virtual thread, never on the render thread.
     */
    public void onChestContentChanged(AbstractContainerScreen<?> screen) {
        if (screen == null || Minecraft.getInstance().player == null || !isDescriptionContext())
            return;
        if (chestChangeScreen == null || chestChangeScreen.getMenu() != screen.getMenu())
            chestChangeDebouncer.reset();
        chestChangeScreen = screen;
        if (!chestChangeDebouncer.markChanged(System.currentTimeMillis()))
            return;
        Thread.ofVirtual().name("CoflSky-ChestChange").start(() -> {
            try {
                long wait;
                while ((wait = chestChangeDebouncer.poll(System.currentTimeMillis())) > 0)
                    Thread.sleep(wait);
                if (wait < 0)
                    return;
                Minecraft.getInstance().execute(() -> {
                    AbstractContainerScreen<?> target = chestChangeScreen;
                    if (target != null) refreshOpenDescriptions(target);
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                System.out.println("[chestChange] reload failed: " + e);
            }
        });
    }

    private static boolean shouldTriggerDescriptionLoad(AbstractContainerScreen screen) {
        String title = screen.getTitle().getString();
        String menuKey = title + "#" + System.identityHashCode(screen.getMenu());
        long now = System.currentTimeMillis();
        Long previous = lastDescriptionLoadRequestByMenu.put(menuKey, now);
        if (previous != null && (now - previous) < DESCRIPTION_LOAD_TRIGGER_DEBOUNCE_MS) {
            return false;
        }
        return true;
    }

    /**
     * A description response was applied: record which menu and item name each highlighted item id
     * belongs to (so a highlight cannot follow an identical id into another menu), then invalidate
     * the per-slot caches. Must run on the client thread.
     */
    public static void onDescriptionsApplied(String title) {
        try {
            if (Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen
                    && screen.getTitle().getString().equals(title)) {
                for (var slot : screen.getMenu().slots) {
                    ItemStack stack = slot.getItem();
                    if (stack.isEmpty()) continue;
                    String id = getIdFromStack(stack);
                    var tooltips = getMappedTooltipData(id);
                    if (tooltips == null) continue;
                    for (var tooltip : tooltips) {
                        if ("HIGHLIGHT".equals(tooltip.type)) {
                            com.coflnet.core.HighlightRegistry.confirm(highlightKey(stack, title, tooltip));
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("[highlight] recording failed: " + e);
        }
        descriptionsVersion.incrementAndGet();
    }

    /** Identity of a highlight; bazaar orders also carry their first lore line. */
    public static com.coflnet.core.HighlightRegistry.Key highlightKey(ItemStack stack, String title,
                                                                      DescriptionHandler.DescModification highlight) {
        var lore = stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).lines();
        String firstLine = MenuClassifier.isBazaarOrders(title) && !lore.isEmpty() ? lore.get(0).getString() : "";
        return new com.coflnet.core.HighlightRegistry.Key(getIdFromStack(stack), title,
                stack.getHoverName().getString(), firstLine, highlight.line < 0);
    }

    /** Force a fresh upload while preserving other storage destinations waiting to be sent. */
    public static void invalidateDescriptionRequest() {
        descriptionQueue.invalidateDeduplication();
    }

    /** Fence requests captured in an earlier world/account session. Call on the client thread. */
    public static void resetDescriptions() {
        descriptionQueue.reset();
        com.coflnet.gui.trade.TradePriceCache.clear();
        com.coflnet.core.DescriptionState.reset();
        knownIds.clear();
        lastDescriptionLoadRequestByMenu.clear();
        chestChangeScreen = null;
        chestChangeDebouncer.reset();
        descriptionsVersion.incrementAndGet();
    }

    /** A confirmed lore upload invalidates cached descriptions for the next inventory refresh. */
    public static void invalidateLoreDescriptions() {
        com.coflnet.core.DescriptionState.reset();
        knownIds.clear();
        descriptionQueue.reserveResponse();
        descriptionsVersion.incrementAndGet();
    }

    public static long reserveDescriptionResponse() { return descriptionQueue.reserveResponse(); }

    public static boolean isDescriptionResponseCurrent(long sequence) { return descriptionQueue.isCurrent(sequence); }

    /** Capture live inventory data on the client thread before queuing network work. */
    public static DescriptionRequest captureDescriptionRequest(String title, NonNullList<ItemStack> items, Integer heldSlot) {
        return new DescriptionRequest(title, getItemIdsFromInventory(items), inventoryToNBT(items),
                Minecraft.getInstance().getUser().getName(), interactionPosition.current(),
                MenuClassifier.profileTab(title, CoflModClient::getTabList)).withHeldSlot(heldSlot);
    }

    /** Index of the selected hotbar slot in the menu's slot list (menu.getItems() order), or null. */
    public static Integer menuHeldSlot(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        var player = Minecraft.getInstance().player;
        if (player == null || menu == null) return null;
        var inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        return com.coflnet.core.HeldSlot.inMenu(menu.slots.size(), i -> {
            var slot = menu.slots.get(i);
            return slot.container == inventory && slot.getContainerSlot() == selected;
        });
    }

    /** Held index for a list in Inventory order (hotbar first), as uploaded for the "Inventory" request. */
    public static Integer inventoryOrderHeldSlot() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : com.coflnet.core.HeldSlot.inInventoryOrder(player.getInventory().getSelectedSlot());
    }

    /** Upload every destination, but display a response only in the menu that requested it. */
    public static void loadDescriptionsForMenu(String title, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        loadDescriptionsForItems(title, menu.getItems(), false, menuHeldSlot(menu));
    }

    /** Items in Inventory order (hotbar first), as for the backend-requested "Inventory" upload. */
    public static void loadDescriptionsForInventoryOrder(String title, NonNullList<ItemStack> items) {
        loadDescriptionsForItems(title, items, false, inventoryOrderHeldSlot());
    }

    private static void loadDescriptionsForItems(String title, NonNullList<ItemStack> items, boolean forceGoalRefresh,
                                                 Integer heldSlot) {
        var client = Minecraft.getInstance();
        var player = client.player;
        var screen = client.gui.screen();
        var backing = descriptionScreen(screen);
        var menu = backing == null ? null : backing.getMenu();
        boolean ownsDisplay = backing != null ? backing.getTitle().getString().equals(title) : screen == null;
        var captured = captureDescriptionRequest(title, items, heldSlot);
        statsAutoClose.noteUploaded(title);
        var request = forceGoalRefresh ? captured.withGoalRefresh() : captured;
        descriptionQueue.submit(request, response -> {
            var current = descriptionScreen(client.gui.screen());
            var currentMenu = current == null ? null : current.getMenu();
            if (!ownsDisplay || client.player != player || currentMenu != menu
                    || (menu == null && client.gui.screen() != screen)) return false;
            com.coflnet.core.DescriptionState.apply(request, response);
            onDescriptionsApplied(title);
            return true;
        }, () -> client.execute(() -> {
            if (client.player == player) knownIds.clear();
        }));
    }

    /**
     * The contents of a storage container are uploaded once when it opens, but the player can still
     * move items in or out afterwards (e.g. putting a weapon into a backpack). Those slot changes are
     * not re-uploaded for storage menus, so the stored view would be stale. When such a container is
     * closed, re-read its final contents and dispatch again. Minions also need this if closed before
     * the debounced storage refresh runs. {@link #loadDescriptionsForItems} dedups
     * by inventory and upload context, so this is a no-op when nothing changed since the last upload.
     * Must run before {@code interactionPosition} is cleared so island-chest positions are still included.
     */
    public static void resendStorageOnClose(Object screen) {
        if (!(screen instanceof AbstractContainerScreen<?> hs))
            return;
        String title = hs.getTitle().getString();
        if (!MenuClassifier.shouldUploadOnClose(title, () -> isMinionMenu(hs)))
            return;
        loadDescriptionsForMenu(title, hs.getMenu());
    }

    public static boolean isMinionMenu(AbstractContainerScreen<?> screen) {
        var slots = screen.getMenu().slots;
        int chestSlots = slots.size() - com.coflnet.core.ChestChangeDebouncer.PLAYER_INVENTORY_SLOTS;
        return MenuClassifier.isMinionMenu(chestSlots, index -> {
            var stack = slots.get(index).getItem();
            return stack.isEmpty() ? null : stack.getHoverName().getString();
        }, index -> {
            var custom = slots.get(index).getItem().get(DataComponents.CUSTOM_DATA);
            if (custom == null) return null;
            var root = custom.copyTag();
            return root.getCompound("ExtraAttributes").orElse(root).getString("id").orElse(null);
        });
    }

    /**
     * Containers whose full contents the backend persists as storage. Mirrors the server-side
     * allow-list in SkyUserState's {@code StorageListener.IsNotStorage} so we only resend real
     * storage (backpacks, ender chests, island chests, furniture, hunting menus) on close.
     */
    @Deprecated
    public static boolean isStorageChest(String title) {
        return com.coflnet.core.MenuClassifier.isStorageChest(title);
    }

    private static List<String> getScoreboard() {
        ObjectArrayList<String> scoreboardAsText = new ObjectArrayList<>();
        if (Minecraft.getInstance() == null || Minecraft.getInstance().level == null) {
            System.out.println("Minecraft or world is null, cannot get scoreboard.");
            return scoreboardAsText;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            System.out.println("Player is null, cannot get scoreboard.");
            return scoreboardAsText;
        }

        Scoreboard scoreboard = Minecraft.getInstance().level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.BY_ID.apply(1));

        for (ScoreHolder scoreHolder : scoreboard.getTrackedPlayers()) {
            if (scoreboard.getPlayerScoreInfo(scoreHolder, objective) == null)
                continue;
            net.minecraft.world.scores.PlayerTeam team = scoreboard.getPlayersTeam(scoreHolder.getScoreboardName());

            if (team != null) {
                String strLine = team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString();

                if (!strLine.trim().isEmpty()) {
                    String formatted = ChatFormatting.stripFormatting(strLine);
                    scoreboardAsText.add(formatted);
                }
            }
        }

        if (objective != null) {
            scoreboardAsText.add(objective.getFormattedDisplayName().getString());
            Collections.reverse(scoreboardAsText);
        }
        return scoreboardAsText;
    }

    private static List<String> getTabList() {
        List<String> tabList = new ArrayList<>();
        if (Minecraft.getInstance() == null || Minecraft.getInstance().level == null) {
            System.out.println("Minecraft or world is null, cannot get tab list.");
            return tabList;
        }

        Minecraft client = Minecraft.getInstance();
        ClientPacketListener networkHandler = client.getConnection();

        if (networkHandler != null) {
            for (PlayerInfo playerListEntry : networkHandler.getOnlinePlayers()) {
                if (playerListEntry != null) {
                    // Get the display name (the text shown in the tab list)
                    if (playerListEntry.getTabListDisplayName() != null) {
                        String displayName = playerListEntry.getTabListDisplayName().getString();
                        tabList.add(displayName);
                    } else {
                        String playerName = playerListEntry.getProfile().name();
                        tabList.add(playerName);
                    }
                }
            }
        }
        return tabList;
    }

    public static boolean isBINAuction(ContainerScreen gcs) {
        return (BinGUI.isAuctionInit(gcs) || BinGUI.isAuctionConfirming(gcs));
    }

    public static boolean isOwnAuction(ContainerScreen gcs) {
        ItemStack stack = gcs.getMenu().getContainer().getItem(31);
        return (BinGUI.isAuctionInit(gcs) && (stack.getItem() == Items.STAINED_GLASS_PANE.gray() || stack.getItem() == Items.GOLD_BLOCK));
    }

    /**
     * Determines if the given screen is the bazaar.
     * @param gcs instance of {@link ContainerScreen}
     * @return {@code true} if the screen is the bazaar, otherwise {@code false}
     */
    public static boolean isBazaar(ContainerScreen gcs) {
        String title = gcs.getTitle().getString();
        return title.contains("Bazaar") && gcs.getMenu().getContainer().getContainerSize() == 9 * 6;
    }

    /**
     * Automatically searches for an item in the bazaar.
     * This function clicks on the "Search" item, fills in the search content, and closes the sign.
     * 
     * Usage examples:
     * - searchInBazaar("Iron Ingot") - searches for iron ingots
     * - searchInBazaar("Enchanted Diamond") - searches for enchanted diamonds
     * 
     * The function will:
     * 1. Verify the player is currently on the bazaar
     * 2. Find the search item in the GUI (typically a name tag or paper)
     * 3. Click on the search item to open the sign editor
     * 4. Fill in the search term automatically 
     * 5. Close the sign to execute the search
     * 
     * @param searchTerm the item name to search for
     */
    public static void searchInBazaar(String searchTerm) {
        Minecraft client = Minecraft.getInstance();
        if (!(client.gui.screen() instanceof ContainerScreen gcs)) {
            System.out.println("Current screen is not a container screen");
            return;
        }

        if (!isBazaar(gcs)) {
            System.out.println("Current screen is not the bazaar");
            return;
        }

        // Find the "Search" item in the bazaar GUI
        int searchSlot = findSearchSlotInBazaar(gcs);
        if (searchSlot == -1) {
            System.out.println("Could not find Search item in bazaar");
            return;
        }

        System.out.println("Found Search item at slot: " + searchSlot + ", searching for: " + searchTerm);

        // Store the search term for the sign editing
        pendingBazaarSearch = searchTerm;

        // Click on the search item
        clickSlotInContainer(gcs, searchSlot);
    }

    /**
     * Enhanced bazaar search that also handles item name cleaning.
     * @param rawItemName the raw item name that may need cleaning
     */
    public static void searchInBazaarSmart(String rawItemName) {
        // Clean the item name (remove formatting codes, etc.)
        String cleanedName = cleanItemNameForSearch(rawItemName);
        searchInBazaar(cleanedName);
    }

    /**
     * Cleans an item name for bazaar search by removing Minecraft formatting codes and other artifacts.
     * @param rawName the raw item name
     * @return cleaned item name suitable for bazaar search
     */
    private static String cleanItemNameForSearch(String rawName) {
        if (rawName == null) return "";
        
        // Remove Minecraft formatting codes (§ followed by any character)
        String cleaned = rawName.replaceAll("§.", "");
        
        // Remove common prefixes/suffixes that might interfere with search
        cleaned = cleaned.replaceAll("\\[.*?\\]", ""); // Remove brackets
        cleaned = cleaned.replaceAll("\\(.*?\\)", ""); // Remove parentheses
        
        // Trim whitespace
        cleaned = cleaned.trim();
        
        return cleaned;
    }

    /**
     * Finds the slot containing the "Search" item in the bazaar.
     * @param gcs the bazaar container screen
     * @return the slot index of the search item, or -1 if not found
     */
    private static int findSearchSlotInBazaar(ContainerScreen gcs) {
        for (int i = 0; i < gcs.getMenu().getContainer().getContainerSize(); i++) {
            ItemStack stack = gcs.getMenu().getContainer().getItem(i);
            
            // Skip empty slots
            if (stack.isEmpty()) {
                continue;
            }
            
            // Check for common search item types
            if (stack.getItem() == Items.NAME_TAG || 
                stack.getItem() == Items.PAPER || 
                stack.getItem() == Items.WRITABLE_BOOK ||
                stack.getItem() == Items.COMPASS) {
                
                // Check if the item has a custom name containing "Search"
                if (stack.getCustomName() != null) {
                    String customName = stack.getCustomName().getString().toLowerCase();
                    if (customName.contains("search")) {
                        return i;
                    }
                }
                
                // Check lore for search functionality
                if (stack.get(DataComponents.LORE) != null) {
                    for (Component line : stack.get(DataComponents.LORE).lines()) {
                        String loreText = line.getString().toLowerCase();
                        if (loreText.contains("search") || loreText.contains("find") || loreText.contains("look for")) {
                            return i;
                        }
                    }
                }
            }
        }
        
        // Fallback: look for any item with "search" in the name or lore
        for (int i = 0; i < gcs.getMenu().getContainer().getContainerSize(); i++) {
            ItemStack stack = gcs.getMenu().getContainer().getItem(i);
            
            if (stack.isEmpty()) continue;
            
            if (stack.getCustomName() != null) {
                String customName = stack.getCustomName().getString().toLowerCase();
                if (customName.contains("search")) {
                    return i;
                }
            }
            
            if (stack.get(DataComponents.LORE) != null) {
                for (Component line : stack.get(DataComponents.LORE).lines()) {
                    String loreText = line.getString().toLowerCase();
                    if (loreText.contains("search") && (loreText.contains("click") || loreText.contains("use"))) {
                        return i;
                    }
                }
            }
        }
        
        return -1;
    }

    /**
     * Clicks a slot in a container screen.
     * @param gcs the container screen
     * @param slotId the slot index to click
     */
    private static void clickSlotInContainer(ContainerScreen gcs, int slotId) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;

        client.gameMode.handleContainerInput(
                gcs.getMenu().containerId,
                slotId,
                0,
                ContainerInput.PICKUP,
                player
        );
    }

    /** Arms the bazaar "Custom Amount" sign (4th line "to order") for 60 s without auto-clicking. */
    private static void armBazaarOrderAmount(long amount) {
        pendingSignFill = "{\"line\":\"to order\",\"value\":\"" + amount + "\"}";
        pendingSignFillExpiresAt = System.currentTimeMillis() + 60_000L;
        suppressSignRender = false;
    }

    /**
     * Arms a click-triggered sign fill and, when the open container has exactly one "Custom Amount"
     * button, clicks it to open the sign immediately (which then auto-fills + submits via
     * {@link com.coflnet.mixin.ClientPlayerEntityMixin} {@code handleSignFill}). With zero or several
     * candidates it only arms the fill and lets the player open the sign themselves, so we never
     * auto-open the wrong slot.
     *
     * @param payload the JSON sign-fill payload (see {@link #pendingSignFill})
     */
    public static void armSignFillAndOpen(String payload) {
        pendingSignFill = payload;
        pendingSignFillExpiresAt = 0;
        suppressSignRender = false;

        Minecraft client = Minecraft.getInstance();
        if (!(client.gui.screen() instanceof ContainerScreen gcs)) {
            return; // no container open; the fill stays armed for the next sign the player opens
        }

        String name = null;
        int slot = -1;
        try {
            JsonObject obj = JsonParser.parseString(payload).getAsJsonObject();
            if (obj.has("name") && !obj.get("name").isJsonNull()) name = obj.get("name").getAsString();
            if (obj.has("slot") && !obj.get("slot").isJsonNull()) slot = obj.get("slot").getAsInt();
        } catch (Exception e) {
            // malformed payload: fall back to the single-button heuristic below
        }

        int target = findCustomAmountSlot(gcs, name, slot);
        if (target != -1) {
            // We know exactly which sign is about to open, so suppress its render to avoid the flash.
            suppressSignRender = true;
            clickSlotInContainer(gcs, target);
        }
    }

    /**
     * Picks the "Custom Amount" button to open for a click-armed fill. Prefers the explicit gui
     * {@code slot} sent by the server (validated to match {@code name} when a name is given), then a
     * button whose item name contains {@code name}, and finally falls back to the single-unambiguous
     * heuristic. Returns -1 when nothing safe can be chosen, so a click never opens the wrong sign.
     */
    private static int findCustomAmountSlot(ContainerScreen gcs, String name, int slot) {
        int size = gcs.getMenu().getContainer().getContainerSize();
        String wanted = name == null ? null : name.toLowerCase();

        // 1. explicit slot, if in range and (no name given or the slot's item matches the name)
        if (slot >= 0 && slot < size) {
            ItemStack stack = gcs.getMenu().getContainer().getItem(slot);
            if (!stack.isEmpty() && stack.getCustomName() != null
                    && (wanted == null || wanted.isEmpty()
                        || stack.getCustomName().getString().toLowerCase().contains(wanted))) {
                return slot;
            }
        }

        // 2. first button whose name contains the wanted name
        if (wanted != null && !wanted.isEmpty()) {
            for (int i = 0; i < size; i++) {
                ItemStack stack = gcs.getMenu().getContainer().getItem(i);
                if (stack.isEmpty() || stack.getCustomName() == null) continue;
                if (stack.getCustomName().getString().toLowerCase().contains(wanted)) return i;
            }
        }

        // 3. fall back to the single unambiguous "Custom Amount" button
        return findSingleCustomAmountSlot(gcs);
    }

    /**
     * Finds the single "Custom Amount" button slot, or -1 if there is not exactly one (zero or
     * ambiguous), so a click never opens the wrong sign.
     */
    private static int findSingleCustomAmountSlot(ContainerScreen gcs) {
        int found = -1;
        int size = gcs.getMenu().getContainer().getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = gcs.getMenu().getContainer().getItem(i);
            if (stack.isEmpty() || stack.getCustomName() == null) {
                continue;
            }
            String name = stack.getCustomName().getString().toLowerCase();
            if (name.contains("custom") && name.contains("amount")) {
                if (found != -1) {
                    return -1; // more than one -> ambiguous, don't auto-open
                }
                found = i;
            }
        }
        return found;
    }

    private boolean checkVersionCompability() {
        try {
            String v = net.minecraft.SharedConstants.getCurrentVersion().id();
            return com.coflnet.core.TargetVersion.accepts(v, targetVersion);
        } catch (NoSuchMethodError e){
            return false;
        }
    }

    @Deprecated
    private static Pair<String, String> getRelevantLinesFromScoreboard(String[] scores){
        com.coflnet.core.ScoreboardParser.Values values =
                com.coflnet.core.ScoreboardParser.getRelevantLines(scores);
        return new Pair<>(values.left(), values.right());
    }

    public static String findPriceSuggestion(){
        for (DescriptionHandler.DescModification descMod : getExtraSlotDescMod()) {
            if (descMod.type.compareTo("SUGGEST") == 0) return descMod.value;
        }

        return "";
    }

    public static DescriptionHandler.DescModification[] getExtraSlotDescMod(){
        return com.coflnet.core.DescriptionState.panel();
    }

    public static void setHotKeys(HotkeyRegister[] keys) {
        additionalKeyBindings.clear();
        keybindingsToHotkeys.clear();
        for (int i = 0; i < keys.length; i++) {
            int keyIndex = getKeyIndex(keys[i].DefaultKey.toUpperCase());

            HotkeyRegister hotkey = keys[i];
            KeyMapping keyBinding = new KeyMapping(hotkey.Name, keyIndex, SKYCOFL_UNCHANGEABLE_CATEGORY);
            additionalKeyBindings.add(keyBinding);
            keybindingsToHotkeys.put(keyBinding, hotkey);
            System.out.println("Registered Key: " + hotkey.Name + " with key " + hotkey.DefaultKey.toUpperCase() + " (" +keyIndex+")");
            //KeyMappingHelper.registerKeyMapping(additionalKeyBindings.get(i));
        }
    }

    public static int getKeyIndex(String name){
        String keyName = name.toLowerCase(Locale.ROOT).replace("_", ".")
                .replace("kp.", "keypad.").replace(".super", ".win");
        try {
            return InputConstants.getKey("key.keyboard." + keyName).getValue();
        } catch (IllegalArgumentException e) {
            return InputConstants.UNKNOWN.getValue();
        }
    }

    /**
     * Adds sell protection warnings to item tooltips
     */
    private static void addSellProtectionTooltip(ItemStack stack, List<Component> lines) {
        try {
            // Check if sell protection is enabled
            if (!com.coflnet.config.SellProtectionManager.isEnabled()) {
                return;
            }

            // Check if we're in a screen with "➜" in title
            Minecraft client = Minecraft.getInstance();
            if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
                String screenTitle = screen.getTitle().getString();
                if (!screenTitle.contains("➜")) {
                    return;
                }
            } else {
                return;
            }

            String itemName = "";
            if (stack.getCustomName() != null) {
                itemName = stack.getCustomName().getString();
            } else {
                itemName = stack.getItem().getName(stack).getString();
            }

            // Get threshold for comparison
            long threshold = com.coflnet.config.SellProtectionManager.getMaxAmount();
            String formattedThreshold = formatCoins(threshold);

            // Extract coin amount and only show warning if over threshold
            long sellAmount = 0;
            boolean shouldShowWarning = false;

            if (itemName.contains("Sell Instantly")) {
                sellAmount = com.coflnet.utils.SellAmountParser.extractSellInstantlyAmountFromTooltip(lines);
                // Only show warning if we successfully parsed an amount and it's over threshold
                // Don't show warning for the default protection amount (Long.MAX_VALUE)
                shouldShowWarning = sellAmount > threshold && sellAmount != com.coflnet.utils.SellAmountParser.getDefaultProtectionAmount();
                
                if (shouldShowWarning) {
                    lines.add(Component.literal(""));
                    lines.add(Component.literal("§c⚠ §lSell Protection §c⚠"));
                    lines.add(Component.literal("§7Left clicks blocked if > §6" + formattedThreshold + " coins"));
                    lines.add(Component.literal("§bHold Ctrl§7 to override."));
                    lines.add(Component.literal("§8/cofl set sellProtectionThreshold <amount>"));
                }
            } else if (itemName.contains("Sell Sacks Now") || itemName.contains("Sell Inventory Now")) {
                sellAmount = com.coflnet.utils.SellAmountParser.extractInventorySackAmountFromTooltip(lines);
                // Only show warning if we successfully parsed an amount and it's over threshold
                // Don't show warning for the default protection amount (Long.MAX_VALUE)
                shouldShowWarning = sellAmount > threshold && sellAmount != com.coflnet.utils.SellAmountParser.getDefaultProtectionAmount();
                
                if (shouldShowWarning) {
                    lines.add(Component.literal(""));
                    lines.add(Component.literal("§c⚠ §lSell Protection §c⚠"));
                    lines.add(Component.literal("§7All clicks blocked if > §6" + formattedThreshold + " coins"));
                    lines.add(Component.literal("§bHold Ctrl§7 to override."));
                    lines.add(Component.literal("§8/cofl set sellProtectionThreshold <amount>"));
                }
            }
        } catch (Exception e) {
            System.out.println("[CoflModClient] addSellProtectionTooltip failed: " + e.getMessage());
        }
    }

    /**
     * Parses amount strings with k/m/b suffixes (e.g., "2k", "3m", "1.5b")
     * @param amountStr the string to parse (e.g., "1000", "2k", "3m", "1.5b")
     * @return the parsed amount as a long
     * @throws NumberFormatException if the string cannot be parsed
     */
    @Deprecated
    private static long parseAmountString(String amountStr) throws NumberFormatException {
        return com.coflnet.core.NumberParser.parseAmount(amountStr);
    }

    @Deprecated
    private static String formatCoins(long coins) {
        return com.coflnet.core.CoinFormatter.format(coins);
    }

    private static void sendChatMessage(String message) {
        displayModMessage(Component.literal(message));
    }

    private static void sendChatComponent(Component message) {
        displayModMessage(message);
    }

    /**
     * Displays a mod-originated message in the chat HUD.
     * When text_Tunnels is installed the message is routed through
     * ClientReceiveMessageEvents.ALLOW_GAME so text_Tunnels records its gui-tick
     * in the matching tunnel's time set, enabling per-tunnel filtering.
     */
    public static void displayModMessage(Component message) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        client.execute(() -> {
            if (!isTextTunnelsInstalled()) {
                client.gui.chatListener().handleSystemMessage(message, false);
                return;
            }
            Component prefixed = prefixCompatMessage(message);
            // Manually fire ALLOW_GAME so text_Tunnels can record this message's
            // gui-tick in the matching tunnel set. Return value is ignored because
            // our own messages must always be displayed.
            ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(prefixed, false);
            client.gui.chatListener().handleSystemMessage(prefixed, false);
        });
    }

    static Component prefixCompatMessage(Component message) {
        if (message == null || !isTextTunnelsInstalled()) {
            return message;
        }

        String plainMessage = message.getString();
        if (plainMessage.startsWith(TEXT_TUNNELS_MESSAGE_PREFIX)) {
            return message;
        }

        return Component.empty()
            .append(Component.literal(TEXT_TUNNELS_MESSAGE_PREFIX)
                .withStyle(style -> style.withFont(new FontDescription.Resource(TEXT_TUNNELS_MESSAGE_FONT))))
            .append(message);
    }

    public static boolean isTextTunnelsInstalled() {
        return FabricLoader.getInstance().isModLoaded("text_tunnels");
    }

    /**
    /**
     * Ensures a SkyCofl tunnel entry exists in text_Tunnels' config JSON for all
     * known Hypixel server IPs (mc.hypixel.net, hypixel.net, alpha.hypixel.net).
     * Runs synchronously so the config is written before text_Tunnels loads its
     * server-specific configuration on join.
     * <p>
     * Silently skips if text_Tunnels is not installed or the entry already exists.
     * On completion it triggers a live config-reload via reflection so the change
     * takes effect without restarting.
     */
    private static void ensureTextTunnelsConfig() {
        if (!isTextTunnelsInstalled()) return;
        try {
            Path configFile = FabricLoader.getInstance().getConfigDir().resolve("textTunnels.json");
            JsonObject root;
            if (Files.exists(configFile)) {
                root = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
            } else {
                root = new JsonObject();
            }
            if (!root.has("serversConfigs")) {
                root.add("serversConfigs", new JsonArray());
            }
            JsonArray serversConfigs = root.getAsJsonArray("serversConfigs");
            boolean modified = false;
            for (String ip : new String[]{"mc.hypixel.net", "hypixel.net", "alpha.hypixel.net"}) {
                modified |= ensureServerHasSkyCoflTunnel(serversConfigs, ip);
            }
            if (modified) {
                Files.writeString(configFile, new GsonBuilder().setPrettyPrinting().create().toJson(root));
                System.out.println("[CoflMod] Added SkyCofl tunnel to text_Tunnels config");
                triggerTextTunnelsConfigReload();
            }
        } catch (Exception e) {
            System.out.println("[CoflMod] Failed to update text_Tunnels config: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static boolean ensureServerHasSkyCoflTunnel(JsonArray serversConfigs, String ip) {
        JsonObject serverEntry = null;
        for (JsonElement el : serversConfigs) {
            if (el.isJsonObject()) {
                JsonObject obj = el.getAsJsonObject();
                if (obj.has("ip") && ip.equals(obj.get("ip").getAsString())) {
                    serverEntry = obj;
                    break;
                }
            }
        }
        if (serverEntry == null) {
            serverEntry = new JsonObject();
            serverEntry.addProperty("name", "Hypixel");
            serverEntry.addProperty("ip", ip);
            serverEntry.addProperty("enabled", true);
            serverEntry.add("tunnelConfigs", new JsonArray());
            serversConfigs.add(serverEntry);
        }
        JsonArray tunnelConfigs = serverEntry.has("tunnelConfigs")
                ? serverEntry.getAsJsonArray("tunnelConfigs")
                : new JsonArray();
        String expectedReceivePrefix = java.util.regex.Pattern.quote(TEXT_TUNNELS_MESSAGE_PREFIX);
        for (JsonElement el : tunnelConfigs) {
            if (el.isJsonObject() && "SkyCofl".equals(
                    el.getAsJsonObject().has("name")
                            ? el.getAsJsonObject().get("name").getAsString() : null)) {
                JsonObject existing = el.getAsJsonObject();
                boolean modified = false;
                if (!existing.has("receivePrefix") || !expectedReceivePrefix.equals(existing.get("receivePrefix").getAsString())) {
                    existing.addProperty("receivePrefix", expectedReceivePrefix);
                    modified = true;
                }
                if (!existing.has("sendPrefix") || !"/cofl chat ".equals(existing.get("sendPrefix").getAsString())) {
                    existing.addProperty("sendPrefix", "/cofl chat ");
                    modified = true;
                }
                if (!existing.has("enabled") || !existing.get("enabled").getAsBoolean()) {
                    existing.addProperty("enabled", true);
                    modified = true;
                }
                return modified;
            }
        }
        JsonObject tunnel = new JsonObject();
        tunnel.addProperty("enabled", true);
        tunnel.addProperty("name", "SkyCofl");
        // Regex that matches messages prefixed with our invisible marker.
        tunnel.addProperty("receivePrefix", expectedReceivePrefix);
        // Marker: ChatScreenMixin intercepts this prefix before it reaches the network
        tunnel.addProperty("sendPrefix", "/cofl chat ");
        tunnelConfigs.add(tunnel);
        serverEntry.add("tunnelConfigs", tunnelConfigs);
        return true;
    }

    /**
     * Best-effort: triggers a live reload of text_Tunnels' config by calling its
     * ConfigManager.init() + Text_tunnels.configUpdated() via reflection.
     * Logs a warning if the reflection fails (e.g. API has changed).
     */
    private static void triggerTextTunnelsConfigReload() {
        try {
            Class<?> configManager = Class.forName("org.olim.text_tunnels.config.ConfigManager");
            // Call ConfigManager.init() which internally calls HANDLER.load()
            configManager.getDeclaredMethod("init").invoke(null);
            Class<?> textTunnels = Class.forName("org.olim.text_tunnels.Text_tunnels");
            textTunnels.getDeclaredMethod("configUpdated").invoke(null);
        } catch (Exception e) {
            System.out.println("[CoflMod] Failed to trigger text_Tunnels config reload (API may have changed): " + e.getMessage());
        }
    }

    private static boolean handlePendingConnectConfirmation(String[] args, String username) {
        if (args.length == 0 || !args[0].equalsIgnoreCase("confirmconnect")) {
            return false;
        }

        if (args.length != 2) {
            sendChatMessage("§cUsage: /cofl confirmconnect <token>");
            return true;
        }

        if (pendingUntrustedConnectArgs == null || pendingUntrustedConnectToken == null) {
            sendChatMessage("§cNo pending untrusted connection to confirm.");
            return true;
        }

        if (isPendingUntrustedConnectExpired()) {
            clearPendingUntrustedConnect();
            sendChatMessage("§cThe untrusted connection confirmation expired. Run /cofl connect again if you still want to continue.");
            return true;
        }

        if (!pendingUntrustedConnectToken.equals(args[1])) {
            sendChatMessage("§cInvalid confirmation token. Run /cofl connect again to get a new confirmation button.");
            return true;
        }

        String[] confirmedArgs = pendingUntrustedConnectArgs;
        String confirmedDestination = decodeConnectDestination(confirmedArgs[1]);
        String confirmedHost = extractConnectHost(confirmedDestination);
        clearPendingUntrustedConnect();
        sendChatMessage("§eConfirmed untrusted connection to §c" + getDisplayedConnectTarget(confirmedDestination, confirmedHost) + "§e.");
        backgroundQueue.submit(() -> CoflSkyCommand.processCommand(confirmedArgs, username));
        return true;
    }

    private static boolean queueUntrustedConnectConfirmation(String[] args) {
        if (args.length != 2 || !args[0].equalsIgnoreCase("connect")) {
            return false;
        }

        String destination = decodeConnectDestination(args[1]);
        String host = extractConnectHost(destination);
        if (isTrustedConnectHost(host)) {
            clearPendingUntrustedConnect();
            return false;
        }

        String confirmationToken = generateConnectConfirmationToken();
        pendingUntrustedConnectToken = confirmationToken;
        pendingUntrustedConnectArgs = Arrays.copyOf(args, args.length);
        pendingUntrustedConnectExpiresAtMs = System.currentTimeMillis() + UNTRUSTED_CONNECT_CONFIRMATION_TIMEOUT_MS;

        String displayedTarget = getDisplayedConnectTarget(destination, host);
        sendChatMessage("§c⚠ Warning: §e" + displayedTarget + " §cis not a §bcoflnet.com §cserver.");
        sendChatMessage("§cThat server can reuse your authentication against the main SkyCofl instance.");
        sendChatMessage("§cYou can lose all CoflCoins and get banned, only continue if you trust this server.");
        sendChatMessage("§eThe connection was blocked. Click the confirmation button below within 30 seconds if you want to continue.");
        sendChatComponent(Component.literal("[Confirm untrusted connection]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.RED)
                        .withBold(true)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand("/cofl confirmconnect " + confirmationToken))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(
                                "Connect to " + displayedTarget + " anyway\n"
                                        + "This confirmation expires in 30 seconds.")))));
        return true;
    }

    private static String generateConnectConfirmationToken() {
        byte[] tokenBytes = new byte[24];
        connectConfirmationRandom.nextBytes(tokenBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    }

    private static boolean isPendingUntrustedConnectExpired() {
        return pendingUntrustedConnectExpiresAtMs > 0L
                && System.currentTimeMillis() > pendingUntrustedConnectExpiresAtMs;
    }

    private static void clearPendingUntrustedConnect() {
        pendingUntrustedConnectToken = null;
        pendingUntrustedConnectArgs = null;
        pendingUntrustedConnectExpiresAtMs = 0L;
    }

    private static String getDisplayedConnectTarget(String destination, String host) {
        if (host != null) {
            return host;
        }
        if (destination == null || destination.isBlank()) {
            return "unknown target";
        }
        return destination;
    }

    private static String decodeConnectDestination(String rawDestination) {
        if (rawDestination == null) {
            return null;
        }

        String trimmedDestination = rawDestination.trim();
        if (trimmedDestination.isEmpty() || trimmedDestination.contains("://")) {
            return trimmedDestination;
        }

        try {
            return new String(Base64.getDecoder().decode(trimmedDestination), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) {
            return trimmedDestination;
        }
    }

    @Deprecated
    private static String extractConnectHost(String destination) {
        return com.coflnet.core.ConnectHostValidator.extractHost(destination);
    }

    @Deprecated
    private static boolean isTrustedConnectHost(String host) {
        return com.coflnet.core.ConnectHostValidator.isTrusted(host);
    }

    @Deprecated
    private static String normalizeConnectHost(String value) {
        return com.coflnet.core.ConnectHostValidator.normalize(value);
    }

    private static void applyServerContext(ServerContext serverContext) {
        if (serverContext == null) {
            return;
        }
        currentServerContext = serverContext;
        Config.ServerContext = serverContext.requestValue;
    }

    private static ServerContext detectServerContext(String[] scores) {
        if (containsHypixelScoreboard(scores)) {
            return ServerContext.SKYBLOCK;
        }
        return detectServerContextFromConnection();
    }

    private static ServerContext detectServerContextFromConnection() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getCurrentServer() == null || client.getCurrentServer().ip == null) {
            return ServerContext.UNKNOWN;
        }
        String serverIp = client.getCurrentServer().ip.toLowerCase(Locale.ROOT);
        if (serverIp.contains("hypixel.net")) {
            return ServerContext.SKYBLOCK;
        }
        return ServerContext.UNKNOWN;
    }

    @Deprecated
    private static boolean containsHypixelScoreboard(String[] scores) {
        return com.coflnet.core.ScoreboardParser.containsHypixelFooter(scores);
    }

    private static void runOnClientThread(Runnable action) {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(action);
        }
    }

    private static void runConnectionLifecycleTask(String actionName, Runnable action) {
        connectionLifecycleExecutor.execute(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                System.out.println("Failed to " + actionName + ": " + t.getMessage());
                t.printStackTrace();
            }
        });
    }

    private static void startConnectionAsync(String currentUsername) {
        String usernameSnapshot = currentUsername;
        if (!connectionStartInProgress.compareAndSet(false, true)) {
            return;
        }
        runConnectionLifecycleTask("start CoflCore connection", () -> {
            try {
                CoflSkyCommand.start(usernameSnapshot);
            } finally {
                connectionStartInProgress.set(false);
            }
        });
    }

    private static void stopConnectionAsync() {
        runConnectionLifecycleTask("stop CoflCore connection", () -> {
            WSClientWrapper currentWrapper = CoflCore.Wrapper;
            if (currentWrapper != null) {
                currentWrapper.stop();
            }
            // A manual stop may not always raise SocketClose; never leave stale displays behind.
            onBackendDisconnected();
        });
    }

    /**
     * Check if the Minecraft account has changed and update SkyCoflCore connection if needed.
     * This handles runtime account switches from other mods.
     * Can only be called in the main menu (not while connected to a server).
     */
    private void checkAndHandleAccountSwitch() {
        String currentUsername = Minecraft.getInstance().getUser().getName();
        
        // Check if username has changed
        if (!currentUsername.equals(lastCheckedUsername) && !lastCheckedUsername.isEmpty()) {
            onBackendDisconnected();
            System.out.println("Detected account switch from " + lastCheckedUsername + " to " + currentUsername);
            
            // If CoflCore is running, we need to restart it with the new username
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper != null && wrapper.isRunning) {
                System.out.println("Restarting CoflCore connection for new account: " + currentUsername);
                username = currentUsername;
                startConnectionAsync(username);
            } else {
                // Just update the username for next time
                username = currentUsername;
            }
        }
        
        // Update last checked username
        lastCheckedUsername = currentUsername;
    }

    public static void cacheMods() {
        ModListData modListData = new ModListData();
        for (net.fabricmc.loader.api.ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String modName = mod.getMetadata().getName();
            String modId = mod.getMetadata().getId();
            if (modName.startsWith("Fabric ") || modId.startsWith("fabric")) {
                continue;
            }
            modListData.addModname(modName);
            modListData.addFilename(modName);
            modListData.addFilename(modId);
        }
        RawCommand data = new RawCommand("foundMods", new Gson().toJson(modListData));
        backgroundQueue.submit(() -> {
            WSClientWrapper wrapper = CoflCore.Wrapper;
            if (wrapper != null) wrapper.SendMessage(data);
        });
    }
}
