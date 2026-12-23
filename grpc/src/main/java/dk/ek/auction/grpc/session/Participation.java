package dk.ek.auction.grpc.session;

// Den auktion og budgiver, en bud-stream har joinet
public record Participation(long auctionId, long bidderId) {
}
