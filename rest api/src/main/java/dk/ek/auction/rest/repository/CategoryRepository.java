package dk.ek.auction.rest.repository;

import dk.ek.auction.rest.model.Category;
import dk.ek.auction.rest.model.PageQuery;
import dk.ek.auction.rest.model.PageResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class CategoryRepository {
    private final JdbcClient jdbcClient;

    // Modtager databaseklienten
    public CategoryRepository(JdbcClient jdbcClient) { this.jdbcClient = jdbcClient; }

    // Finder et udsnit af matchende rækker
    public PageResult<Category> findAll(PageQuery query) {
        List<Category> content = jdbcClient.sql("""
                SELECT id, name, description FROM rest.categories
                WHERE :search = '' OR POSITION(LOWER(:search) IN LOWER(name || ' ' || description)) > 0
                ORDER BY id LIMIT :size OFFSET :offset
                """).param("search", query.search()).param("size", query.size())
                .param("offset", query.offset()).query(this::mapRow).list();
        long total = jdbcClient.sql("""
                SELECT COUNT(*) FROM rest.categories
                WHERE :search = '' OR POSITION(LOWER(:search) IN LOWER(name || ' ' || description)) > 0
                """).param("search", query.search()).query(Long.class).single();
        return new PageResult<>(content, query, total);
    }

    // Finder en enkelt række ud fra ID
    public Optional<Category> findById(long id) {
        return jdbcClient.sql("SELECT id, name, description FROM rest.categories WHERE id = :id")
                .param("id", id).query(this::mapRow).optional();
    }

    // Konverterer databaserækken til en model
    private Category mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Category(resultSet.getLong("id"), resultSet.getString("name"), resultSet.getString("description"));
    }
}
