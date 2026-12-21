package dk.ek.auction.graphql.model;

// Fortæller, om der er flere resultater efter siden, og hvilken cursor siden slutter med
public record PageInfo(boolean hasNextPage, String endCursor) {
}
