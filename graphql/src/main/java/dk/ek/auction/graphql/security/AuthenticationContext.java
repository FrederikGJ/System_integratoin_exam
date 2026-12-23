package dk.ek.auction.graphql.security;

import java.util.Map;

import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;

import graphql.GraphQLContext;

// Lægger den indloggede bruger i GraphQL-konteksten og henter den igen i de felter, der kræver login
public final class AuthenticationContext {

    private static final String AUTHENTICATED_USER_KEY = AuthenticatedUser.class.getName();

    // Klassen har kun statiske metoder og skal ikke oprettes
    private AuthenticationContext() {
    }

    // Pakker brugeren ind, så den kan lægges i GraphQL-konteksten for et kald
    public static Map<String, Object> contextEntryFor(AuthenticatedUser authenticatedUser) {
        return Map.of(AUTHENTICATED_USER_KEY, authenticatedUser);
    }

    // Returnerer den indloggede bruger og fejler med UNAUTHENTICATED, hvis kaldet ikke har et gyldigt token
    public static AuthenticatedUser requireAuthenticatedUser(GraphQLContext graphQlContext) {
        AuthenticatedUser authenticatedUser = graphQlContext.get(AUTHENTICATED_USER_KEY);
        if (authenticatedUser == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED,
                    "Du skal være logget ind. Send et gyldigt token i headeren Authorization: Bearer <token>");
        }
        return authenticatedUser;
    }

    // Fjerner brugeren fra konteksten efter logout, så resten af det samme kald ikke længere er logget ind
    public static void removeAuthenticatedUser(GraphQLContext graphQlContext) {
        graphQlContext.delete(AUTHENTICATED_USER_KEY);
    }
}
