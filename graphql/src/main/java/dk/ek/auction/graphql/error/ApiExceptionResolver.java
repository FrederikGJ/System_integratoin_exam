package dk.ek.auction.graphql.error;

import java.util.Map;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.stereotype.Component;

// Det ene sted, hvor fejl fra felterne oversættes til GraphQL-fejl med en kode i extensions.code
@Component
public class ApiExceptionResolver extends DataFetcherExceptionResolverAdapter {

    public static final String CODE_EXTENSION = "code";

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionResolver.class);
    private static final String INTERNAL_ERROR_MESSAGE = "Der opstod en intern fejl";

    // Oversætter en fejl til en GraphQL-fejl. Uventede fejl logges på serveren, og klienten får kun INTERNAL_ERROR
    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        if (exception instanceof ApiException apiException) {
            return buildError(environment, apiException.errorCode(), apiException.getMessage());
        }
        LOGGER.error("Uventet fejl i feltet {}", environment.getExecutionStepInfo().getPath(), exception);
        return buildError(environment, ErrorCode.INTERNAL_ERROR, INTERNAL_ERROR_MESSAGE);
    }

    // Bygger en GraphQL-fejl med feltets sti og placering, fejlklasse og fejlkode
    private GraphQLError buildError(DataFetchingEnvironment environment, ErrorCode errorCode, String message) {
        return GraphqlErrorBuilder.newError(environment)
                .message(message)
                .errorType(errorCode.errorType())
                .extensions(Map.of(CODE_EXTENSION, errorCode.name()))
                .build();
    }
}
