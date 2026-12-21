package dk.ek.auction.websocket.session;

// Den auktion og budgiver, en forbindelse har valgt med JOIN_AUCTION
public record Participation(long auctionId, long bidderId) {
}
