package dk.ek.auction.grpc.model;

import java.time.Instant;

// Et accepteret bud, som skal sendes til alle, der følger auktionen
public record BidPlacedEvent(
        long auctionId,
        long bidId,
        long bidderId,
        String bidderName,
        long amount,
        Instant placedAt) {
}
