package dk.ek.auction.soap.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class EtlDataSourceConfig {

    // Opretter databaseforbindelsen til shard 0
    @Bean(defaultCandidate = false, destroyMethod = "close")
    @Qualifier("shard0DataSource")
    public HikariDataSource shard0DataSource(Environment environment) {
        return createDataSource("Shard-0", "shard-0-url", environment);
    }

    // Opretter databaseforbindelsen til shard 1
    @Bean(defaultCandidate = false, destroyMethod = "close")
    @Qualifier("shard1DataSource")
    public HikariDataSource shard1DataSource(Environment environment) {
        return createDataSource("Shard-1", "shard-1-url", environment);
    }

    // Opretter databaseforbindelsen til shard 2
    @Bean(defaultCandidate = false, destroyMethod = "close")
    @Qualifier("shard2DataSource")
    public HikariDataSource shard2DataSource(Environment environment) {
        return createDataSource("Shard-2", "shard-2-url", environment);
    }

    // Opretter forbindelsen til statistikdatabasen
    @Bean(defaultCandidate = false, destroyMethod = "close")
    @Qualifier("statsDataSource")
    public HikariDataSource statsDataSource(Environment environment) {
        return createDataSource("Statistics", "stats-url", environment);
    }

    // Konfigurerer en separat connection pool til databasen
    private HikariDataSource createDataSource(
            String poolName,
            String urlProperty,
            Environment environment
    ) {
        String prefix = "soap.etl.datasource.";

        HikariConfig config = new HikariConfig();

        config.setPoolName(poolName);
        config.setJdbcUrl(
                environment.getRequiredProperty(prefix + urlProperty)
        );
        config.setUsername(
                environment.getRequiredProperty(prefix + "username")
        );
        config.setPassword(
                environment.getRequiredProperty(prefix + "password")
        );

        config.setMaximumPoolSize(5);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(5000);
        config.setInitializationFailTimeout(5000);

        return new HikariDataSource(config);
    }
}
