package dk.ek.auction.websocket.protocol;

// En valideret besked fra klienten. Alle beskeder har et requestId, som serveren sender tilbage i svaret
public sealed interface ClientMessage permits GetAuctionRequest, JoinAuctionRequest, PlaceBidRequest {

    // Returnerer det id, klienten har givet forespørgslen
    String requestId();
}
