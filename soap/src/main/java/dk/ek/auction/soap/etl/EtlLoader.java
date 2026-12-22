package dk.ek.auction.soap.etl;

import dk.ek.auction.soap.etl.model.StatsSnapshot;
import dk.ek.auction.soap.etl.model.StatsSnapshot.StatsUser;
import dk.ek.auction.soap.etl.model.StatsSnapshot.StatsBid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

@Component
public class EtlLoader {

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;

    // Opretter databaseklient og transaktioner til statistikdatabasen
    public EtlLoader(
            @Qualifier("statsDataSource") DataSource dataSource
    ) {
        this.jdbcClient = JdbcClient.create(dataSource);

        this.transactionTemplate = new TransactionTemplate(
                new DataSourceTransactionManager(dataSource)
        );
    }

    // Gemmer alle transformerede brugere og bud i samme transaktion
    public void load(StatsSnapshot snapshot) {
        transactionTemplate.executeWithoutResult(status -> {

            for (StatsUser user : snapshot.users()) {
                upsertUser(user);
            }

            for (StatsBid bid : snapshot.bids()) {
                upsertBid(bid);
            }
        });
    }

    // Opretter eller opdaterer en bruger i statistikdatabasen
    private void upsertUser(StatsUser user) {
        jdbcClient.sql("""
                INSERT INTO stats.users
                    (shard_id, user_id, username, balance_ore)
                VALUES
                    (:shardId, :userId, :username, :balanceOre)
                ON CONFLICT (shard_id, user_id)
                DO UPDATE SET
                    username = EXCLUDED.username,
                    balance_ore = EXCLUDED.balance_ore
                """)
                .param("shardId", user.shardId())
                .param("userId", user.userId())
                .param("username", user.username())
                .param("balanceOre", user.balanceOre())
                .update();
    }

    // Opretter eller opdaterer et bud i statistikdatabasen
    private void upsertBid(StatsBid bid) {
        jdbcClient.sql("""
                INSERT INTO stats.bids
                    (shard_id, bid_id, user_id,
                     auction_id, amount_ore, placed_at)
                VALUES
                    (:shardId, :bidId, :userId,
                     :auctionId, :amountOre, :placedAt)
                ON CONFLICT (shard_id, bid_id)
                DO UPDATE SET
                    user_id = EXCLUDED.user_id,
                    auction_id = EXCLUDED.auction_id,
                    amount_ore = EXCLUDED.amount_ore,
                    placed_at = EXCLUDED.placed_at
                """)
                .param("shardId", bid.shardId())
                .param("bidId", bid.bidId())
                .param("userId", bid.userId())
                .param("auctionId", bid.auctionId())
                .param("amountOre", bid.amountOre())
                .param("placedAt", bid.placedAt())
                .update();
    }
}