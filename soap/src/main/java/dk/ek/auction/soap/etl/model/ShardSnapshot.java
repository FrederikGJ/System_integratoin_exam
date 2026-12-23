package dk.ek.auction.soap.etl.model;

import java.time.OffsetDateTime;
import java.util.List;

public record ShardSnapshot(
        int shardId,
        List<SourceUser> users,
        List<SourceBid> bids
) {

    public record SourceUser(
            long userId,
            String username,
            long balanceOre
    ) {
    }

    public record SourceBid(
            long bidId,
            long userId,
            long auctionId,
            long amountOre,
            OffsetDateTime placedAt
    ) {
    }
}