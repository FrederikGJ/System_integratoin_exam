package dk.ek.auction.graphql.error;

import java.util.Map;

import graphql.execution.AbortExecutionException;

// Stopper en forespørgsel, der er for dyb eller for stor, før den bliver udført
public class QueryLimitExceededException extends AbortExecutionException {

    private static final String CLASSIFICATION_EXTENSION = "classification";

    // Opretter fejlen med en besked, der er sikker at vise til klienten
    public QueryLimitExceededException(String message) {
        super(message);
    }

    // Lægger fejlklasse og fejlkode i extensions, så fejlen ligner de andre fejl fra API'et
    @Override
    public Map<String, Object> getExtensions() {
        ErrorCode errorCode = ErrorCode.QUERY_TOO_COMPLEX;
        return Map.of(
                CLASSIFICATION_EXTENSION, errorCode.errorType().name(),
                ApiExceptionResolver.CODE_EXTENSION, errorCode.name());
    }
}
