package dk.ek.auction.graphql.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

import dk.ek.auction.graphql.model.Seller;
import dk.ek.auction.graphql.pagination.PageRequest;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SellerRepository {

    // Gennemsnit og antal anmeldelser udregnes af databasen, så de altid passer med tabellen seller_reviews.
    // Siden hentes med id som cursor: rækkerne efter :afterId i id-rækkefølge.
    private static final String FIND_PAGE_SQL = """
            SELECT sellers.id,
                   sellers.name,
                   sellers.description,
                   (SELECT round(avg(seller_reviews.rating), 2)
                      FROM seller_reviews
                     WHERE seller_reviews.seller_id = sellers.id) AS average_rating,
                   (SELECT count(*)
                      FROM seller_reviews
                     WHERE seller_reviews.seller_id = sellers.id) AS review_count
              FROM sellers
             WHERE (sellers.name ILIKE :searchPattern ESCAPE '!'
                    OR sellers.description ILIKE :searchPattern ESCAPE '!')
               AND sellers.id > :afterId
             ORDER BY sellers.id
             LIMIT :rowLimit
            """;

    private static final String COUNT_SQL = """
            SELECT count(*)
              FROM sellers
             WHERE sellers.name ILIKE :searchPattern ESCAPE '!'
                OR sellers.description ILIKE :searchPattern ESCAPE '!'
            """;

    private static final String FIND_BY_IDS_SQL = """
            SELECT sellers.id,
                   sellers.name,
                   sellers.description,
                   (SELECT round(avg(seller_reviews.rating), 2)
                      FROM seller_reviews
                     WHERE seller_reviews.seller_id = sellers.id) AS average_rating,
                   (SELECT count(*)
                      FROM seller_reviews
                     WHERE seller_reviews.seller_id = sellers.id) AS review_count
              FROM sellers
             WHERE sellers.id IN (:sellerIds)
            """;

    private static final String EXISTS_SQL = """
            SELECT EXISTS (SELECT 1 FROM sellers WHERE id = :sellerId)
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public SellerRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Henter én side af sælgere, der matcher søgningen, plus én ekstra række hvis der er flere
    public List<Seller> findPage(PageRequest pageRequest) {
        return jdbcClient.sql(FIND_PAGE_SQL)
                .param("searchPattern", pageRequest.searchPattern())
                .param("afterId", pageRequest.afterId())
                .param("rowLimit", pageRequest.rowLimit())
                .query(this::mapSeller)
                .list();
    }

    // Tæller alle sælgere, der matcher søgningen
    public int count(String searchPattern) {
        return jdbcClient.sql(COUNT_SQL)
                .param("searchPattern", searchPattern)
                .query(Integer.class)
                .single();
    }

    // Henter sælgerne med de givne id'er i én forespørgsel
    public List<Seller> findByIds(Collection<Long> sellerIds) {
        if (sellerIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(FIND_BY_IDS_SQL)
                .param("sellerIds", sellerIds)
                .query(this::mapSeller)
                .list();
    }

    // Fortæller, om der findes en sælger med det givne id
    public boolean existsById(long sellerId) {
        return jdbcClient.sql(EXISTS_SQL)
                .param("sellerId", sellerId)
                .query(Boolean.class)
                .single();
    }

    // Oversætter en række fra databasen til en sælger
    private Seller mapSeller(ResultSet resultSet, int rowNumber) throws SQLException {
        BigDecimal averageRating = resultSet.getBigDecimal("average_rating");
        return new Seller(
                resultSet.getLong("id"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                averageRating == null ? null : averageRating.doubleValue(),
                resultSet.getInt("review_count"));
    }
}
