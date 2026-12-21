package dk.ek.auction.websocket.protocol;

// De beskedtyper, en klient kan sende til serveren
public enum ClientMessageType {
    GET_AUCTION,
    JOIN_AUCTION,
    PLACE_BID
}
