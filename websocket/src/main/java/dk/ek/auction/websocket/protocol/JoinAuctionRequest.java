package dk.ek.auction.websocket.protocol;

// JOIN_AUCTION: åbner bud-streamen for en budgiver på en auktion
public record JoinAuctionRequest(String requestId, long auctionId, long bidderId) implements ClientMessage {
}
