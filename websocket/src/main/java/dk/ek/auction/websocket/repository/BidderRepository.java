package dk.ek.auction.websocket.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BidderRepository {

    private static final String FIND_BY_ID_SQL = """
            SELECT id, username
              FROM bidders
             WHERE id = :bidderId
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public BidderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Finder en budgiver ud fra id
    public Optional<Bidder> findById(long bidderId) {
        return jdbcClient.sql(FIND_BY_ID_SQL)
                .param("bidderId", bidderId)
                .query(this::mapBidder)
                .optional();
    }

    // Oversætter en række fra databasen til en budgiver
    private Bidder mapBidder(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Bidder(resultSet.getLong("id"), resultSet.getString("username"));
    }
}
