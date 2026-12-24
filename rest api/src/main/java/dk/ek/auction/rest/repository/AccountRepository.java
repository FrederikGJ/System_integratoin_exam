package dk.ek.auction.rest.repository;

import dk.ek.auction.rest.model.Account;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public class AccountRepository {
    private final JdbcClient jdbcClient;

    // Modtager databaseklienten
    public AccountRepository(JdbcClient jdbcClient) { this.jdbcClient = jdbcClient; }

    // Henter loginoplysninger ud fra brugernavn
    public Optional<Account> findByUsername(String username) {
        return jdbcClient.sql("""
                SELECT user_id, username, password_hash FROM rest.accounts
                WHERE username = :username
                """).param("username", username)
                .query((resultSet, rowNumber) -> new Account(resultSet.getLong("user_id"),
                        resultSet.getString("username"), resultSet.getString("password_hash"))).optional();
    }
}
