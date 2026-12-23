package dk.ek.auction.soap.model;

public record AuctionResult(
        long id,
        long sellerId,
        Long winnerId,
        Long winningAmountOre,
        String status
) {}
