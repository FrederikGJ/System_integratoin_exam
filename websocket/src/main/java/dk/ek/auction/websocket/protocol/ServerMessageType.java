package dk.ek.auction.websocket.protocol;

// De beskedtyper, serveren kan sende til en klient
public enum ServerMessageType {
    AUCTION,
    JOINED,
    BID_PLACED,
    ERROR
}
