package dk.ek.auction.soap.model;

public record Payment(
        long id,
        long auctionId,
        long buyerId,
        long sellerId,
        long amountOre,
        String status
) {}