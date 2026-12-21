package dk.ek.auction.websocket.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;

import dk.ek.auction.websocket.protocol.AuctionStatus;
import dk.ek.auction.websocket.protocol.AuctionView;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AuctionRepository {

    // Status og mindste næste bud udregnes af databasen, så det er databasens ur og regler, der gælder.
    private static final String FIND_BY_ID_SQL = """
            SELECT auctions.id,
                   auctions.title,
                   auctions.description,
                   auctions.seller_name,
                   auctions.starting_price,
                   auctions.minimum_increment,
                   auctions.current_price,
                   CASE WHEN auctions.highest_bidder_id IS NULL THEN auctions.starting_price
                        ELSE auctions.current_price + auctions.minimum_increment
                   END AS minimum_next_bid,
                   bidders.username AS highest_bidder_name,
                   auctions.starts_at,
                   auctions.ends_at,
                   CASE WHEN now() < auctions.starts_at THEN 'UPCOMING'
                        WHEN now() > auctions.ends_at THEN 'CLOSED'
                        ELSE 'OPEN'
                   END AS status,
                   (SELECT count(*) FROM bids WHERE bids.auction_id = auctions.id) AS bid_count
              FROM auctions
              LEFT JOIN bidders ON bidders.id = auctions.highest_bidder_id
             WHERE auctions.id = :auctionId
            """;

    // Ét atomart UPDATE: betingelserne og prisændringen sker i samme sætning, så to samtidige bud
    // på samme beløb ikke begge kan blive accepteret. Første bud skal mindst være startprisen.
    private static final String RAISE_PRICE_IF_BID_IS_VALID_SQL = """
            UPDATE auctions
               SET current_price = :amount,
                   highest_bidder_id = :bidderId
             WHERE id = :auctionId
               AND now() BETWEEN starts_at AND ends_at
               AND :amount >= CASE WHEN highest_bidder_id IS NULL THEN starting_price
                                   ELSE current_price + minimum_increment
                              END
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public AuctionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Finder en auktion med status, antal bud og navnet på den, der har det højeste bud
    public Optional<AuctionView> findById(long auctionId) {
        return jdbcClient.sql(FIND_BY_ID_SQL)
                .param("auctionId", auctionId)
                .query(this::mapAuction)
                .optional();
    }

    // Hæver auktionens pris, hvis auktionen er åben og buddet er højt nok, og fortæller om det lykkedes
    public boolean raisePriceIfBidIsValid(long auctionId, long bidderId, long amount) {
        int updatedRowCount = jdbcClient.sql(RAISE_PRICE_IF_BID_IS_VALID_SQL)
                .param("auctionId", auctionId)
                .param("bidderId", bidderId)
                .param("amount", amount)
                .update();
        return updatedRowCount == 1;
    }

    // Oversætter en række fra databasen til en auktion
    private AuctionView mapAuction(ResultSet resultSet, int rowNumber) throws SQLException {
        return new AuctionView(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                resultSet.getString("description"),
                resultSet.getString("seller_name"),
                resultSet.getLong("starting_price"),
                resultSet.getLong("minimum_increment"),
                resultSet.getLong("current_price"),
                resultSet.getLong("minimum_next_bid"),
                resultSet.getString("highest_bidder_name"),
                resultSet.getObject("starts_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("ends_at", OffsetDateTime.class).toInstant(),
                AuctionStatus.valueOf(resultSet.getString("status")),
                resultSet.getLong("bid_count"));
    }
}
