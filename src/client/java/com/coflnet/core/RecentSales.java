package com.coflnet.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Recent auctions of an item, with the same filters, paging and limits as the item page on the website. */
public final class RecentSales {
    public static final int PAGE_SIZE = 12;
    public static final String WEBSITE = "https://sky.coflnet.com";
    private static final String HIGHEST_BID = "HighestBid";
    // FilterType flags of the backend
    private static final int EQUAL = 1, DATE = 8, NUMERICAL = 16, RANGE = 32, BOOLEAN = 256;
    private static final String NUMBER = "\\d*\\.?\\d+[kKmMbB]?";
    private static final String NUMBER_RANGE = "(?:[<>]?=?" + NUMBER + "|" + NUMBER + "-" + NUMBER + ")";
    /** Query parameters of an item page that are not filters. */
    private static final Set<String> NOT_FILTERS = Set.of("range", "refId", "conId", "tags", "armorSet", "orderBy", "q",
            "perTagLimit", "categories", "page", "itemNameContains", "apply");
    private static final Map<String, String> PAIRS = Map.of("Enchantment", "EnchantLvl", "EnchantLvl", "Enchantment",
            "SecondEnchantment", "SecondEnchantLvl", "SecondEnchantLvl", "SecondEnchantment");
    private static final BoundedLruMap<String, CompletableFuture<List<Filter>>> FILTERS = new BoundedLruMap<>(32);

    public enum Type {
        SOLD(">0"), EXPIRED("0"), ALL(null);
        private final String highestBid;
        Type(String highestBid) { this.highestBid = highestBid; }
    }

    public record Sale(String uuid, String seller, long price, Instant end) { }

    /** An item page: what to show and the filters to start with. */
    public record Item(String name, String tag, Map<String, String> filters) { }

    public record Filter(String name, List<String> options, int type) {
        /** Values to pick from; empty when the value is typed in. */
        public List<String> choices() {
            return (type & (EQUAL | BOOLEAN)) != 0 && (type & RANGE) == 0 ? options : List.of();
        }

        public boolean date() { return (type & DATE) != 0; }

        public boolean numeric() { return (type & NUMERICAL) != 0; }

        /** The value the backend expects, or null while the input is incomplete or invalid. */
        public String value(String input, ZoneId zone) {
            String text = input.trim();
            if (text.isEmpty()) return null;
            if (!choices().isEmpty())
                return choices().stream().filter(choice -> choice.equalsIgnoreCase(text)).findFirst().orElse(null);
            if (date()) {
                if (text.matches("\\d{9,11}")) return text;
                try {
                    return String.valueOf(LocalDate.parse(text).atStartOfDay(zone).toEpochSecond());
                } catch (DateTimeException incomplete) { return null; }
            }
            // The backend ignores numbers it can't read, which would look like a match.
            if (numeric() && !text.matches(NUMBER_RANGE + "(?:\\s*[|,]\\s*" + NUMBER_RANGE + ")*")) return null;
            return text;
        }
    }

    private RecentSales() { }

    /** Pages of {@link #PAGE_SIZE} the website shows for an account tier. */
    public static int maxPages(String tier) {
        return switch (tier) {
            case "starter_premium" -> 5;
            case "premium", "premium_plus", "super_premium" -> 10;
            default -> 1;
        };
    }

    /** The other half of filters that only work together, or null. */
    public static String pairedWith(String filter) { return PAIRS.get(filter); }

    static Map<String, String> effectiveFilters(Map<String, String> filters, Type type) {
        var result = new LinkedHashMap<String, String>();
        filters.forEach((name, value) -> {
            String pair = PAIRS.get(name);
            if (pair == null || filters.containsKey(pair)) result.put(name, value);
        });
        if (type.highestBid != null) result.putIfAbsent(HIGHEST_BID, type.highestBid);
        return result;
    }

    private static String query(Map<String, String> filters) {
        return filters.entrySet().stream().map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    static String path(String tag, Map<String, String> filters, Type type, int page) {
        var query = effectiveFilters(filters, type);
        query.put("page", String.valueOf(page));
        return "/auctions/tag/" + encode(tag) + "/recent/overview?" + query(query);
    }

    public static CompletableFuture<List<Sale>> load(String tag, Map<String, String> filters, Type type, int page) {
        return BazaarHistoryClient.get(path(tag, filters, type, page)).thenApply(response -> parseSales(response.body()));
    }

    public static CompletableFuture<List<Item>> search(String text) {
        return BazaarHistoryClient.get("/item/search/" + encode(text) + "?expectedResults=9")
                .thenApply(response -> parseSearch(response.body()));
    }

    public static CompletableFuture<List<Filter>> filters(String tag) {
        var cached = FILTERS.get(tag);
        if (cached != null && !cached.isCompletedExceptionally()) return cached;
        var request = BazaarHistoryClient.get("/filter/options?itemTag=" + encode(tag))
                .thenApply(response -> parseFilters(response.body()));
        FILTERS.put(tag, request);
        return request;
    }

    static List<Sale> parseSales(String json) {
        var sales = new ArrayList<Sale>();
        for (var element : JsonParser.parseString(json).getAsJsonArray()) {
            var sale = element.getAsJsonObject();
            // The API sends UTC without a zone.
            sales.add(new Sale(string(sale, "uuid"), string(sale, "playerName"), sale.get("price").getAsLong(),
                    LocalDateTime.parse(string(sale, "end").replace("Z", "")).toInstant(ZoneOffset.UTC)));
        }
        return sales;
    }

    /** Items, and items with filters such as {@code HYPERION?Rarity=MYTHIC} for "hyperion mythic". */
    static List<Item> parseSearch(String json) {
        var items = new ArrayList<Item>();
        for (var element : JsonParser.parseString(json).getAsJsonArray()) {
            var result = element.getAsJsonObject();
            if (!Set.of("item", "filter").contains(string(result, "type"))) continue;
            var item = parsePage(string(result, "id"), string(result, "name"));
            if (item != null) items.add(item);
        }
        return items;
    }

    static List<Filter> parseFilters(String json) {
        var filters = new ArrayList<Filter>();
        for (var element : JsonParser.parseString(json).getAsJsonArray()) {
            var filter = element.getAsJsonObject();
            var options = new ArrayList<String>();
            for (var option : filter.getAsJsonArray("options")) if (!option.isJsonNull()) options.add(option.getAsString());
            filters.add(new Filter(string(filter, "name"), options, filter.get("type").getAsInt()));
        }
        return filters;
    }

    private static String string(JsonObject object, String key) {
        var value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    /** The item page a website link points to, or null for any other link. */
    public static Item fromLink(String url) {
        String prefix = WEBSITE + "/item/";
        if (url == null || !url.startsWith(prefix)) return null;
        String page = url.substring(prefix.length());
        return parsePage(page, displayName(page.split("\\?", 2)[0]));
    }

    /** Parses {@code TAG}, {@code TAG?Filter=value} and {@code TAG?itemFilter=<base64 json>}; null for anything else. */
    private static Item parsePage(String page, String name) {
        String[] parts = page.split("\\?", 2);
        if (!parts[0].matches("[A-Za-z0-9_:.;-]{1,150}")) return null;
        var filters = new LinkedHashMap<String, String>();
        try {
            for (String parameter : parts.length < 2 ? new String[0] : parts[1].split("&")) {
                String[] pair = parameter.split("=", 2);
                String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
                if (pair.length < 2 || pair[1].isEmpty() || NOT_FILTERS.contains(key)) continue;
                if (key.equals("itemFilter")) {
                    // The backend does not escape the base64, so a plus is part of it.
                    String base64 = URLDecoder.decode(pair[1].replace("+", "%2B"), StandardCharsets.UTF_8);
                    var json = JsonParser.parseString(new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8));
                    for (var entry : json.getAsJsonObject().entrySet()) filters.put(entry.getKey(), entry.getValue().getAsString());
                    // The server adds the id of the linked item, which leaves only sales of that very item.
                    filters.remove("UId");
                } else filters.put(key, URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
            }
        } catch (RuntimeException invalid) { return null; }
        return new Item(name, parts[0], filters);
    }

    /** {@code TAG?Filter=value}, the part of the website link after /item/. */
    public static String page(String tag, Map<String, String> filters) {
        return filters.isEmpty() ? tag : tag + "?" + query(filters);
    }

    /** The auction house tag; a few items keep their kind outside of the id. */
    public static String tag(String id, String petInfo, String potion, String rune, String model) {
        String kind = "";
        if (id.equals("PET")) {
            try {
                kind = string(JsonParser.parseString(petInfo).getAsJsonObject(), "type");
            } catch (RuntimeException invalid) { return id; }
        } else if (id.equals("POTION")) kind = potion;
        else if (id.equals("ABICASE")) kind = model;
        else if (id.endsWith("RUNE")) kind = rune;
        return kind.isEmpty() ? id : id + "_" + kind;
    }

    /** {@code PET_ENDERMAN} to {@code Pet Enderman}, {@code HotPotatoCount} to {@code Hot potato count}. */
    public static String displayName(String name) {
        if (name.isEmpty() || name.equals("UId")) return name;
        if (name.equals(name.toUpperCase(Locale.ROOT))) {
            return Arrays.stream(name.toLowerCase(Locale.ROOT).split("_")).filter(word -> !word.isEmpty())
                    .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1)).collect(Collectors.joining(" "));
        }
        String words = name.replace('_', ' ').replaceAll("(?<=[a-z0-9])([A-Z])", " $1").toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** {@code 5 minutes} since the auction ended. */
    public static String age(Instant end, Instant now) {
        long minutes = Math.max(0, Duration.between(end, now).toMinutes());
        if (minutes == 0) return "a moment";
        long value = minutes < 60 ? minutes : minutes < 1440 ? minutes / 60 : minutes / 1440;
        return value + (minutes < 60 ? " minute" : minutes < 1440 ? " hour" : " day") + (value == 1 ? "" : "s");
    }
}
