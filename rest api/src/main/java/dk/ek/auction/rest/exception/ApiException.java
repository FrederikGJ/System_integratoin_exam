package dk.ek.auction.rest.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    // Opretter en kontrolleret REST-fejl
    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    // Henter fejlens HTTP-status
    public HttpStatus getStatus() { return status; }

    // Henter fejlens domænekode
    public String getCode() { return code; }
}
