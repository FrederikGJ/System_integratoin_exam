package dk.ek.auction.rest.repository;

import dk.ek.auction.rest.model.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class ItemRepository {
    private final JdbcClient jdbcClient;
    private static final String COLUMNS = "id, seller_id, category_id, title, description, starting_price_ore, created_at, updated_at";

    // Modtager databaseklienten
    public ItemRepository(JdbcClient jdbcClient) { this.jdbcClient = jdbcClient; }

    // Finder aktive varer med søgning og paginering
    public PageResult<Item> findAll(PageQuery query) {
        List<Item> content = jdbcClient.sql("SELECT " + COLUMNS + """
                 FROM rest.items WHERE active AND
                (:search = '' OR POSITION(LOWER(:search) IN LOWER(title || ' ' || description)) > 0)
                ORDER BY id LIMIT :size OFFSET :offset
                """).param("search", query.search()).param("size", query.size())
                .param("offset", query.offset()).query(this::mapRow).list();
        long total = jdbcClient.sql("""
                SELECT COUNT(*) FROM rest.items WHERE active AND
                (:search = '' OR POSITION(LOWER(:search) IN LOWER(title || ' ' || description)) > 0)
                """).param("search", query.search()).query(Long.class).single();
        return new PageResult<>(content, query, total);
    }

    // Henter en aktiv vare ud fra ID
    public Optional<Item> findById(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM rest.items WHERE id = :id AND active")
                .param("id", id).query(this::mapRow).optional();
    }

    // Opretter en vare med den autentificerede sælger
    public Item create(long sellerId, ItemRequest request) {
        return jdbcClient.sql("""
                INSERT INTO rest.items (seller_id, category_id, title, description, starting_price_ore)
                VALUES (:sellerId, :categoryId, :title, :description, :startingPriceOre)
                RETURNING
                """ + COLUMNS).param("sellerId", sellerId).param("categoryId", request.categoryId())
                .param("title", request.title()).param("description", request.description())
                .param("startingPriceOre", request.startingPriceOre()).query(this::mapRow).single();
    }

    // Opdaterer kun en aktiv vare som tilhører sælgeren
    public Optional<Item> update(long id, long sellerId, ItemRequest request) {
        return jdbcClient.sql("""
                UPDATE rest.items SET category_id = :categoryId, title = :title,
                description = :description, starting_price_ore = :startingPriceOre,
                updated_at = CURRENT_TIMESTAMP
                WHERE id = :id AND seller_id = :sellerId AND active
                RETURNING
                """ + COLUMNS).param("id", id).param("sellerId", sellerId)
                .param("categoryId", request.categoryId()).param("title", request.title())
                .param("description", request.description()).param("startingPriceOre", request.startingPriceOre())
                .query(this::mapRow).optional();
    }

    // Deaktiverer en vare uden at slette historiske referencer
    public boolean delete(long id, long sellerId) {
        return jdbcClient.sql("""
                UPDATE rest.items SET active = FALSE, updated_at = CURRENT_TIMESTAMP
                WHERE id = :id AND seller_id = :sellerId AND active
                """).param("id", id).param("sellerId", sellerId).update() == 1;
    }

    // Konverterer en databaserække til en vare
    private Item mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Item(resultSet.getLong("id"), resultSet.getLong("seller_id"),
                resultSet.getLong("category_id"), resultSet.getString("title"),
                resultSet.getString("description"), resultSet.getLong("starting_price_ore"),
                resultSet.getObject("created_at", OffsetDateTime.class),
                resultSet.getObject("updated_at", OffsetDateTime.class));
    }
}
