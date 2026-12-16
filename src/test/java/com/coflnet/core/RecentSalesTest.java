package com.coflnet.core;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecentSalesTest {
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    @Test void pagesPerTierMatchTheWebsite() {
        assertEquals(1, RecentSales.maxPages("none"));
        assertEquals(1, RecentSales.maxPages(""));
        assertEquals(5, RecentSales.maxPages("starter_premium"));
        assertEquals(10, RecentSales.maxPages("premium"));
        assertEquals(10, RecentSales.maxPages("premium_plus"));
    }

    @Test void encodesFiltersAndTheSaleType() {
        assertEquals("/auctions/tag/HYPERION/recent/overview?Stars=%3E5&HighestBid=%3E0&page=2",
                RecentSales.path("HYPERION", Map.of("Stars", ">5"), RecentSales.Type.SOLD, 2));
        assertEquals(Map.of("HighestBid", "0"), RecentSales.effectiveFilters(Map.of(), RecentSales.Type.EXPIRED));
        assertEquals(Map.of(), RecentSales.effectiveFilters(Map.of(), RecentSales.Type.ALL));
        assertEquals(Map.of("HighestBid", "1m-2m"),
                RecentSales.effectiveFilters(Map.of("HighestBid", "1m-2m"), RecentSales.Type.SOLD));
    }

    @Test void enchantmentIsOnlySentWithItsLevel() {
        assertEquals(Map.of(), RecentSales.effectiveFilters(Map.of("Enchantment", "sharpness"), RecentSales.Type.ALL));
        var both = Map.of("Enchantment", "sharpness", "EnchantLvl", "7");
        assertEquals(both, RecentSales.effectiveFilters(both, RecentSales.Type.ALL));
    }

    @Test void saleTimesAreUtc() {
        var sale = RecentSales.parseSales("""
                [{"seller":"354f","price":1139999000,"end":"2026-12-16T02:48:03","uuid":"088d","playerName":"noh"}]""").getFirst();
        assertEquals(new RecentSales.Sale("088d", "noh", 1139999000L, Instant.parse("2026-12-16T02:48:03Z")), sale);
        assertEquals("4 minutes", RecentSales.age(sale.end(), Instant.parse("2026-12-16T02:52:10Z")));
        assertEquals("1 hour", RecentSales.age(sale.end(), Instant.parse("2026-12-16T04:40:00Z")));
        assertEquals("3 days", RecentSales.age(sale.end(), Instant.parse("2026-12-19T12:00:00Z")));
    }

    @Test void searchResultsCanBringFilters() {
        var items = RecentSales.parseSearch("""
                [{"name":"Hyperion · Mythic","id":"HYPERION?Rarity=MYTHIC","type":"filter"},
                 {"name":"Hyperion","id":"HYPERION","type":"item"},{"name":"Someone","id":"abc","type":"player"}]""");
        assertEquals(List.of(new RecentSales.Item("Hyperion · Mythic", "HYPERION", Map.of("Rarity", "MYTHIC")),
                new RecentSales.Item("Hyperion", "HYPERION", Map.of())), items);
    }

    @Test void readsWebsiteLinks() {
        var filters = Map.of("Rarity", "MYTHIC", "Stars", ">5", "Reforge", "Heroic~?>");
        String json = "{\"UId\":\"0017e4271462\",\"Rarity\":\"MYTHIC\",\"Stars\":\">5\",\"Reforge\":\"Heroic~?>\"}";
        String base64 = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        assertEquals(filters, RecentSales.fromLink("https://sky.coflnet.com/item/HYPERION?itemFilter=" + base64).filters());
        // The link the mod creates itself reads back the same.
        String page = RecentSales.page("HYPERION", filters);
        assertEquals(new RecentSales.Item("Hyperion", "HYPERION", filters), RecentSales.fromLink("https://sky.coflnet.com/item/" + page));
        assertFalse(page.contains(" "));
        assertEquals(Map.of(), RecentSales.fromLink("https://sky.coflnet.com/item/HYPERION?range=week").filters());
    }

    @Test void ignoresOtherLinks() {
        assertNull(RecentSales.fromLink(null));
        assertNull(RecentSales.fromLink("https://sky.coflnet.com/auction/088deab1678c4ae5acdf46a2ce8b308e"));
        assertNull(RecentSales.fromLink("https://sky.coflnet.com/item/HYPERION/archive"));
        assertNull(RecentSales.fromLink("https://sky.coflnet.com/item/HYPERION?itemFilter=broken"));
        assertNull(RecentSales.fromLink("https://example.com/item/HYPERION"));
    }

    @Test void checksFilterValues() {
        var filters = RecentSales.parseFilters("""
                [{"name":"Stars","options":["0","10"],"type":48},{"name":"Rarity","options":["MYTHIC","Any"],"type":1},
                 {"name":"Recombobulated","options":["true","false"],"type":256},
                 {"name":"EndAfter","options":["06/01/2019 00:00:00","12/30/2026 02:09:24"],"type":10},
                 {"name":"UId","options":["000000000000","ffffffffffff"],"type":33}]""");
        var stars = filters.get(0);
        for (String valid : List.of("5", "1-5", ">5", "<=3", "1.5m-2b", "1,3,5", "1|5")) assertEquals(valid, stars.value(valid, BERLIN));
        for (String invalid : List.of("", "abc", "5-", ">", "5x")) assertNull(stars.value(invalid, BERLIN), invalid);
        assertEquals("MYTHIC", filters.get(1).value("mythic", BERLIN));
        assertNull(filters.get(1).value("myth", BERLIN));
        assertEquals(List.of("true", "false"), filters.get(2).choices());
        assertEquals("1797375600", filters.get(3).value("2026-12-16", BERLIN));
        assertNull(filters.get(3).value("2026-12", BERLIN));
        assertEquals(List.of(), filters.get(4).choices());
    }

    @Test void readsTheTagLikeTheBackend() {
        assertEquals("HYPERION", RecentSales.tag("HYPERION", "", "", "", ""));
        assertEquals("PET_ENDERMAN", RecentSales.tag("PET", "{\"type\":\"ENDERMAN\",\"exp\":1.0}", "", "", ""));
        assertEquals("PET", RecentSales.tag("PET", "", "", "", ""));
        assertEquals("POTION_speed", RecentSales.tag("POTION", "", "speed", "", ""));
        assertEquals("UNIQUE_RUNE_BARK_TUNES", RecentSales.tag("UNIQUE_RUNE", "", "", "BARK_TUNES", ""));
    }

    @Test void namesAreReadable() {
        assertEquals("Pet Enderman", RecentSales.displayName("PET_ENDERMAN"));
        assertEquals("Hot potato count", RecentSales.displayName("HotPotatoCount"));
        assertEquals("Ultimate wise", RecentSales.displayName("ultimate_wise"));
        assertEquals("UId", RecentSales.displayName("UId"));
    }

    @Test void readsTheReasonOfAFailedRequest() {
        assertEquals("not found", BazaarHistoryClient.parseReason("{\"slug\":\"unkown_player\",\"message\":\"not found\",\"trace\":null}"));
        assertNull(BazaarHistoryClient.parseReason("<html>"));
    }
}
