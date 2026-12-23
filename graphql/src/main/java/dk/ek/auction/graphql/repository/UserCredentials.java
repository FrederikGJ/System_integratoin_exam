package dk.ek.auction.graphql.repository;

// En bruger fra tabellen users sammen med bcrypt-hashen af brugerens password. Bruges kun ved login
public record UserCredentials(long id, String username, String passwordHash) {
}
