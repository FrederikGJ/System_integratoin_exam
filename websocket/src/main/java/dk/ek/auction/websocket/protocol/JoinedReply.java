package dk.ek.auction.websocket.protocol;

// JOINED: bekræfter JOIN_AUCTION og viser auktionens aktuelle tilstand
public record JoinedReply(ServerMessageType type, String requestId, AuctionView auction) implements ServerMessage {

    // Opretter svaret med typen JOINED
    public JoinedReply(String requestId, AuctionView auction) {
        this(ServerMessageType.JOINED, requestId, auction);
    }
}
