package dk.ek.auction.soap.repository;

import dk.ek.auction.soap.model.Payment;
import dk.ek.auction.soap.sharding.ShardRouter;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

@Repository
public class PaymentRepository {

    private final ShardRouter shardRouter;

    // Modtager shard-routeren fra Spring
    public PaymentRepository(ShardRouter shardRouter) {
        this.shardRouter = shardRouter;
    }

    // Henter betalingen fra køberens shard
    public Optional<Payment> findByAuctionIdAndBuyerId(
            long auctionId,
            long buyerId
    ) {
        return shardRouter.getJdbcClientForUser(buyerId).sql("""
                SELECT id, auction_id, buyer_id,
                       seller_id, amount_ore, status
                FROM soap.payments
                WHERE auction_id = :auctionId
                  AND buyer_id = :buyerId
                """)
                .param("auctionId", auctionId)
                .param("buyerId", buyerId)
                .query(this::mapPayment)
                .optional();
    }

    // Opretter en gennemført betaling på køberens shard
    public Payment createPayment(
            long auctionId,
            long buyerId,
            long sellerId,
            long amountOre
    ) {
        return shardRouter.getJdbcClientForUser(buyerId).sql("""
                INSERT INTO soap.payments
                    (id, auction_id, buyer_id,
                     seller_id, amount_ore, status)
                VALUES
                    (:auctionId, :auctionId, :buyerId,
                     :sellerId, :amountOre, 'PAID')
                RETURNING id, auction_id, buyer_id,
                          seller_id, amount_ore, status
                """)
                .param("auctionId", auctionId)
                .param("buyerId", buyerId)
                .param("sellerId", sellerId)
                .param("amountOre", amountOre)
                .query(this::mapPayment)
                .single();
    }

    // Opdaterer betalingen til afregnet på køberens shard
    public Optional<Payment> markAsSettled(
            long auctionId,
            long buyerId
    ) {
        return shardRouter.getJdbcClientForUser(buyerId).sql("""
                UPDATE soap.payments
                SET status = 'SETTLED',
                    settled_at = NOW()
                WHERE auction_id = :auctionId
                  AND buyer_id = :buyerId
                  AND status = 'PAID'
                RETURNING id, auction_id, buyer_id,
                          seller_id, amount_ore, status
                """)
                .param("auctionId", auctionId)
                .param("buyerId", buyerId)
                .query(this::mapPayment)
                .optional();
    }

    // Konverterer databaserækken til en betaling
    private Payment mapPayment(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        return new Payment(
                resultSet.getLong("id"),
                resultSet.getLong("auction_id"),
                resultSet.getLong("buyer_id"),
                resultSet.getLong("seller_id"),
                resultSet.getLong("amount_ore"),
                resultSet.getString("status")
        );
    }
}