package dk.ek.auction.graphql.model;

import java.time.Instant;

// En anmeldelse af en sælger fra tabellen seller_reviews sammen med forfatterens brugernavn
public record SellerReview(long id, long sellerId, String authorName, int rating, String comment, Instant createdAt) {
}
