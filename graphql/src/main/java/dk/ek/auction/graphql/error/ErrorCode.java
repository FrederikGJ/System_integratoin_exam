package dk.ek.auction.graphql.error;

import org.springframework.graphql.execution.ErrorType;

// Fejlkoderne i errors[].extensions.code. Hver kode hører til en af Spring GraphQL's fejlklasser,
// som står i errors[].extensions.classification
public enum ErrorCode {
    UNAUTHENTICATED(ErrorType.UNAUTHORIZED),
    INVALID_CREDENTIALS(ErrorType.UNAUTHORIZED),
    NOT_FOUND(ErrorType.NOT_FOUND),
    VALIDATION_ERROR(ErrorType.BAD_REQUEST),
    ALREADY_EXISTS(ErrorType.BAD_REQUEST),
    QUERY_TOO_COMPLEX(ErrorType.BAD_REQUEST),
    INTERNAL_ERROR(ErrorType.INTERNAL_ERROR);

    private final ErrorType errorType;

    // Knytter fejlkoden til en fejlklasse
    ErrorCode(ErrorType errorType) {
        this.errorType = errorType;
    }

    // Returnerer fejlklassen, som fejlkoden hører til
    public ErrorType errorType() {
        return errorType;
    }
}
