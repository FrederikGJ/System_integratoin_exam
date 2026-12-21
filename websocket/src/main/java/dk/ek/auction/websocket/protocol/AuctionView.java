package dk.ek.auction.websocket.protocol;

import java.time.Instant;

// En auktion, som den sendes til klienten. Beløb er i øre, og highestBidderName er null, hvis ingen har budt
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
