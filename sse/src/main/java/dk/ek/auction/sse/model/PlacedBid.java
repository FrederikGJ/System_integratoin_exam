package dk.ek.auction.sse.model;

import java.time.Instant;

// Et bud, der er afgivet på en auktion. Beløbet er i øre
public record PlacedBid(long bidId, long auctionId, String bidderName, long amount, Instant placedAt) {
}
