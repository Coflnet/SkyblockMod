package com.coflnet.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/** Search over all active auctions, the same as the auction explorer on the website. */
public final class AuctionSearch {
    public static final int PAGE_SIZE = 50;
    public static final String NAME = "itemNameContains", TAGS = "tags", ARMOR_SET = "armorSet", BIN = "Bin";

    public enum Order { LOWEST_PRICE, HIGHEST_PRICE, ENDING_SOON, NEWEST }

    public enum Mode {
        ALL(null), BIN("true"), AUCTION("false");
        private final String bin;
        Mode(String bin) { this.bin = bin; }
    }

    public record Auction(String uuid, String name, String tier, boolean bin, long price, Instant end, String seller,
                          Map<String, String> highlights) { }

    public record Result(List<Auction> auctions, int total) { }

    /** A narrower search the text could mean, as the filter it sets. */
    public record Narrowing(String label, String key, String value) { }

    /** What a text means: "hyp sharp 7" is the name "hyp" and sharpness 7. */
    public record Resolved(Map<String, String> filters, List<Narrowing> narrowings) { }

    private AuctionSearch() { }

    public static CompletableFuture<Resolved> resolve(String text) {
        return BazaarHistoryClient.get("/auctions/active/resolve?q=" + RecentSales.encode(text))
                .thenApply(response -> parseResolved(response.body()));
    }

    /** The text is left out, the server would add filters again that were removed from its meaning. */
    public static CompletableFuture<Result> load(Map<String, String> filters, Mode mode, Order order, int page) {
        return BazaarHistoryClient.get(path(filters, mode, order, page)).thenApply(response -> parseResult(response.body()));
    }

    static String path(Map<String, String> filters, Mode mode, Order order, int page) {
        var query = query(filters, mode, order);
        query.put("page", String.valueOf(page));
        query.put("pageSize", String.valueOf(PAGE_SIZE));
        return "/auctions/active/filter?" + RecentSales.query(query);
    }

    /** The same search on the website. */
    public static String page(String text, Map<String, String> filters, Mode mode, Order order) {
        var query = new LinkedHashMap<String, String>();
        if (!text.isBlank()) query.put("q", text.trim());
        query.putAll(query(filters, mode, order));
        return "/auctions?" + RecentSales.query(query);
    }

    private static Map<String, String> query(Map<String, String> filters, Mode mode, Order order) {
        var query = RecentSales.effectiveFilters(filters, RecentSales.Type.ALL);
        if (mode.bin != null) query.put(BIN, mode.bin);
        query.put("orderBy", order.name());
        return query;
    }

    static Resolved parseResolved(String json) {
        var resolved = JsonParser.parseString(json).getAsJsonObject();
        var filters = new LinkedHashMap<String, String>();
        filters.put(NAME, RecentSales.string(resolved, NAME));
        filters.put(TAGS, StreamSupport.stream(resolved.getAsJsonArray(TAGS).spliterator(), false)
                .map(tag -> tag.getAsString()).collect(Collectors.joining(",")));
        filters.put(ARMOR_SET, RecentSales.string(resolved, ARMOR_SET));
        filters.putAll(strings(resolved, "filters"));
        filters.values().removeIf(String::isEmpty);
        var narrowings = new ArrayList<Narrowing>();
        for (var element : resolved.getAsJsonArray("suggestions")) {
            var suggestion = element.getAsJsonObject();
            narrowings.add(new Narrowing(RecentSales.string(suggestion, "label"),
                    RecentSales.string(suggestion, "kind").equals(ARMOR_SET) ? ARMOR_SET : TAGS, RecentSales.string(suggestion, "key")));
        }
        return new Resolved(filters, narrowings);
    }

    static Result parseResult(String json) {
        var result = JsonParser.parseString(json).getAsJsonObject();
        var auctions = new ArrayList<Auction>();
        for (var element : result.getAsJsonArray("items")) {
            var auction = element.getAsJsonObject();
            String name = RecentSales.string(auction, "itemName"), seller = RecentSales.string(auction, "playerName");
            if (name.isBlank()) name = RecentSales.displayName(RecentSales.string(auction, "tag"));
            int count = auction.get("count").getAsInt();
            long bid = auction.get("highestBidAmount").getAsLong();
            String sellerId = RecentSales.string(auction, "auctioneerId");
            auctions.add(new Auction(RecentSales.string(auction, "uuid"), name.trim() + (count > 1 ? " x" + count : ""),
                    RecentSales.string(auction, "tier"), auction.get("bin").getAsBoolean(),
                    bid > 0 ? bid : auction.get("startingBid").getAsLong(), Instant.parse(RecentSales.string(auction, "end")),
                    seller.isEmpty() ? sellerId.substring(0, Math.min(8, sellerId.length())) : seller, strings(auction, "highlights")));
        }
        return new Result(auctions, result.get("totalCount").getAsInt());
    }

    private static Map<String, String> strings(JsonObject object, String key) {
        var values = new LinkedHashMap<String, String>();
        if (object.get(key) instanceof JsonObject map) map.keySet().forEach(name -> values.put(name, RecentSales.string(map, name)));
        return values;
    }
}
