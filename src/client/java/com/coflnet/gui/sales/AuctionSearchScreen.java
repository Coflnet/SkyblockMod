package com.coflnet.gui.sales;

import com.coflnet.core.AuctionSearch;
import com.coflnet.core.RecentSales;
import net.minecraft.network.chat.Component;

import java.text.NumberFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** The auction explorer of the website: all active auctions that match a text like "hyp sharp 7". */
public final class AuctionSearchScreen extends AuctionListScreen<AuctionSearch.Auction> {
    // Remembered like on the website.
    private static AuctionSearch.Mode mode = AuctionSearch.Mode.ALL;
    private AuctionSearch.Order order = AuctionSearch.Order.LOWEST_PRICE;
    private List<AuctionSearch.Narrowing> narrowings = List.of();
    /** The filters that came from the text, they go when it changes. */
    private final Set<String> fromText = new HashSet<>();

    AuctionSearchScreen(String search) {
        super(text("title"), search);
        RecentSales.filters("*").whenComplete((options, failure) -> minecraft.execute(() -> {
            if (options == null) return;
            // Those two have their own inputs.
            setAvailable(options.stream().filter(option -> !option.name().equals(AuctionSearch.BIN)
                    && !option.name().equalsIgnoreCase(AuctionSearch.NAME)).toList());
            if (!values().equals(requested)) load(true);
            refresh();
        }));
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("screen.coflmod.auctions." + key, arguments);
    }

    @Override
    protected void search(String text) {
        int request = ++searchRevision;
        if (text.isEmpty()) {
            show(new AuctionSearch.Resolved(Map.of(), List.of()));
            return;
        }
        cancelLoad();
        loading = true;
        error = null;
        AuctionSearch.resolve(text).whenComplete((resolved, failure) -> minecraft.execute(() -> {
            if (request != searchRevision) return;
            show(resolved != null ? resolved : new AuctionSearch.Resolved(Map.of(AuctionSearch.NAME, text), List.of()));
        }));
    }

    private void show(AuctionSearch.Resolved resolved) {
        var found = new LinkedHashMap<>(resolved.filters());
        // "hyp bin" picks the button instead of adding a filter next to it.
        String bin = found.remove(AuctionSearch.BIN);
        if (bin != null) mode = bin.equals("true") ? AuctionSearch.Mode.BIN : AuctionSearch.Mode.AUCTION;
        filters.keySet().removeAll(fromText);
        fromText.clear();
        fromText.addAll(found.keySet());
        filters.putAll(found);
        narrowings = resolved.narrowings();
        scrollSuggestionsToTop();
        refresh();
        load(true);
    }

    @Override
    protected void searchChanged() { narrowings = List.of(); }

    @Override
    protected List<Suggestion> searchSuggestions() {
        var suggestions = new ArrayList<Suggestion>();
        for (var narrowing : narrowings) {
            if (narrowing.value().equals(filters.get(narrowing.key()))) return List.of();
            suggestions.add(new Suggestion(text("narrow", narrowing.label()).getString(), () -> {
                filters.keySet().removeAll(List.of(AuctionSearch.TAGS, AuctionSearch.ARMOR_SET));
                filters.put(narrowing.key(), narrowing.value());
                fromText.add(narrowing.key());
                filtersChanged();
            }));
        }
        return suggestions;
    }

    /** Enter searches right away, the narrower searches are only picked with the mouse. */
    @Override
    protected void submitSearch() {
        if (searchAt != 0) searchAt = 1;
        setFocused(null);
    }

    @Override
    protected boolean startsInSearch() { return searchText.isBlank(); }

    @Override
    protected boolean ready() { return !requested.isEmpty(); }

    @Override
    protected CompletableFuture<Page<AuctionSearch.Auction>> request(Map<String, String> values, int page) {
        return AuctionSearch.load(values, mode, order, page).thenApply(result -> new Page<>(result.auctions(), result.total()));
    }

    @Override
    protected int pageSize() { return AuctionSearch.PAGE_SIZE; }

    @Override
    protected int maxPages() { return Integer.MAX_VALUE; }

    @Override
    protected String uuid(AuctionSearch.Auction auction) { return auction.uuid(); }

    @Override
    protected Card card(AuctionSearch.Auction auction) {
        var tooltip = new ArrayList<Component>();
        tooltip.add(Component.literal(auction.name()).withColor(color(auction.tier())));
        auction.highlights().forEach((name, value) -> tooltip.add(Component.literal(RecentSales.displayName(name) + ": " + value)));
        tooltip.add(text("seller", auction.seller()));
        tooltip.add(Component.literal(date.format(auction.end())));
        tooltip.add(text("open").copy().withColor(MUTED));
        return new Card(auction.price(), auction.name(), color(auction.tier()),
                text(auction.bin() ? "ends_bin" : "ends_bid", RecentSales.age(Instant.now(), auction.end())).getString(), tooltip);
    }

    private static int color(String tier) {
        return switch (tier) {
            case "UNCOMMON" -> 0xFF55FF55;
            case "RARE" -> 0xFF5555FF;
            case "EPIC" -> 0xFFAA00AA;
            case "LEGENDARY" -> 0xFFFFAA00;
            case "MYTHIC" -> 0xFFFF55FF;
            case "DIVINE" -> 0xFF55FFFF;
            case "SPECIAL", "VERY_SPECIAL" -> 0xFFFF5555;
            case "ULTIMATE" -> 0xFFAA0000;
            default -> 0xFFFFFFFF;
        };
    }

    /** Opens the auction in the auction house, like the website's in game link. */
    @Override
    protected void open(AuctionSearch.Auction auction) {
        minecraft.gui.setScreen(null);
        minecraft.player.connection.sendCommand("viewauction " + auction.uuid());
    }

    @Override
    protected String websitePath() { return AuctionSearch.page(searchText, values(), mode, order); }

    @Override
    protected List<Toggle> toggles() {
        var toggles = new ArrayList<Toggle>();
        for (var choice : List.of(AuctionSearch.Mode.AUCTION, AuctionSearch.Mode.BIN, AuctionSearch.Mode.ALL))
            toggles.add(new Toggle(text(choice.name().toLowerCase(Locale.ROOT)), () -> mode == choice, () -> mode = choice));
        return toggles;
    }

    @Override
    protected int addButtons(int x) {
        return addButton(x, text(order.name().toLowerCase(Locale.ROOT)), () -> {
            order = AuctionSearch.Order.values()[(order.ordinal() + 1) % AuctionSearch.Order.values().length];
            refresh();
            load(true);
        });
    }

    @Override
    protected Component failed() { return text("error"); }

    @Override
    protected Component status() { return text(ready() ? "empty" : "start"); }

    @Override
    protected Component footer() { return text("total", NumberFormat.getNumberInstance().format(total)); }
}
