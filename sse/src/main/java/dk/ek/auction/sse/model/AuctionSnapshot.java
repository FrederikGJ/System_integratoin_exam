package dk.ek.auction.sse.model;

import java.time.Instant;

// En auktion, som den ser ud lige nu. Beløb er i øre, og highestBidderName er null, hvis ingen har budt.
// secondsRemaining tæller ned til start for en kommende auktion og til slut for en åben. latestBidId er 0 uden bud
public record AuctionSnapshot(
        long id,
        String title,
        String description,
        String sellerName,
        long currentPrice,
        long minimumNextBid,
        String highestBidderName,
        long bidCount,
        long latestBidId,
        Instant startsAt,
        Instant endsAt,
        AuctionStatus status,
        long secondsRemaining) {
}
