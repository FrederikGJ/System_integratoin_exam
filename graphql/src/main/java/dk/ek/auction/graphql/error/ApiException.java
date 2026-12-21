package dk.ek.auction.graphql.error;

// En fejl, som klienten skal have besked om i errors-listen i svaret
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    // Opretter fejlen med en fejlkode og en besked, der er sikker at vise til klienten
    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    // Returnerer fejlkoden, der sendes til klienten
    public ErrorCode errorCode() {
        return errorCode;
    }
}
