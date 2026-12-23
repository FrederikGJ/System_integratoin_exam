package dk.ek.auction.graphql.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import dk.ek.auction.graphql.model.SellerReview;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SellerReviewRepository {

    private static final String FIND_BY_SELLER_IDS_SQL = """
            SELECT seller_reviews.id,
                   seller_reviews.seller_id,
                   users.username AS author_name,
                   seller_reviews.rating,
                   seller_reviews.comment,
                   seller_reviews.created_at
              FROM seller_reviews
              JOIN users ON users.id = seller_reviews.author_id
             WHERE seller_reviews.seller_id IN (:sellerIds)
             ORDER BY seller_reviews.created_at, seller_reviews.id
            """;

    // Ét atomart INSERT: har brugeren allerede anmeldt sælgeren, indsættes ingenting, og der kommer ingen række
    // tilbage. Derfor kan to samtidige kald ikke give den samme bruger to anmeldelser af samme sælger.
    private static final String INSERT_IF_ABSENT_SQL = """
            WITH inserted_review AS (
                INSERT INTO seller_reviews (seller_id, author_id, rating, comment)
                VALUES (:sellerId, :authorId, :rating, :comment)
                ON CONFLICT (seller_id, author_id) DO NOTHING
                RETURNING id, seller_id, author_id, rating, comment, created_at
            )
            SELECT inserted_review.id,
                   inserted_review.seller_id,
                   users.username AS author_name,
                   inserted_review.rating,
                   inserted_review.comment,
                   inserted_review.created_at
              FROM inserted_review
              JOIN users ON users.id = inserted_review.author_id
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public SellerReviewRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Henter anmeldelserne af de givne sælgere i én forespørgsel med den ældste først
    public List<SellerReview> findBySellerIds(Collection<Long> sellerIds) {
        if (sellerIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(FIND_BY_SELLER_IDS_SQL)
                .param("sellerIds", sellerIds)
                .query(this::mapSellerReview)
                .list();
    }

    // Gemmer en anmeldelse og returnerer den, eller ingenting hvis brugeren allerede har anmeldt sælgeren
    public Optional<SellerReview> insertIfAbsent(long sellerId, long authorId, int rating, String comment) {
        return jdbcClient.sql(INSERT_IF_ABSENT_SQL)
                .param("sellerId", sellerId)
                .param("authorId", authorId)
                .param("rating", rating)
                .param("comment", comment)
                .query(this::mapSellerReview)
                .optional();
    }

    // Oversætter en række fra databasen til en anmeldelse
    private SellerReview mapSellerReview(ResultSet resultSet, int rowNumber) throws SQLException {
        return new SellerReview(
                resultSet.getLong("id"),
                resultSet.getLong("seller_id"),
                resultSet.getString("author_name"),
                resultSet.getInt("rating"),
                resultSet.getString("comment"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
