package dk.ek.auction.websocket.protocol;

// ERROR: fortæller klienten, hvorfor dens besked blev afvist. requestId er null, hvis det ikke kunne læses
public record ErrorReply(ServerMessageType type, String requestId, ErrorCode code, String message) implements ServerMessage {

    // Opretter svaret med typen ERROR
    public ErrorReply(String requestId, ErrorCode code, String message) {
        this(ServerMessageType.ERROR, requestId, code, message);
    }
}
