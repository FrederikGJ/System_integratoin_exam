package dk.ek.auction.websocket.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BidRepository {

    private static final String INSERT_SQL = """
            INSERT INTO bids (auction_id, bidder_id, amount)
            VALUES (:auctionId, :bidderId, :amount)
            RETURNING id, placed_at
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public BidRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Gemmer et bud i budhistorikken og returnerer dets id og tidspunkt
    public PlacedBid insert(long auctionId, long bidderId, long amount) {
        return jdbcClient.sql(INSERT_SQL)
                .param("auctionId", auctionId)
                .param("bidderId", bidderId)
                .param("amount", amount)
                .query(this::mapPlacedBid)
                .single();
    }

    // Oversætter rækken fra RETURNING til et gemt bud
    private PlacedBid mapPlacedBid(ResultSet resultSet, int rowNumber) throws SQLException {
        return new PlacedBid(
                resultSet.getLong("id"),
                resultSet.getObject("placed_at", OffsetDateTime.class).toInstant());
    }
}
