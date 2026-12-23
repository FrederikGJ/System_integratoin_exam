package dk.ek.auction.rest.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "rest.demo.seed", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {
    private final JdbcClient jdbcClient;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    // Modtager databaseklienten og adgangskodekonfigurationen
    public DemoDataInitializer(JdbcClient jdbcClient, PasswordEncoder passwordEncoder,
                               @Value("${rest.demo.password}") String demoPassword) {
        this.jdbcClient = jdbcClient;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    // Opretter lokale demodata uden at overskrive eksisterende data
    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (demoPassword.length() < 12 || demoPassword.length() > 64) {
            throw new IllegalStateException("REST_DEMO_PASSWORD skal have 12-64 tegn");
        }
        createAccount(1, "anna");
        createAccount(2, "bo");
        createAccount(3, "clara");
        createAccount(4, "david");
        createAccount(5, "seller");
        jdbcClient.sql("""
                INSERT INTO rest.categories (id, name, description) VALUES
                (1, 'Elektronik', 'Computere og elektronik'),
                (2, 'Møbler', 'Møbler til hjemmet'),
                (3, 'Samleobjekter', 'Sjældne genstande')
                ON CONFLICT (id) DO NOTHING
                """).update();
        jdbcClient.sql("""
                INSERT INTO rest.sellers (id, display_name, description) VALUES
                (1, 'Anna', 'Privat sælger'),
                (4, 'David', 'Samler og sælger'),
                (5, 'Seller', 'Sælger af elektronik')
                ON CONFLICT (id) DO NOTHING
                """).update();
        jdbcClient.sql("""
                INSERT INTO rest.items (id, seller_id, category_id, title, description, starting_price_ore) VALUES
                (1, 5, 1, 'Laptop', 'Bærbar computer', 50000),
                (2, 4, 2, 'Stol', 'Klassisk stol', 25000),
                (3, 5, 1, 'Kamera', 'Digitalt kamera', 75000),
                (4, 1, 3, 'Møntsamling', 'Gamle mønter', 15000),
                (5, 4, 3, 'Maleri', 'Originalt maleri', 60000),
                (6, 1, 2, 'Bord', 'Spisebord i træ', 35000)
                ON CONFLICT (id) DO NOTHING
                """).update();
    }

    // Opretter en demokonto med et BCrypt-hash
    private void createAccount(long userId, String username) {
        if (Boolean.TRUE.equals(jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM rest.accounts WHERE user_id = :userId)")
                .param("userId", userId).query(Boolean.class).single())) {
            return;
        }
        jdbcClient.sql("""
                INSERT INTO rest.accounts (user_id, username, password_hash)
                VALUES (:userId, :username, :passwordHash) ON CONFLICT (user_id) DO NOTHING
                """).param("userId", userId).param("username", username)
                .param("passwordHash", passwordEncoder.encode(demoPassword)).update();
    }
}
