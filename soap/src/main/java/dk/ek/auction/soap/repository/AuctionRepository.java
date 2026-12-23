package dk.ek.auction.soap.repository;

import dk.ek.auction.soap.model.AuctionResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

@Repository
public class AuctionRepository {

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public AuctionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Henter auktionsresultatet ud fra auktionens ID
    public Optional<AuctionResult> findById(long auctionId) {
        return jdbcClient.sql("""
                SELECT id, seller_id, winner_id,
                       winning_amount_ore, status
                FROM soap.auction_results
                WHERE id = :auctionId
                """)
                .param("auctionId", auctionId)
                .query(this::mapAuctionResult)
                .optional();
    }

    // Henter og låser auktionsresultatet under en transaktion
    public Optional<AuctionResult> findByIdForUpdate(long auctionId) {
        return jdbcClient.sql("""
                SELECT id, seller_id, winner_id,
                       winning_amount_ore, status
                FROM soap.auction_results
                WHERE id = :auctionId
                FOR UPDATE
                """)
                .param("auctionId", auctionId)
                .query(this::mapAuctionResult)
                .optional();
    }

    // Konverterer databaserækken til et auktionsresultat
    private AuctionResult mapAuctionResult(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        return new AuctionResult(
                resultSet.getLong("id"),
                resultSet.getLong("seller_id"),
                resultSet.getObject("winner_id", Long.class),
                resultSet.getObject("winning_amount_ore", Long.class),
                resultSet.getString("status")
        );
    }
}
