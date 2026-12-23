package dk.ek.auction.websocket.protocol;

import java.time.Instant;

// BID_PLACED: et accepteret bud, som sendes til alle, der følger auktionen
public record BidPlacedEvent(
        ServerMessageType type,
        long auctionId,
        long bidId,
        long bidderId,
        String bidderName,
        long amount,
        Instant placedAt) implements ServerMessage {

    // Opretter hændelsen med typen BID_PLACED
    public BidPlacedEvent(long auctionId, long bidId, long bidderId, String bidderName, long amount, Instant placedAt) {
        this(ServerMessageType.BID_PLACED, auctionId, bidId, bidderId, bidderName, amount, placedAt);
    }
}
