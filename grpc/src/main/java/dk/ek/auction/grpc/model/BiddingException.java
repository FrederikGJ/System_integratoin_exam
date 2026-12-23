package dk.ek.auction.grpc.model;

import dk.ek.auction.grpc.protocol.BidErrorCode;

// En fejl, som klienten skal have besked om
public class BiddingException extends RuntimeException {

    private final BidErrorCode errorCode;

    // Opretter fejlen med en fejlkode og en besked, der er sikker at vise til klienten
    public BiddingException(BidErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    // Returnerer fejlkoden, der sendes til klienten
    public BidErrorCode errorCode() {
        return errorCode;
    }
}
