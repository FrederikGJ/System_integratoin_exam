package dk.ek.auction.soap.etl;

import dk.ek.auction.soap.etl.model.ShardSnapshot;
import dk.ek.auction.soap.etl.model.ShardSnapshot.SourceBid;
import dk.ek.auction.soap.etl.model.ShardSnapshot.SourceUser;
import dk.ek.auction.soap.sharding.ShardRouter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public class EtlExtractor {

    private final ShardRouter shardRouter;

    // Modtager shard-routeren fra Spring
    public EtlExtractor(ShardRouter shardRouter) {
        this.shardRouter = shardRouter;
    }

    // Henter brugere og bud fra alle shards
    public List<ShardSnapshot> extractAll() {
        List<ShardSnapshot> snapshots = new ArrayList<>();

        for (int shardId = 0;
             shardId < shardRouter.getShardCount();
             shardId++) {
            snapshots.add(extractShard(shardId));
        }

        return snapshots;
    }

    // Henter et konsistent snapshot fra en bestemt shard
    private ShardSnapshot extractShard(int shardId) {

        TransactionTemplate transaction = new TransactionTemplate(
                new DataSourceTransactionManager(
                        shardRouter.getDataSourceForShard(shardId)
                )
        );

        transaction.setReadOnly(true);
        transaction.setIsolationLevel(
                TransactionDefinition.ISOLATION_REPEATABLE_READ
        );

        return Objects.requireNonNull(transaction.execute(status -> {

            JdbcClient jdbcClient =
                    shardRouter.getJdbcClientForShard(shardId);

            List<SourceUser> users = jdbcClient.sql("""
                    SELECT id, username, balance_ore
                    FROM soap.users
                    ORDER BY id
                    """)
                    .query((resultSet, rowNumber) -> new SourceUser(
                            resultSet.getLong("id"),
                            resultSet.getString("username"),
                            resultSet.getLong("balance_ore")
                    ))
                    .list();

            List<SourceBid> bids = jdbcClient.sql("""
                    SELECT id, user_id, auction_id,
                           amount_ore, placed_at
                    FROM soap.bids
                    ORDER BY id
                    """)
                    .query((resultSet, rowNumber) -> new SourceBid(
                            resultSet.getLong("id"),
                            resultSet.getLong("user_id"),
                            resultSet.getLong("auction_id"),
                            resultSet.getLong("amount_ore"),
                            resultSet.getObject(
                                    "placed_at",
                                    OffsetDateTime.class
                            )
                    ))
                    .list();

            return new ShardSnapshot(shardId, users, bids);
        }));
    }
}