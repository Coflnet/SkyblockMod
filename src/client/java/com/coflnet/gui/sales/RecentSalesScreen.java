package com.coflnet.gui.sales;

import com.coflnet.config.TradeGuiManager;
import com.coflnet.core.RecentSales;
import com.coflnet.gui.cofl.CoflColConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The recent auctions of the website's item page, with its item search and filters. */
public final class RecentSalesScreen extends AuctionListScreen<RecentSales.Sale> {
    private ItemStack stack = ItemStack.EMPTY;
    private RecentSales.Item item;
    private RecentSales.Type type = RecentSales.Type.SOLD;
    private List<RecentSales.Item> results = List.of();

    RecentSalesScreen(RecentSales.Item item, ItemStack stack, String search) {
        super(message("title"), search);
        if (item != null) show(item, stack);
    }

    private void show(RecentSales.Item shown, ItemStack icon) {
        item = shown;
        stack = icon;
        searchText = shown.name();
        searchAt = 0;
        searchRevision++;
        results = List.of();
        resetFilters(shown.filters());
        setAvailable(List.of());
        load(true);
        RecentSales.filters(shown.tag()).whenComplete((options, failure) -> minecraft.execute(() -> {
            if (item != shown || options == null) return;
            setAvailable(options);
            filters.keySet().removeIf(name -> filter(name) == null);
            if (!values().equals(requested)) load(true);
            refresh();
        }));
    }

    @Override
    protected boolean ready() { return item != null; }

    @Override
    protected CompletableFuture<Page<RecentSales.Sale>> request(Map<String, String> values, int page) {
        return RecentSales.load(item.tag(), values, type, page).thenApply(sales -> new Page<>(sales, -1));
    }

    @Override
    protected int pageSize() { return RecentSales.PAGE_SIZE; }

    @Override
    protected int maxPages() { return RecentSales.maxPages(TradeGuiManager.getAccountTier()); }

    @Override
    protected String uuid(RecentSales.Sale sale) { return sale.uuid(); }

    @Override
    protected Card card(RecentSales.Sale sale) {
        return new Card(sale.price(), sale.seller(), CoflColConfig.TEXT_PRIMARY,
                message("ended", RecentSales.age(sale.end(), Instant.now())).getString(),
                List.of(Component.literal(date.format(sale.end())), message("open").copy().withColor(MUTED)));
    }

    @Override
    protected void open(RecentSales.Sale sale) { openWebsite("/auction/" + sale.uuid()); }

    @Override
    protected String websitePath() { return item == null ? "" : "/item/" + RecentSales.page(item.tag(), values()); }

    @Override
    protected List<Toggle> toggles() {
        var toggles = new ArrayList<Toggle>();
        for (var choice : List.of(RecentSales.Type.ALL, RecentSales.Type.EXPIRED, RecentSales.Type.SOLD))
            toggles.add(new Toggle(message(choice.name().toLowerCase(Locale.ROOT)), () -> type == choice, () -> type = choice));
        return toggles;
    }

    @Override
    protected boolean startsInSearch() { return item == null; }

    @Override
    protected void searchChanged() { results = List.of(); }

    @Override
    protected void search(String text) {
        if (text.isEmpty()) return;
        int request = ++searchRevision;
        RecentSales.search(text).whenComplete((found, failure) -> minecraft.execute(() -> {
            if (request != searchRevision) return;
            results = found == null ? List.of() : found;
            scrollSuggestionsToTop();
            if (item == null) error = failure != null ? message("error") : found.isEmpty() ? message("no_item") : null;
        }));
    }

    @Override
    protected List<Suggestion> searchSuggestions() {
        var suggestions = new ArrayList<Suggestion>();
        for (var result : results) suggestions.add(new Suggestion(result.name(), () -> {
            show(result, ItemStack.EMPTY);
            setFocused(null);
            refresh();
        }));
        return suggestions;
    }

    @Override
    protected int iconWidth() { return 18; }

    @Override
    protected void icon(GuiGraphicsExtractor graphics) {
        if (!stack.isEmpty()) graphics.item(stack, left + PAD, top + PAD);
    }

    @Override
    protected Component status() {
        return message(item == null ? "start" : requested.isEmpty() ? "empty" : "empty_filtered");
    }

    @Override
    protected Component footer() {
        if (!complete && page >= maxPages() && maxPages() < 10) return message(maxPages() == 1 ? "limit_free" : "limit_starter");
        return complete || page >= maxPages() ? message("end") : Component.empty();
    }
}
