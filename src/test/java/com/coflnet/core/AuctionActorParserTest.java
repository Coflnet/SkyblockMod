package com.coflnet.core;

import com.coflnet.protection.auction.AuctionScreenMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AuctionActorParserTest {
    @Test void fullNameMatchesWithRankFormattingAndCase() {
        assertTrue(AuctionActorParser.isOwnActor("§b[MVP§c+§b] §aALex", "alex", AuctionScreenMode.SELLER));
        assertTrue(AuctionActorParser.isOwnActor(" Alex ", "alex", AuctionScreenMode.BIDDER));
    }

    @Test void similarUsernamesAndRankTextAreForeign() {
        for (AuctionScreenMode mode : AuctionScreenMode.values()) {
            assertFalse(AuctionActorParser.isOwnActor("[VIP] Alex2", "Alex", mode));
            assertFalse(AuctionActorParser.isOwnActor("SuperAlex", "Alex", mode));
            assertFalse(AuctionActorParser.isOwnActor("[MVP+] Other", "MVP", mode));
            assertFalse(AuctionActorParser.isOwnActor("", "Alex", mode));
        }
    }

    @Test void onlyExactBidderYouSentinelIsOwn() {
        assertTrue(AuctionActorParser.isOwnActor("You", "Alex", AuctionScreenMode.BIDDER));
        assertFalse(AuctionActorParser.isOwnActor("YouAreRich", "Alex", AuctionScreenMode.BIDDER));
        assertFalse(AuctionActorParser.isOwnActor("You", "Alex", AuctionScreenMode.SELLER));
    }

    private static List<String> bidLore(String bidder) {
        return List.of("§8-----------------", "§7Seller: §b[MVP§c+§b] SomeSeller", "§7Bids: §a2 bids", "",
                "§7Top bid: §62,100,000 coins", "§7Bidder: " + bidder, "", "§7Status: §aEnded!");
    }

    private static Optional<String> coopBidder(String bidder, Set<String> members) {
        return AuctionActorParser.coopActor(bidLore(bidder), "Alex", AuctionScreenMode.BIDDER, members);
    }

    @Test void opponentWhoOutbidThePlayerIsNotACoopMember() {
        assertEquals(Optional.empty(), coopBidder("§a[VIP] MaC137", Set.of()));
        assertEquals(Optional.empty(), coopBidder("§a[VIP] MaC137", Set.of("mate")));
    }

    @Test void bidOfAKnownCoopMemberIsProtected() {
        assertEquals(Optional.of("[VIP] Mate"), coopBidder("§a[VIP] Mate", Set.of("mate")));
        assertEquals(Optional.empty(), coopBidder("§a[VIP] Mate2", Set.of("mate")));
        assertEquals(Optional.empty(), coopBidder("§a[VIP] Alex", Set.of("alex")));
    }

    @Test void otherSellersInManageAuctionsAreCoopMembers() {
        List<String> lore = List.of("§7Seller: §a[VIP] Mate", "§7Bidder: §a[VIP] MaC137");
        assertEquals(Optional.of("[VIP] Mate"),
                AuctionActorParser.coopActor(lore, "Alex", AuctionScreenMode.SELLER, Set.of()));
        assertEquals(Optional.of("mate"), AuctionActorParser.coopSeller(lore, "Alex"));
        assertEquals(Optional.empty(), AuctionActorParser.coopSeller(lore, "Mate"));
        assertEquals(Optional.empty(), AuctionActorParser.coopSeller(List.of("Click to sort"), "Alex"));
        assertEquals(Optional.empty(), AuctionActorParser.coopSeller(List.of("Seller: "), "Alex"));
    }

    @Test void onlyCoopChatNamesAMember() {
        assertEquals(Optional.of("mate"), AuctionActorParser.coopChatAuthor("§bCo-op > §a[VIP] Mate§f: hi: all", "Alex"));
        assertEquals(Optional.of("mate"), AuctionActorParser.coopChatAuthor("Co-op > Mate ⚒: hi", "Alex"));
        for (String other : List.of("Co-op > [VIP] Alex: hi", "Party > [VIP] MaC137: hi",
                "[VIP] MaC137: Co-op > Mate: hi", "Co-op > Mate joined.")) {
            assertEquals(Optional.empty(), AuctionActorParser.coopChatAuthor(other, "Alex"), other);
        }
    }
}
