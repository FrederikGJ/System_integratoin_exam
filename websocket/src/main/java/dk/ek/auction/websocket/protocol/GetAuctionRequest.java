package dk.ek.auction.websocket.protocol;

// GET_AUCTION: unary-operationen, der henter én auktion
public record GetAuctionRequest(String requestId, long auctionId) implements ClientMessage {
}
