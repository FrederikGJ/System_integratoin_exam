package dk.ek.auction.websocket.protocol;

// En besked fra serveren til en klient
public sealed interface ServerMessage permits AuctionReply, JoinedReply, BidPlacedEvent, ErrorReply {

    // Returnerer beskedens type, som står i feltet "type" i JSON
    ServerMessageType type();
}
