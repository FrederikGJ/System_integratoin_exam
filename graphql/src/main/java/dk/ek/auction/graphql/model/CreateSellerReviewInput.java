package dk.ek.auction.graphql.model;

// Inputtet til mutationen createSellerReview, præcis som klienten har sendt det
public record CreateSellerReviewInput(String sellerId, int rating, String comment) {
}
