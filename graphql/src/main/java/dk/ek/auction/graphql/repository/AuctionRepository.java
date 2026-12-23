package dk.ek.auction.graphql.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import dk.ek.auction.graphql.model.Auction;
import dk.ek.auction.graphql.pagination.PageRequest;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AuctionRepository {

    // Siden hentes med id som cursor: rækkerne efter :afterId i id-rækkefølge.
    private static final String FIND_PAGE_SQL = """
            SELECT id, seller_id, title, starting_price, ends_at
              FROM auctions
             WHERE title ILIKE :searchPattern ESCAPE '!'
               AND id > :afterId
             ORDER BY id
             LIMIT :rowLimit
            """;

    private static final String COUNT_SQL = """
            SELECT count(*)
              FROM auctions
             WHERE title ILIKE :searchPattern ESCAPE '!'
            """;

    private static final String FIND_BY_IDS_SQL = """
            SELECT id, seller_id, title, starting_price, ends_at
              FROM auctions
             WHERE id IN (:auctionIds)
            """;

    private static final String EXISTS_SQL = """
            SELECT EXISTS (SELECT 1 FROM auctions WHERE id = :auctionId)
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public AuctionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Henter én side af auktioner, der matcher søgningen, plus én ekstra række hvis der er flere
    public List<Auction> findPage(PageRequest pageRequest) {
        return jdbcClient.sql(FIND_PAGE_SQL)
                .param("searchPattern", pageRequest.searchPattern())
                .param("afterId", pageRequest.afterId())
                .param("rowLimit", pageRequest.rowLimit())
                .query(this::mapAuction)
                .list();
    }

    // Tæller alle auktioner, der matcher søgningen
    public int count(String searchPattern) {
        return jdbcClient.sql(COUNT_SQL)
                .param("searchPattern", searchPattern)
                .query(Integer.class)
                .single();
    }

    // Henter auktionerne med de givne id'er i én forespørgsel
    public List<Auction> findByIds(Collection<Long> auctionIds) {
        if (auctionIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(FIND_BY_IDS_SQL)
                .param("auctionIds", auctionIds)
                .query(this::mapAuction)
                .list();
    }

    // Fortæller, om der findes en auktion med det givne id
    public boolean existsById(long auctionId) {
        return jdbcClient.sql(EXISTS_SQL)
                .param("auctionId", auctionId)
                .query(Boolean.class)
                .single();
    }

    // Oversætter en række fra databasen til en auktion
    private Auction mapAuction(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Auction(
                resultSet.getLong("id"),
                resultSet.getLong("seller_id"),
                resultSet.getString("title"),
                resultSet.getInt("starting_price"),
                resultSet.getObject("ends_at", OffsetDateTime.class).toInstant());
    }
}
