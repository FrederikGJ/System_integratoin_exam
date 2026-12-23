package dk.ek.auction.sse.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import dk.ek.auction.sse.model.AuctionSnapshot;
import dk.ek.auction.sse.model.AuctionStatus;
import dk.ek.auction.sse.model.PlacedBid;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

// Læser auktioner og bud fra gRPC-API'ets tabeller. Der er kun SELECT, for tilskuere kan ikke ændre noget
@Repository
public class AuctionRepository {

    // Status og nedtælling udregnes af databasen, så det er samme ur, der afgør, om et bud bliver accepteret.
    private static final String FIND_SNAPSHOT_SQL = """
            SELECT auctions.id,
                   auctions.title,
                   auctions.description,
                   auctions.seller_name,
                   auctions.current_price,
                   CASE WHEN auctions.highest_bidder_id IS NULL THEN auctions.starting_price
                        ELSE auctions.current_price + auctions.minimum_increment
                   END AS minimum_next_bid,
                   bidders.username AS highest_bidder_name,
                   (SELECT count(*) FROM bids WHERE bids.auction_id = auctions.id) AS bid_count,
                   (SELECT coalesce(max(bids.id), 0) FROM bids WHERE bids.auction_id = auctions.id) AS latest_bid_id,
                   auctions.starts_at,
                   auctions.ends_at,
                   CASE WHEN now() < auctions.starts_at THEN 'UPCOMING'
                        WHEN now() > auctions.ends_at THEN 'CLOSED'
                        ELSE 'OPEN'
                   END AS status,
                   CASE WHEN now() < auctions.starts_at THEN ceil(extract(epoch FROM auctions.starts_at - now()))
                        WHEN now() > auctions.ends_at THEN 0
                        ELSE ceil(extract(epoch FROM auctions.ends_at - now()))
                   END AS seconds_remaining
              FROM auctions
              LEFT JOIN bidders ON bidders.id = auctions.highest_bidder_id
             WHERE auctions.id = :auctionId
            """;

    private static final String FIND_BIDS_AFTER_SQL = """
            SELECT bids.id, bids.auction_id, bidders.username AS bidder_name, bids.amount, bids.placed_at
              FROM bids
              JOIN bidders ON bidders.id = bids.bidder_id
             WHERE bids.auction_id = :auctionId
               AND bids.id > :latestSeenBidId
             ORDER BY bids.id
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public AuctionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Finder en auktion, som den ser ud lige nu
    public Optional<AuctionSnapshot> findSnapshot(long auctionId) {
        return jdbcClient.sql(FIND_SNAPSHOT_SQL)
                .param("auctionId", auctionId)
                .query(this::mapSnapshot)
                .optional();
    }

    // Finder de bud på en auktion, der er kommet efter det senest sete bud, med det ældste først
    public List<PlacedBid> findBidsAfter(long auctionId, long latestSeenBidId) {
        return jdbcClient.sql(FIND_BIDS_AFTER_SQL)
                .param("auctionId", auctionId)
                .param("latestSeenBidId", latestSeenBidId)
                .query(this::mapPlacedBid)
                .list();
    }

    // Oversætter en række fra databasen til en auktion
    private AuctionSnapshot mapSnapshot(ResultSet resultSet, int rowNumber) throws SQLException {
        return new AuctionSnapshot(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                resultSet.getString("description"),
                resultSet.getString("seller_name"),
                resultSet.getLong("current_price"),
                resultSet.getLong("minimum_next_bid"),
                resultSet.getString("highest_bidder_name"),
                resultSet.getLong("bid_count"),
                resultSet.getLong("latest_bid_id"),
                resultSet.getObject("starts_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("ends_at", OffsetDateTime.class).toInstant(),
                AuctionStatus.valueOf(resultSet.getString("status")),
                resultSet.getLong("seconds_remaining"));
    }

    // Oversætter en række fra databasen til et bud
    private PlacedBid mapPlacedBid(ResultSet resultSet, int rowNumber) throws SQLException {
        return new PlacedBid(
                resultSet.getLong("id"),
                resultSet.getLong("auction_id"),
                resultSet.getString("bidder_name"),
                resultSet.getLong("amount"),
                resultSet.getObject("placed_at", OffsetDateTime.class).toInstant());
    }
}
