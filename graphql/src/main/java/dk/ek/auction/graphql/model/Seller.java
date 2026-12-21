package dk.ek.auction.graphql.model;

// En sælger med gennemsnit og antal af sine anmeldelser. averageRating er null, hvis sælgeren ingen anmeldelser har
public record Seller(long id, String name, String description, Double averageRating, int reviewCount) {
}
