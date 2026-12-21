package dk.ek.auction.graphql.controller;

import dk.ek.auction.graphql.model.User;
import dk.ek.auction.graphql.security.AuthenticatedUser;
import dk.ek.auction.graphql.security.AuthenticationContext;
import dk.ek.auction.graphql.service.AuthenticationService;

import graphql.GraphQLContext;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

// Resolvers for login: Mutation.login, Mutation.logout og Query.me
@Controller
public class AuthenticationController {

    private final AuthenticationService authenticationService;

    // Modtager login-servicen fra Spring
    public AuthenticationController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    // Mutation.login: tjekker brugernavn og password og returnerer et nyt bearer-token
    @MutationMapping
    public String login(@Argument String username, @Argument String password) {
        return authenticationService.login(username, password);
    }

    // Mutation.logout: tilbagekalder det token, kaldet er lavet med. Kræver login
    @MutationMapping
    public boolean logout(GraphQLContext graphQlContext) {
        AuthenticatedUser authenticatedUser = AuthenticationContext.requireAuthenticatedUser(graphQlContext);
        authenticationService.logout(authenticatedUser);
        AuthenticationContext.removeAuthenticatedUser(graphQlContext);
        return true;
    }

    // Query.me: den indloggede bruger. Kræver login
    @QueryMapping
    public User me(GraphQLContext graphQlContext) {
        AuthenticatedUser authenticatedUser = AuthenticationContext.requireAuthenticatedUser(graphQlContext);
        return new User(authenticatedUser.id(), authenticatedUser.username());
    }
}
