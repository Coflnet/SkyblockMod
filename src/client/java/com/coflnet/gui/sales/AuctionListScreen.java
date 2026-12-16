package com.coflnet.gui.sales;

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

import java.net.URI;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Cards of auctions with a search box and the filters of the website, in the style of both. */
abstract class AuctionListScreen<T> extends Screen {
    private static final int CARD = 0xFF2D333C, PRIMARY = 0xFF375A7F, PRIMARY_HOVER = 0xFF2F4D6C;
    protected static final int GOLD = 0xFFFFCC55, MUTED = 0xFF99AABD, ERROR = 0xFFFF8888;
    protected static final int PAD = 6;
    private static final int CARD_HEIGHT = 41, FILTER_HEIGHT = 30, ROW = 12, MAX_ROWS = 9;

    protected record Suggestion(String label, Runnable pick) { }

    protected record Toggle(Component label, BooleanSupplier selected, Runnable pick) { }

    /** A page of results and how many there are in total, -1 when unknown. */
    protected record Page<T>(List<T> entries, int total) { }

    protected record Card(long price, String title, int titleColor, String detail, List<Component> tooltip) { }

    private final Screen parent;
    private final AbstractContainerMenu menu;
    protected final DateTimeFormatter date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault());

    // Filter name to the text in its input; only valid values are sent.
    protected final Map<String, String> filters = new LinkedHashMap<>();
    private final Map<String, EditBox> filterBoxes = new LinkedHashMap<>();
    protected List<RecentSales.Filter> available = List.of();
    private Map<String, String> labels = Map.of();
    protected Map<String, String> requested = Map.of();

    protected final List<T> entries = new ArrayList<>();
    protected Component error;
    protected int searchRevision, page, total = -1;
    protected boolean loading, complete;
    protected long searchAt;
    private int revision;
    private long reloadAt;

    protected EditBox searchBox;
    private EditBox addBox;
    protected String searchText;
    private String addText = "", focusFilter;
    protected int left, top;
    private int right, bottom, cardsLeft, contentTop, contentBottom, footerRight;
    private int scroll, filterScroll, suggestionScroll;

    AuctionListScreen(Component title, String search) {
        super(title);
        parent = minecraft.gui.screen();
        menu = minecraft.player == null ? null : minecraft.player.containerMenu;
        searchText = search;
        if (!search.isBlank()) searchAt = 1;
    }

    /** False while there is nothing to look up yet. */
    protected abstract boolean ready();

    protected abstract CompletableFuture<Page<T>> request(Map<String, String> values, int page);

    protected abstract int pageSize();

    protected abstract int maxPages();

    protected abstract String uuid(T entry);

    protected abstract Card card(T entry);

    protected abstract void open(T entry);

    protected abstract String websitePath();

    /** Buttons next to the search, from right to left. */
    protected abstract List<Toggle> toggles();

    protected abstract void search(String text);

    protected abstract List<Suggestion> searchSuggestions();

    /** Shown instead of the cards. */
    protected abstract Component status();

    protected abstract Component footer();

    /** More buttons left of x; returns the new left edge. */
    protected int addButtons(int x) { return x; }

    /** Enter in the search box. */
    protected void submitSearch() {
        var suggestions = searchSuggestions();
        if (!suggestions.isEmpty()) suggestions.getFirst().pick().run();
    }

    protected static Component message(String key, Object... arguments) {
        return Component.translatable("screen.coflmod.sales." + key, arguments);
    }

    protected void setAvailable(List<RecentSales.Filter> options) {
        available = options;
        labels = new LinkedHashMap<>();
        for (var filter : options) labels.put(filter.name(), RecentSales.displayName(filter.name()));
    }

    protected void resetFilters(Map<String, String> initial) {
        filters.clear();
        filters.putAll(initial);
        filterScroll = 0;
    }

    protected RecentSales.Filter filter(String name) {
        for (var filter : available) if (filter.name().equals(name)) return filter;
        return null;
    }

    private String value(String name) {
        var filter = filter(name);
        String text = filters.get(name);
        return filter != null ? filter.value(text, ZoneId.systemDefault()) : text.isBlank() ? null : text.trim();
    }

    protected Map<String, String> values() {
        var values = new LinkedHashMap<String, String>();
        for (String name : filters.keySet()) {
            String value = value(name);
            if (value != null) values.put(name, value);
        }
        return values;
    }

    protected void load(boolean reset) {
        if (reset) {
            entries.clear();
            page = 0;
            scroll = 0;
            complete = false;
            reloadAt = 0;
            requested = values();
            total = -1;
        }
        int request = ++revision;
        loading = false;
        error = null;
        if (!ready()) return;
        loading = true;
        request(requested, page).whenComplete((loaded, failure) -> minecraft.execute(() -> {
            if (request != revision) return;
            loading = false;
            if (failure != null) {
                String reason = BazaarHistoryClient.reason(failure);
                error = reason == null ? failed() : Component.literal(reason);
                return;
            }
            // A new sale moves the older ones back, so a page can repeat the end of the previous one.
            for (T entry : loaded.entries()) if (entries.stream().noneMatch(known -> uuid(known).equals(uuid(entry)))) entries.add(entry);
            total = loaded.total();
            complete = loaded.entries().size() < pageSize();
            page++;
        }));
    }

    protected Component failed() { return message("error"); }

    /** Drops the answer of a request that is still running. */
    protected void cancelLoad() { revision++; }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        if (reloadAt != 0 && now >= reloadAt) {
            reloadAt = 0;
            if (!values().equals(requested)) load(true);
        }
        if (searchAt != 0 && now >= searchAt) {
            searchAt = 0;
            search(searchText.trim());
        }
        boolean atEnd = scroll >= maxScroll() - CARD_HEIGHT;
        if (ready() && !loading && error == null && !complete && page < maxPages() && atEnd) load(false);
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
        for (var toggle : toggles()) {
            int buttonWidth = font.width(toggle.label()) + 10;
            x -= buttonWidth;
            addRenderableWidget(new FlatButton(x, top + PAD, buttonWidth, 16, toggle.label(), toggle.selected(), () -> {
                toggle.pick().run();
                load(true);
            }));
            x -= 2;
        }
        searchBox = box(left + PAD + iconWidth(), top + PAD, x - left - PAD * 2 - iconWidth(), searchText, message("search"), text -> {
            searchText = text;
            searchAt = System.currentTimeMillis() + 300;
            searchRevision++;
            searchChanged();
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
        int buttons = addButton(right - PAD, done, this::onClose);
        buttons = addButton(buttons - 4, message("website"), () -> openWebsite(websitePath()));
        footerRight = addButtons(buttons - 4);

        var focus = focusFilter == null ? null : filterBoxes.get(focusFilter);
        if (focus != null) setFocused(focus);
        else if (startsInSearch()) {
            setFocused(searchBox);
            searchBox.moveCursorToEnd(false);
        }
        focusFilter = null;
    }

    protected void scrollSuggestionsToTop() { suggestionScroll = 0; }

    /** Adds a button at the bottom that ends at x; returns its left edge. */
    protected int addButton(int x, Component label, Runnable action) {
        int buttonWidth = font.width(label) + 14;
        addRenderableWidget(new FlatButton(x - buttonWidth, bottom - PAD - 16, buttonWidth, 16, label, () -> false, action));
        return x - buttonWidth;
    }

    protected abstract boolean startsInSearch();

    /** The text of the search box is no longer the one its results are for. */
    protected void searchChanged() { }

    /** Rebuild the inputs, keeping the one that is being typed in. */
    protected void refresh() {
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

    protected void filtersChanged() {
        setFocused(null);
        refresh();
        if (!values().equals(requested)) load(true);
    }

    protected static void openWebsite(String path) { Blaze3D.openUri(URI.create(RecentSales.WEBSITE + path)); }

    /** The drop-down of the focused input. */
    private List<Suggestion> suggestions() {
        var focused = getFocused();
        var suggestions = new ArrayList<Suggestion>();
        if (focused == null) return suggestions;
        if (focused == searchBox) return searchSuggestions();
        if (focused == addBox) {
            for (var filter : available) {
                String label = labels.get(filter.name());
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
        int rows = (entries.size() + columns() - 1) / columns();
        return Math.max(0, rows * CARD_HEIGHT - 4 - (contentBottom - contentTop));
    }

    private T entryAt(double x, double y) {
        if (x < cardsLeft || x >= right - PAD || y < contentTop || y >= contentBottom) return null;
        int across = (int) (x - cardsLeft), down = (int) (y - contentTop) + scroll;
        int column = across / cardSpacing(), index = down / CARD_HEIGHT * columns() + column;
        boolean gap = across % cardSpacing() >= cardSpacing() - 4 || down % CARD_HEIGHT >= CARD_HEIGHT - 4;
        return gap || column >= columns() || index >= entries.size() ? null : entries.get(index);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x80101010);
        RenderUtils.drawRoundedRect(graphics, left, top, right - left, bottom - top, 4, CoflColConfig.BACKGROUND_PRIMARY);
        icon(graphics);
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
        if (entries.isEmpty()) return;
        var lines = font.split(error != null ? error : loading ? message("loading") : footer(), footerRight - left - PAD * 2);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            graphics.text(font, lines.get(i), left + PAD, bottom - PAD - 17 + i * 9, error != null ? ERROR : MUTED, false);
    }

    private String shorten(String text, int maxWidth) {
        return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, maxWidth - font.width("...")).trim() + "...";
    }

    /** Space left of the search box. */
    protected int iconWidth() { return 0; }

    protected void icon(GuiGraphicsExtractor graphics) { }

    private static void inputBackground(GuiGraphicsExtractor graphics, EditBox box) {
        if (box.isFocused()) RenderUtils.drawRoundedRect(graphics, box.getX() - 5, box.getY() - 5, box.getWidth() + 10, 18, 3, PRIMARY);
        RenderUtils.drawRoundedRect(graphics, box.getX() - 4, box.getY() - 4, box.getWidth() + 8, 16, 3, CoflColConfig.BACKGROUND_SECONDARY);
    }

    private void cards(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (entries.isEmpty()) {
            Component status = error != null ? error : loading ? message("loading") : status();
            int y = contentTop + 20;
            for (var line : font.split(status, right - PAD - cardsLeft - 10)) {
                graphics.centeredText(font, line, (cardsLeft + right - PAD) / 2, y, error != null ? ERROR : MUTED);
                y += 10;
            }
            return;
        }
        scroll = Math.clamp(scroll, 0, maxScroll());
        var number = NumberFormat.getNumberInstance();
        int w = cardSpacing() - 4;
        var hovered = suggestionAt(suggestions(), mouseX, mouseY) >= 0 ? null : entryAt(mouseX, mouseY);
        graphics.enableScissor(cardsLeft, contentTop, right - PAD, contentBottom);
        for (int i = 0; i < entries.size(); i++) {
            T entry = entries.get(i);
            int x = cardsLeft + i % columns() * cardSpacing(), y = contentTop + i / columns() * CARD_HEIGHT - scroll;
            if (y + CARD_HEIGHT < contentTop || y > contentBottom) continue;
            var card = card(entry);
            RenderUtils.drawRoundedRect(graphics, x, y, w, CARD_HEIGHT - 4, 3, CARD);
            RenderUtils.drawRoundedRect(graphics, x, y, w, 14, 3, entry == hovered ? PRIMARY : CoflColConfig.BACKGROUND_SECONDARY);
            graphics.text(font, font.plainSubstrByWidth(number.format(card.price()), w - 8), x + 4, y + 3, GOLD, false);
            graphics.text(font, shorten(card.title(), w - 8), x + 4, y + 17, card.titleColor(), false);
            graphics.text(font, font.plainSubstrByWidth(card.detail(), w - 8), x + 4, y + 27, MUTED, false);
        }
        graphics.disableScissor();
        if (maxScroll() > 0) {
            int track = contentBottom - contentTop, thumb = Math.max(10, track * track / (track + maxScroll()));
            int y = contentTop + (track - thumb) * scroll / maxScroll();
            graphics.fill(right - 4, y, right - 2, y + thumb, 0xFF566070);
        }
        if (hovered == null) return;
        var card = card(hovered);
        var tooltip = new ArrayList<Component>(List.of(message("price", number.format(card.price()))));
        tooltip.addAll(card.tooltip());
        graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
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
        T entry = entryAt(event.x(), event.y());
        if (entry == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        open(entry);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            if (getFocused() == searchBox) {
                submitSearch();
                return true;
            }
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
