package dk.ek.auction.graphql.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import dk.ek.auction.graphql.model.WatchlistEntry;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class WatchlistRepository {

    private static final String FIND_BY_USER_SQL = """
            SELECT user_id, auction_id, added_at
              FROM watchlist_entries
             WHERE user_id = :userId
             ORDER BY added_at DESC, auction_id
            """;

    // Ét atomart INSERT: står auktionen der allerede, indsættes ingenting, og der kommer ingen række tilbage.
    // Derfor kan to samtidige kald ikke begge tilføje den samme auktion.
    private static final String INSERT_IF_ABSENT_SQL = """
            INSERT INTO watchlist_entries (user_id, auction_id)
            VALUES (:userId, :auctionId)
            ON CONFLICT (user_id, auction_id) DO NOTHING
            RETURNING user_id, auction_id, added_at
            """;

    private static final String DELETE_SQL = """
            DELETE FROM watchlist_entries
             WHERE user_id = :userId
               AND auction_id = :auctionId
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public WatchlistRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Henter en brugers watchlist med den senest tilføjede auktion først
    public List<WatchlistEntry> findByUserId(long userId) {
        return jdbcClient.sql(FIND_BY_USER_SQL)
                .param("userId", userId)
                .query(this::mapWatchlistEntry)
                .list();
    }

    // Sætter en auktion på en brugers watchlist og returnerer rækken, eller ingenting hvis auktionen allerede står der
    public Optional<WatchlistEntry> insertIfAbsent(long userId, long auctionId) {
        return jdbcClient.sql(INSERT_IF_ABSENT_SQL)
                .param("userId", userId)
                .param("auctionId", auctionId)
                .query(this::mapWatchlistEntry)
                .optional();
    }

    // Fjerner en auktion fra en brugers watchlist og fortæller, om der blev fjernet noget
    public boolean delete(long userId, long auctionId) {
        int deletedRowCount = jdbcClient.sql(DELETE_SQL)
                .param("userId", userId)
                .param("auctionId", auctionId)
                .update();
        return deletedRowCount == 1;
    }

    // Oversætter en række fra databasen til en række på watchlisten
    private WatchlistEntry mapWatchlistEntry(ResultSet resultSet, int rowNumber) throws SQLException {
        return new WatchlistEntry(
                resultSet.getLong("user_id"),
                resultSet.getLong("auction_id"),
                resultSet.getObject("added_at", OffsetDateTime.class).toInstant());
    }
}
