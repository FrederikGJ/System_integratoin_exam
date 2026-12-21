package dk.ek.auction.websocket.protocol;

// PLACE_BID: et bud i øre på den auktion, forbindelsen har joinet
public record PlaceBidRequest(String requestId, long amount) implements ClientMessage {
}
