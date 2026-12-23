package dk.ek.auction.grpc.repository;

import java.time.Instant;

// Det id og tidspunkt, databasen gav et nyt bud
public record PlacedBid(long id, Instant placedAt) {
}
