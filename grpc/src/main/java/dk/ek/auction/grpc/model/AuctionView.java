package dk.ek.auction.grpc.model;

import java.time.Instant;

import dk.ek.auction.grpc.protocol.AuctionStatus;

// En auktion, som den læses fra databasen. Beløb er i øre, og highestBidderName er null, hvis ingen har budt
public record AuctionView(
        long id,
        String title,
        String description,
        String sellerName,
        long startingPrice,
        long minimumIncrement,
        long currentPrice,
        long minimumNextBid,
        String highestBidderName,
        Instant startsAt,
        Instant endsAt,
        AuctionStatus status,
        long bidCount) {
}
