package com.coflnet.core;

import com.coflnet.protection.auction.AuctionScreenMode;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the actors of auction lore without accepting partial usernames. */
public final class AuctionActorParser {
    private static final String SELLER = "seller:";
    private static final String BIDDER = "bidder:";
    private static final Pattern USERNAME = Pattern.compile("\\w{1,16}");
    // the rank and up to a few emblem characters surround the name: "Co-op > [MVP+] Name: hi"
    private static final Pattern COOP_CHAT = Pattern.compile("^Co-op > (?:\\[[^\\]]*\\] ?)*(\\w{1,16})(?: [^:\\w]{1,8})?: ");

    private AuctionActorParser() {}

    public static boolean isOwnActor(String actor, String playerName, AuctionScreenMode mode) {
        if (actor == null || playerName == null) return false;
        String name = username(actor);
        return name.equalsIgnoreCase(playerName)
                || mode == AuctionScreenMode.BIDDER && name.equalsIgnoreCase("You");
    }

    /**
     * The co-op member whose auction or bid this lore shows, empty when it is not one.
     * "Manage Auctions" only lists sellers of the own co-op, so every other seller is a member. "Your Bids" names the
     * current top bidder, who is just as well an opponent that outbid the player: only known members count there.
     *
     * @param coopMembers lower case names of the known co-op members
     */
    public static Optional<String> coopActor(List<String> lore, String playerName, AuctionScreenMode mode,
                                             Set<String> coopMembers) {
        Optional<String> actor = actor(lore, mode).filter(name -> !isOwnActor(name, playerName, mode));
        if (mode == AuctionScreenMode.SELLER) return actor.map(name -> name.isEmpty() ? "Unknown" : name);
        return actor.filter(name -> coopMembers.contains(username(name).toLowerCase(Locale.ROOT)));
    }

    /** The lower case username of a co-op member that is the seller in a "Manage Auctions" entry. */
    public static Optional<String> coopSeller(List<String> lore, String playerName) {
        return actor(lore, AuctionScreenMode.SELLER)
                .filter(name -> !isOwnActor(name, playerName, AuctionScreenMode.SELLER))
                .map(AuctionActorParser::username)
                .filter(name -> USERNAME.matcher(name).matches())
                .map(name -> name.toLowerCase(Locale.ROOT));
    }

    /** The lower case username of the author of a co-op chat message. */
    public static Optional<String> coopChatAuthor(String message, String playerName) {
        if (message == null) return Optional.empty();
        Matcher matcher = COOP_CHAT.matcher(FormattingCodes.strip(message));
        if (!matcher.find() || matcher.group(1).equalsIgnoreCase(playerName)) return Optional.empty();
        return Optional.of(matcher.group(1).toLowerCase(Locale.ROOT));
    }

    private static Optional<String> actor(List<String> lore, AuctionScreenMode mode) {
        String label = mode == AuctionScreenMode.SELLER ? SELLER : BIDDER;
        for (String line : lore) {
            String plain = FormattingCodes.strip(line);
            String lower = plain.toLowerCase(Locale.ROOT);
            if (mode == AuctionScreenMode.SELLER && lower.contains("this is your own auction")) return Optional.empty();
            if (lower.startsWith(label)) return Optional.of(plain.substring(label.length()).trim());
        }
        return Optional.empty();
    }

    private static String username(String actor) {
        String name = FormattingCodes.strip(actor).trim();
        int rankEnd = name.startsWith("[") ? name.indexOf(']') : -1;
        return rankEnd < 0 ? name : name.substring(rankEnd + 1).trim();
    }
}
