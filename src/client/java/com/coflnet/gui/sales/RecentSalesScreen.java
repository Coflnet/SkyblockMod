package com.coflnet.gui.sales;

import com.coflnet.config.TradeGuiManager;
import com.coflnet.core.BazaarHistoryClient;
import com.coflnet.core.RecentSales;
import com.coflnet.gui.RenderUtils;
import com.coflnet.gui.cofl.CoflColConfig;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** The recent auctions of the website's item page, with its item search and filters. */
public final class RecentSalesScreen extends Screen {
    private static final int CARD = 0xFF2D333C, PRIMARY = 0xFF375A7F, PRIMARY_HOVER = 0xFF2F4D6C;
    private static final int GOLD = 0xFFFFCC55, MUTED = 0xFF99AABD, ERROR = 0xFFFF8888;
    private static final int PAD = 6, CARD_HEIGHT = 41, FILTER_HEIGHT = 30, ROW = 12, MAX_ROWS = 9;

    private record Suggestion(String label, Runnable pick) { }

    private final Screen parent;
    private final AbstractContainerMenu menu;
    private final DateTimeFormatter date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault());
    private ItemStack stack = ItemStack.EMPTY;
    private RecentSales.Item item;
    private RecentSales.Type type = RecentSales.Type.SOLD;

    // Filter name to the text in its input; only valid values are sent.
    private final Map<String, String> filters = new LinkedHashMap<>();
    private final Map<String, EditBox> filterBoxes = new LinkedHashMap<>();
    private List<RecentSales.Filter> available = List.of();
    private Map<String, String> requested = Map.of();

    private final List<RecentSales.Sale> sales = new ArrayList<>();
    private List<RecentSales.Item> results = List.of();
    private Component error;
    private int revision, searchRevision, page;
    private boolean loading, complete;
    private long reloadAt, searchAt;

    private EditBox searchBox, addBox;
    private String searchText, addText = "", focusFilter;
    private int left, top, right, bottom, cardsLeft, contentTop, contentBottom;
    private int scroll, filterScroll, suggestionScroll;

    RecentSalesScreen(RecentSales.Item item, ItemStack stack, String search) {
        super(message("title"));
        parent = minecraft.gui.screen();
        menu = minecraft.player == null ? null : minecraft.player.containerMenu;
        searchText = search;
        if (item != null) show(item, stack);
        else if (!search.isBlank()) searchAt = 1;
    }

    private static Component message(String key, Object... arguments) {
        return Component.translatable("screen.coflmod.sales." + key, arguments);
    }

    private void show(RecentSales.Item shown, ItemStack icon) {
        item = shown;
        stack = icon;
        searchText = shown.name();
        searchAt = 0;
        searchRevision++;
        results = List.of();
        filters.clear();
        filters.putAll(shown.filters());
        available = List.of();
        filterScroll = 0;
        load(true);
        RecentSales.filters(shown.tag()).whenComplete((options, failure) -> minecraft.execute(() -> {
            if (item != shown || options == null) return;
            available = options;
            filters.keySet().removeIf(name -> filter(name) == null);
            if (!values().equals(requested)) load(true);
            refresh();
        }));
    }

    private RecentSales.Filter filter(String name) {
        for (var filter : available) if (filter.name().equals(name)) return filter;
        return null;
    }

    private String value(String name) {
        var filter = filter(name);
        String text = filters.get(name);
        return filter == null ? text : filter.value(text, ZoneId.systemDefault());
    }

    private Map<String, String> values() {
        var values = new LinkedHashMap<String, String>();
        for (String name : filters.keySet()) {
            String value = value(name);
            if (value != null) values.put(name, value);
        }
        return values;
    }

    private void load(boolean reset) {
        if (item == null) return;
        if (reset) {
            sales.clear();
            page = 0;
            scroll = 0;
            complete = false;
            reloadAt = 0;
            requested = values();
        }
        int request = ++revision;
        loading = true;
        error = null;
        RecentSales.load(item.tag(), requested, type, page).whenComplete((loaded, failure) -> minecraft.execute(() -> {
            if (request != revision) return;
            loading = false;
            if (failure != null) {
                String reason = BazaarHistoryClient.reason(failure);
                error = reason == null ? message("error") : Component.literal(reason);
                return;
            }
            // A new sale moves the older ones back, so a page can repeat the end of the previous one.
            for (var sale : loaded) if (sales.stream().noneMatch(known -> known.uuid().equals(sale.uuid()))) sales.add(sale);
            complete = loaded.size() < RecentSales.PAGE_SIZE;
            page++;
        }));
    }

    private static int maxPages() { return RecentSales.maxPages(TradeGuiManager.getAccountTier()); }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        if (reloadAt != 0 && now >= reloadAt) {
            reloadAt = 0;
            if (!values().equals(requested)) load(true);
        }
        if (searchAt != 0 && now >= searchAt) search();
        boolean atEnd = scroll >= maxScroll() - CARD_HEIGHT;
        if (item != null && !loading && error == null && !complete && page < maxPages() && atEnd) load(false);
    }

    private void search() {
        searchAt = 0;
        int request = ++searchRevision;
        RecentSales.search(searchText.trim()).whenComplete((found, failure) -> minecraft.execute(() -> {
            if (request != searchRevision) return;
            results = found == null ? List.of() : found;
            suggestionScroll = 0;
            if (item == null) error = failure != null ? message("error") : found.isEmpty() ? message("no_item") : null;
        }));
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(width - 12, 480), panelHeight = Math.min(height - 12, 300);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        top = (height - panelHeight) / 2;
        bottom = top + panelHeight;
        contentTop = top + PAD + 22;
        contentBottom = bottom - PAD - 20;
        cardsLeft = left + PAD + Math.clamp(panelWidth / 3, 100, 150) + PAD;

        int x = right - PAD;
        for (var choice : List.of(RecentSales.Type.ALL, RecentSales.Type.EXPIRED, RecentSales.Type.SOLD)) {
            var label = message(choice.name().toLowerCase(Locale.ROOT));
            int buttonWidth = font.width(label) + 10;
            x -= buttonWidth;
            addRenderableWidget(new FlatButton(x, top + PAD, buttonWidth, 16, label, () -> type == choice, () -> {
                type = choice;
                load(true);
            }));
            x -= 2;
        }
        searchBox = box(left + PAD + 18, top + PAD, x - left - PAD * 2 - 18, searchText, message("search"), text -> {
            searchText = text;
            searchAt = text.isBlank() ? 0 : System.currentTimeMillis() + 300;
            searchRevision++;
            results = List.of();
        });

        int filterWidth = cardsLeft - left - PAD * 2;
        addBox = box(left + PAD, contentTop, filterWidth, addText, message("add_filter"), text -> {
            addText = text;
            suggestionScroll = 0;
        });
        addBox.setEditable(!available.isEmpty());
        filterBoxes.clear();
        int visible = visibleFilters(), index = 0;
        filterScroll = Math.clamp(filterScroll, 0, Math.max(0, filters.size() - visible));
        for (String name : filters.keySet()) {
            int row = index++ - filterScroll;
            if (row < 0 || row >= visible) continue;
            int y = contentTop + 20 + row * FILTER_HEIGHT;
            var filter = filter(name);
            String hint = filter == null ? "value" : filter.date() ? "date" : filter.numeric() ? "number" : "value";
            filterBoxes.put(name, box(left + PAD, y + 11, filterWidth, filters.get(name), message(hint), text -> {
                filters.put(name, text);
                reloadAt = System.currentTimeMillis() + 400;
                suggestionScroll = 0;
            }));
            addRenderableWidget(new FlatButton(cardsLeft - PAD - 11, y, 11, 10, Component.literal("x"), () -> false, () -> remove(name)));
        }

        var done = Component.translatable("gui.done");
        int doneX = right - PAD - font.width(done) - 14;
        addRenderableWidget(new FlatButton(doneX, bottom - PAD - 16, font.width(done) + 14, 16, done, () -> false, this::onClose));
        var website = message("website");
        addRenderableWidget(new FlatButton(doneX - 4 - font.width(website) - 14, bottom - PAD - 16, font.width(website) + 14, 16,
                website, () -> false, () -> openWebsite(item == null ? "" : "/item/" + RecentSales.page(item.tag(), values()))));

        var focus = focusFilter == null ? null : filterBoxes.get(focusFilter);
        if (focus != null) setFocused(focus);
        else if (item == null) {
            setFocused(searchBox);
            searchBox.moveCursorToEnd(false);
        }
        focusFilter = null;
    }

    /** Rebuild the inputs, keeping the one that is being typed in. */
    private void refresh() {
        if (minecraft.gui.screen() != this) return;
        var focused = getFocused();
        boolean search = focused == searchBox, add = focused == addBox;
        int cursor = focused instanceof EditBox box ? box.getCursorPosition() : 0;
        if (focusFilter == null) filterBoxes.forEach((name, box) -> { if (box == focused) focusFilter = name; });
        rebuildWidgets();
        if (search) setFocused(searchBox);
        if (add) setFocused(addBox);
        if (getFocused() instanceof EditBox box) box.moveCursorTo(cursor, false);
    }

    @Override
    protected void repositionElements() { refresh(); }

    private int visibleFilters() { return Math.max(1, (contentBottom - contentTop - 20) / FILTER_HEIGHT); }

    private EditBox box(int x, int y, int boxWidth, String text, Component hint, Consumer<String> changed) {
        var box = new EditBox(font, x + 4, y + 4, boxWidth - 8, 10, hint);
        box.setBordered(false);
        box.setMaxLength(100);
        box.setHint(hint.copy().withColor(MUTED));
        box.setValue(text);
        box.moveCursorToStart(false);
        box.setResponder(changed);
        return addRenderableWidget(box);
    }

    private void add(RecentSales.Filter filter) {
        addText = "";
        // Like the website: yes/no filters start with their first option, the rest wait for a value.
        boolean yesNo = !filter.choices().isEmpty() && filter.choices().size() <= 2;
        filters.putIfAbsent(filter.name(), yesNo ? filter.choices().getFirst() : "");
        String pair = RecentSales.pairedWith(filter.name());
        if (pair != null && filter(pair) != null) filters.putIfAbsent(pair, "");
        filterScroll = filters.size();
        focusFilter = filter.name();
        filtersChanged();
    }

    private void remove(String name) {
        filters.remove(name);
        String pair = RecentSales.pairedWith(name);
        if (pair != null) filters.remove(pair);
        filtersChanged();
    }

    private void filtersChanged() {
        setFocused(null);
        refresh();
        if (!values().equals(requested)) load(true);
    }

    private static void openWebsite(String path) { Blaze3D.openUri(URI.create(RecentSales.WEBSITE + path)); }

    /** The drop-down of the focused input. */
    private List<Suggestion> suggestions() {
        var focused = getFocused();
        var suggestions = new ArrayList<Suggestion>();
        if (focused == null) return suggestions;
        if (focused == searchBox) {
            for (var result : results) suggestions.add(new Suggestion(result.name(), () -> {
                show(result, ItemStack.EMPTY);
                setFocused(null);
                refresh();
            }));
        } else if (focused == addBox) {
            for (var filter : available) {
                String label = RecentSales.displayName(filter.name());
                if (!filters.containsKey(filter.name()) && matches(label, addText)) suggestions.add(new Suggestion(label, () -> add(filter)));
            }
        } else filterBoxes.forEach((name, box) -> {
            var filter = filter(name);
            if (box != focused || filter == null) return;
            // Show every option again once one is picked.
            String typed = value(name) == null ? filters.get(name) : "";
            for (String choice : filter.choices()) if (matches(choice, typed)) suggestions.add(new Suggestion(choice, () -> {
                setFocused(null);
                box.setValue(choice);
                box.moveCursorToStart(false);
            }));
        });
        return suggestions;
    }

    private static boolean matches(String label, String typed) {
        return label.toLowerCase(Locale.ROOT).contains(typed.trim().toLowerCase(Locale.ROOT));
    }

    private int suggestionTop() { return ((EditBox) getFocused()).getBottom() + 3; }

    private int suggestionRows(List<Suggestion> suggestions) {
        return Math.min(Math.min(MAX_ROWS, suggestions.size()), Math.max(1, (height - suggestionTop()) / ROW));
    }

    private int suggestionOffset(List<Suggestion> suggestions) {
        return Math.clamp(suggestionScroll, 0, suggestions.size() - suggestionRows(suggestions));
    }

    /** Index of the suggestion at the position, -1 outside of the list. */
    private int suggestionAt(List<Suggestion> suggestions, double x, double y) {
        if (suggestions.isEmpty()) return -1;
        var box = (EditBox) getFocused();
        int row = (int) Math.floor((y - suggestionTop()) / ROW);
        boolean inside = x >= box.getX() - 4 && x < box.getRight() + 4 && row >= 0 && row < suggestionRows(suggestions);
        return inside ? row + suggestionOffset(suggestions) : -1;
    }

    private int columns() { return Math.max(1, (right - PAD - cardsLeft + 4) / 104); }

    private int cardSpacing() { return (right - PAD - cardsLeft + 4) / columns(); }

    private int maxScroll() {
        int rows = (sales.size() + columns() - 1) / columns();
        return Math.max(0, rows * CARD_HEIGHT - 4 - (contentBottom - contentTop));
    }

    private RecentSales.Sale saleAt(double x, double y) {
        if (x < cardsLeft || x >= right - PAD || y < contentTop || y >= contentBottom) return null;
        int across = (int) (x - cardsLeft), down = (int) (y - contentTop) + scroll;
        int column = across / cardSpacing(), index = down / CARD_HEIGHT * columns() + column;
        boolean gap = across % cardSpacing() >= cardSpacing() - 4 || down % CARD_HEIGHT >= CARD_HEIGHT - 4;
        return gap || column >= columns() || index >= sales.size() ? null : sales.get(index);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x80101010);
        RenderUtils.drawRoundedRect(graphics, left, top, right - left, bottom - top, 4, CoflColConfig.BACKGROUND_PRIMARY);
        if (!stack.isEmpty()) graphics.item(stack, left + PAD, top + PAD);
        inputBackground(graphics, searchBox);
        inputBackground(graphics, addBox);
        filterBoxes.forEach((name, box) -> {
            inputBackground(graphics, box);
            boolean invalid = !filters.get(name).isBlank() && value(name) == null;
            box.setTextColor(invalid ? ERROR : CoflColConfig.TEXT_PRIMARY);
            graphics.text(font, font.plainSubstrByWidth(RecentSales.displayName(name), cardsLeft - left - PAD * 2 - 14),
                    left + PAD, box.getY() - 13, MUTED, false);
        });
        cards(graphics, mouseX, mouseY);
        if (sales.isEmpty()) return;
        var lines = font.split(footer(), right - left - PAD * 2 - 130);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            graphics.text(font, lines.get(i), left + PAD, bottom - PAD - 17 + i * 9, error != null ? ERROR : MUTED, false);
    }

    private Component footer() {
        if (error != null) return error;
        if (loading) return message("loading");
        if (!complete && page >= maxPages() && maxPages() < 10) return message(maxPages() == 1 ? "limit_free" : "limit_starter");
        return complete || page >= maxPages() ? message("end") : Component.empty();
    }

    private static void inputBackground(GuiGraphicsExtractor graphics, EditBox box) {
        if (box.isFocused()) RenderUtils.drawRoundedRect(graphics, box.getX() - 5, box.getY() - 5, box.getWidth() + 10, 18, 3, PRIMARY);
        RenderUtils.drawRoundedRect(graphics, box.getX() - 4, box.getY() - 4, box.getWidth() + 8, 16, 3, CoflColConfig.BACKGROUND_SECONDARY);
    }

    private void cards(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (sales.isEmpty()) {
            Component status = error != null ? error : item == null ? message("start") : loading ? message("loading")
                    : message(requested.isEmpty() ? "empty" : "empty_filtered");
            int y = contentTop + 20;
            for (var line : font.split(status, right - PAD - cardsLeft - 10)) {
                graphics.centeredText(font, line, (cardsLeft + right - PAD) / 2, y, error != null ? ERROR : MUTED);
                y += 10;
            }
            return;
        }
        scroll = Math.clamp(scroll, 0, maxScroll());
        var number = NumberFormat.getNumberInstance();
        Instant now = Instant.now();
        int w = cardSpacing() - 4;
        var hovered = suggestionAt(suggestions(), mouseX, mouseY) >= 0 ? null : saleAt(mouseX, mouseY);
        graphics.enableScissor(cardsLeft, contentTop, right - PAD, contentBottom);
        for (int i = 0; i < sales.size(); i++) {
            var sale = sales.get(i);
            int x = cardsLeft + i % columns() * cardSpacing(), y = contentTop + i / columns() * CARD_HEIGHT - scroll;
            if (y + CARD_HEIGHT < contentTop || y > contentBottom) continue;
            RenderUtils.drawRoundedRect(graphics, x, y, w, CARD_HEIGHT - 4, 3, CARD);
            RenderUtils.drawRoundedRect(graphics, x, y, w, 14, 3, sale == hovered ? PRIMARY : CoflColConfig.BACKGROUND_SECONDARY);
            graphics.text(font, font.plainSubstrByWidth(number.format(sale.price()), w - 8), x + 4, y + 3, GOLD, false);
            graphics.text(font, font.plainSubstrByWidth(sale.seller(), w - 8), x + 4, y + 17, CoflColConfig.TEXT_PRIMARY, false);
            String ended = message("ended", RecentSales.age(sale.end(), now)).getString();
            graphics.text(font, font.plainSubstrByWidth(ended, w - 8), x + 4, y + 27, MUTED, false);
        }
        graphics.disableScissor();
        if (maxScroll() > 0) {
            int track = contentBottom - contentTop, thumb = Math.max(10, track * track / (track + maxScroll()));
            int y = contentTop + (track - thumb) * scroll / maxScroll();
            graphics.fill(right - 4, y, right - 2, y + thumb, 0xFF566070);
        }
        if (hovered != null) graphics.setComponentTooltipForNextFrame(font, List.of(
                message("price", number.format(hovered.price())), Component.literal(date.format(hovered.end())),
                message("open").copy().withColor(MUTED)), mouseX, mouseY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        var suggestions = suggestions();
        if (suggestions.isEmpty()) return;
        var box = (EditBox) getFocused();
        int x = box.getX() - 4, y = suggestionTop(), w = box.getWidth() + 8, rows = suggestionRows(suggestions);
        int offset = suggestionOffset(suggestions), hovered = suggestionAt(suggestions, mouseX, mouseY);
        graphics.nextStratum();
        graphics.fill(x - 1, y - 1, x + w + 1, y + rows * ROW + 1, PRIMARY);
        graphics.fill(x, y, x + w, y + rows * ROW, CoflColConfig.BACKGROUND_PRIMARY);
        for (int row = 0; row < rows; row++) {
            int rowY = y + row * ROW;
            if (row + offset == hovered) graphics.fill(x, rowY, x + w, rowY + ROW, PRIMARY);
            graphics.text(font, font.plainSubstrByWidth(suggestions.get(row + offset).label(), w - 8), x + 4, rowY + 2,
                    CoflColConfig.TEXT_PRIMARY, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        var suggestions = suggestions();
        int picked = suggestionAt(suggestions, event.x(), event.y());
        if (picked >= 0) {
            suggestions.get(picked).pick().run();
            return true;
        }
        boolean searching = searchBox.isFocused();
        if (super.mouseClicked(event, doubleClick)) {
            // Select the shown item so typing replaces it.
            if (!searching && searchBox.isFocused()) {
                searchBox.moveCursorToEnd(false);
                searchBox.setHighlightPos(0);
            }
            return true;
        }
        setFocused(null);
        var sale = saleAt(event.x(), event.y());
        if (sale == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        openWebsite("/auction/" + sale.uuid());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            var suggestions = suggestions();
            if (!suggestions.isEmpty()) {
                suggestions.getFirst().pick().run();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int step = (int) -Math.signum(vertical);
        var suggestions = suggestions();
        if (suggestionAt(suggestions, x, y) >= 0) suggestionScroll = suggestionOffset(suggestions) + step;
        else if (x >= cardsLeft) scroll = Math.clamp(scroll + step * CARD_HEIGHT / 2, 0, maxScroll());
        else if (filters.size() > visibleFilters()) {
            filterScroll += step;
            setFocused(null);
            refresh();
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        revision++;
        searchRevision++;
        minecraft.gui.setScreen(minecraft.player != null && minecraft.player.containerMenu == menu ? parent : null);
    }

    private final class FlatButton extends AbstractWidget {
        private final BooleanSupplier selected;
        private final Runnable action;

        FlatButton(int x, int y, int width, int height, Component label, BooleanSupplier selected, Runnable action) {
            super(x, y, width, height, label);
            this.selected = selected;
            this.action = action;
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            int color = selected.getAsBoolean() ? PRIMARY : isHoveredOrFocused() ? PRIMARY_HOVER : CoflColConfig.BACKGROUND_SECONDARY;
            RenderUtils.drawRoundedRect(graphics, getX(), getY(), getWidth(), getHeight(), 3, color);
            graphics.text(font, getMessage(), getX() + (getWidth() - font.width(getMessage()) + 1) / 2,
                    getY() + (getHeight() - 7) / 2, CoflColConfig.TEXT_PRIMARY, false);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) { action.run(); }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!event.isSelection()) return false;
            action.run();
            return true;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
