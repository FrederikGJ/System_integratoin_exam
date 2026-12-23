package dk.ek.auction.soap.repository;

import dk.ek.auction.soap.sharding.ShardRouter;
import org.springframework.stereotype.Repository;

@Repository
public class SettlementCreditRepository {

    private final ShardRouter shardRouter;

    // Initialiserer repository med shard router
    public SettlementCreditRepository(ShardRouter shardRouter) {
        this.shardRouter = shardRouter;
    }

    // Registrerer en kreditering på sælgerens shard
    public boolean registerCredit(
            long auctionId,
            long buyerId,
            long sellerId,
            long amountOre
    ) {
        return shardRouter.getJdbcClientForUser(sellerId)
                .sql("""
                        INSERT INTO soap.settlement_credits
                            (auction_id, buyer_id, seller_id, amount_ore)
                        VALUES
                            (:auctionId, :buyerId, :sellerId, :amountOre)
                        ON CONFLICT (auction_id) DO NOTHING
                        """)
                .param("auctionId", auctionId)
                .param("buyerId", buyerId)
                .param("sellerId", sellerId)
                .param("amountOre", amountOre)
                .update() == 1;
    }

    // Kontrollerer at en eksisterende kreditering matcher betalingen
    public boolean matchesCredit(
            long auctionId,
            long buyerId,
            long sellerId,
            long amountOre
    ) {
        return shardRouter.getJdbcClientForUser(sellerId)
                .sql("""
                        SELECT EXISTS (
                            SELECT 1
                            FROM soap.settlement_credits
                            WHERE auction_id = :auctionId
                              AND buyer_id = :buyerId
                              AND seller_id = :sellerId
                              AND amount_ore = :amountOre
                        )
                        """)
                .param("auctionId", auctionId)
                .param("buyerId", buyerId)
                .param("sellerId", sellerId)
                .param("amountOre", amountOre)
                .query(Boolean.class)
                .single();
    }
}
