package dk.ek.auction.graphql.security;

import dk.ek.auction.graphql.service.AuthenticationService;

import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

// Kører før hvert GraphQL-kald og gør brugeren bag bearer-tokenet tilgængelig for felterne
@Component
public class BearerTokenInterceptor implements WebGraphQlInterceptor {

    private final AuthenticationService authenticationService;

    // Modtager login-servicen fra Spring
    public BearerTokenInterceptor(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    // Lægger brugeren bag tokenet i Authorization-headeren i GraphQL-konteksten. Uden gyldigt token er der ingen bruger
    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        String authorizationHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        authenticationService.authenticate(authorizationHeader).ifPresent(authenticatedUser ->
                request.configureExecutionInput((executionInput, executionInputBuilder) -> executionInputBuilder
                        .graphQLContext(AuthenticationContext.contextEntryFor(authenticatedUser))
                        .build()));
        return chain.next(request);
    }
}
