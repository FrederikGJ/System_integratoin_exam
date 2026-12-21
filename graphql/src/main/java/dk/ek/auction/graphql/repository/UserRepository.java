package dk.ek.auction.graphql.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final String FIND_CREDENTIALS_BY_USERNAME_SQL = """
            SELECT id, username, password_hash
              FROM users
             WHERE username = :username
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public UserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Finder en bruger og brugerens password-hash ud fra brugernavnet
    public Optional<UserCredentials> findCredentialsByUsername(String username) {
        return jdbcClient.sql(FIND_CREDENTIALS_BY_USERNAME_SQL)
                .param("username", username)
                .query(this::mapUserCredentials)
                .optional();
    }

    // Oversætter en række fra databasen til en bruger med password-hash
    private UserCredentials mapUserCredentials(ResultSet resultSet, int rowNumber) throws SQLException {
        return new UserCredentials(
                resultSet.getLong("id"),
                resultSet.getString("username"),
                resultSet.getString("password_hash"));
    }
}
