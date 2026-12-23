package dk.ek.auction.graphql.model;

import java.time.Instant;

// En auktion fra tabellen auctions. startingPrice er i øre
public record Auction(long id, long sellerId, String title, int startingPrice, Instant endsAt) {
}
