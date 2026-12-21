package dk.ek.auction.graphql.model;

import java.time.Instant;

// En auktion på en brugers watchlist fra tabellen watchlist_entries
public record WatchlistEntry(long userId, long auctionId, Instant addedAt) {
}
