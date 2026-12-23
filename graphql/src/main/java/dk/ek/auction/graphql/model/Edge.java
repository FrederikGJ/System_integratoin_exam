package dk.ek.auction.graphql.model;

// Ét resultat på en side sammen med den cursor, der peger på resultatet
public record Edge<T>(String cursor, T node) {
}
