package dk.ek.auction.websocket.protocol;

// En fejl, som klienten skal have besked om i en ERROR-besked
public class BiddingException extends RuntimeException {

    private final ErrorCode errorCode;

    // Opretter fejlen med en fejlkode og en besked, der er sikker at vise til klienten
    public BiddingException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    // Returnerer fejlkoden, der sendes til klienten
    public ErrorCode errorCode() {
        return errorCode;
    }
}
