package com.coflnet.core;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AuctionSearchTest {
    @Test void turnsTheMeaningOfATextIntoFilters() {
        var resolved = AuctionSearch.parseResolved("""
                {"tags":[],"armorSet":null,"filters":{"sharpness":"7"},"itemNameContains":"hyp","description":"","suggestions":[
                 {"kind":"item","key":"HYPERION","label":"Hyperion","tags":["HYPERION"]},
                 {"kind":"armorSet","key":"POWER_WITHER","label":"Necron set","tags":["POWER_WITHER_BOOTS"]}]}""");
        assertEquals(Map.of("itemNameContains", "hyp", "sharpness", "7"), resolved.filters());
        assertEquals(List.of(new AuctionSearch.Narrowing("Hyperion", "tags", "HYPERION"),
                new AuctionSearch.Narrowing("Necron set", "armorSet", "POWER_WITHER")), resolved.narrowings());
        assertEquals(Map.of("tags", "A,B"), AuctionSearch.parseResolved(
                "{\"tags\":[\"A\",\"B\"],\"filters\":{},\"itemNameContains\":null,\"suggestions\":[]}").filters());
    }

    @Test void requestsFiltersWithoutTheText() {
        assertEquals("/auctions/active/filter?sharpness=7&Bin=true&orderBy=ENDING_SOON&page=2&pageSize=50",
                AuctionSearch.path(Map.of("sharpness", "7"), AuctionSearch.Mode.BIN, AuctionSearch.Order.ENDING_SOON, 2));
        assertEquals("/auctions/active/filter?itemNameContains=a%20b&orderBy=NEWEST&page=0&pageSize=50",
                AuctionSearch.path(Map.of("itemNameContains", "a b"), AuctionSearch.Mode.ALL, AuctionSearch.Order.NEWEST, 0));
        assertEquals("/auctions?q=sharp%207&sharpness=7&Bin=false&orderBy=LOWEST_PRICE",
                AuctionSearch.page("sharp 7 ", Map.of("sharpness", "7"), AuctionSearch.Mode.AUCTION, AuctionSearch.Order.LOWEST_PRICE));
    }

    @Test void readsAuctions() {
        var result = AuctionSearch.parseResult("""
                {"items":[{"uuid":"a","tag":"HYPERION","itemName":" Heroic Hyperion","tier":"MYTHIC","bin":true,"startingBid":15,
                  "highestBidAmount":0,"end":"2026-12-29T00:44:07.122Z","count":1,"auctioneerId":"ddd49ae7300a","playerName":"Someone",
                  "highlights":{"sharpness":"7"}},
                 {"uuid":"b","tag":"ENCHANTED_COAL","itemName":null,"tier":"COMMON","bin":false,"startingBid":15,"highestBidAmount":20,
                  "end":"2026-12-29T00:44:07Z","count":64,"auctioneerId":"ddd49ae7300a","playerName":null,"highlights":null}],
                 "totalCount":80}""");
        assertEquals(80, result.total());
        assertEquals(new AuctionSearch.Auction("a", "Heroic Hyperion", "MYTHIC", true, 15,
                Instant.parse("2026-12-29T00:44:07.122Z"), "Someone", Map.of("sharpness", "7")), result.auctions().get(0));
        assertEquals(new AuctionSearch.Auction("b", "Enchanted Coal x64", "COMMON", false, 20,
                Instant.parse("2026-12-29T00:44:07Z"), "ddd49ae7", Map.of()), result.auctions().get(1));
    }
}
