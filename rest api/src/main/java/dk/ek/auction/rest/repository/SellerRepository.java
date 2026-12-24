package dk.ek.auction.rest.repository;

import dk.ek.auction.rest.model.Seller;
import dk.ek.auction.rest.model.PageQuery;
import dk.ek.auction.rest.model.PageResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class SellerRepository {
    private final JdbcClient jdbcClient;

    // Modtager databaseklienten
    public SellerRepository(JdbcClient jdbcClient) { this.jdbcClient = jdbcClient; }

    // Finder et udsnit af matchende rækker
    public PageResult<Seller> findAll(PageQuery query) {
        List<Seller> content = jdbcClient.sql("""
                SELECT id, display_name, description FROM rest.sellers
                WHERE :search = '' OR POSITION(LOWER(:search) IN LOWER(display_name || ' ' || description)) > 0
                ORDER BY id LIMIT :size OFFSET :offset
                """).param("search", query.search()).param("size", query.size())
                .param("offset", query.offset()).query(this::mapRow).list();
        long total = jdbcClient.sql("""
                SELECT COUNT(*) FROM rest.sellers
                WHERE :search = '' OR POSITION(LOWER(:search) IN LOWER(display_name || ' ' || description)) > 0
                """).param("search", query.search()).query(Long.class).single();
        return new PageResult<>(content, query, total);
    }

    // Finder en enkelt række ud fra ID
    public Optional<Seller> findById(long id) {
        return jdbcClient.sql("SELECT id, display_name, description FROM rest.sellers WHERE id = :id")
                .param("id", id).query(this::mapRow).optional();
    }

    // Konverterer databaserækken til en model
    private Seller mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Seller(resultSet.getLong("id"), resultSet.getString("display_name"), resultSet.getString("description"));
    }
}
