package dk.ek.auction.soap.etl;

import dk.ek.auction.soap.etl.model.ShardSnapshot;
import dk.ek.auction.soap.etl.model.ShardSnapshot.SourceUser;
import dk.ek.auction.soap.etl.model.ShardSnapshot.SourceBid;
import dk.ek.auction.soap.etl.model.StatsSnapshot;
import dk.ek.auction.soap.etl.model.StatsSnapshot.StatsUser;
import dk.ek.auction.soap.etl.model.StatsSnapshot.StatsBid;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class EtlTransformer {

    // Samler data fra alle shards og tilføjer shard-ID
    public StatsSnapshot transform(List<ShardSnapshot> snapshots) {

        List<StatsUser> users = new ArrayList<>();
        List<StatsBid> bids = new ArrayList<>();

        for (ShardSnapshot snapshot : snapshots) {

            int shardId = snapshot.shardId();

            for (SourceUser user : snapshot.users()) {
                users.add(new StatsUser(
                        shardId,
                        user.userId(),
                        user.username(),
                        user.balanceOre()
                ));
            }

            for (SourceBid bid : snapshot.bids()) {
                bids.add(new StatsBid(
                        shardId,
                        bid.bidId(),
                        bid.userId(),
                        bid.auctionId(),
                        bid.amountOre(),
                        bid.placedAt()
                ));
            }
        }

        return new StatsSnapshot(
                List.copyOf(users),
                List.copyOf(bids)
        );
    }
}