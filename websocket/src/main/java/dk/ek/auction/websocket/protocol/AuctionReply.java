package dk.ek.auction.websocket.protocol;

// AUCTION: det ene svar på GET_AUCTION
public record AuctionReply(ServerMessageType type, String requestId, AuctionView auction) implements ServerMessage {

    // Opretter svaret med typen AUCTION
    public AuctionReply(String requestId, AuctionView auction) {
        this(ServerMessageType.AUCTION, requestId, auction);
    }
}
