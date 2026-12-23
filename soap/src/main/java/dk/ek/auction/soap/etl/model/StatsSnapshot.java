package dk.ek.auction.soap.etl.model;

import java.time.OffsetDateTime;
import java.util.List;

public record StatsSnapshot(
        List<StatsUser> users,
        List<StatsBid> bids
) {

    public record StatsUser(
            int shardId,
            long userId,
            String username,
            long balanceOre
    ) {
    }

    public record StatsBid(
            int shardId,
            long bidId,
            long userId,
            long auctionId,
            long amountOre,
            OffsetDateTime placedAt
    ) {
    }
}