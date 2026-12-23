package dk.ek.auction.soap.exception;

public class PaymentException extends RuntimeException {

    private final String code;

    // Opretter en betalingsfejl med fejlkode og besked
    public PaymentException(String code, String message) {
        super(message);
        this.code = code;
    }

    // Returnerer betalingsfejlens kode
    public String getCode() {
        return code;
    }
}