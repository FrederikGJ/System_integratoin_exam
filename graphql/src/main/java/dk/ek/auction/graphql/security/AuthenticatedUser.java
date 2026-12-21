package dk.ek.auction.graphql.security;

// Brugeren bag det token, et kald er lavet med. tokenId peger på rækken i access_tokens, så logout kan tilbagekalde den
public record AuthenticatedUser(long id, String username, long tokenId) {
}
