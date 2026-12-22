package dk.ek.auction.soap.sharding;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;

@Component
public class ShardRouter {

    private final List<DataSource> dataSources;
    private final List<JdbcClient> jdbcClients;

    // Registrerer de tre shards i den korrekte rækkefølge
    public ShardRouter(
            @Qualifier("shard0DataSource") DataSource shard0,
            @Qualifier("shard1DataSource") DataSource shard1,
            @Qualifier("shard2DataSource") DataSource shard2
    ) {
        this.dataSources = List.of(shard0, shard1, shard2);

        this.jdbcClients = dataSources.stream()
                .map(JdbcClient::create)
                .toList();
    }

    // Beregner brugerens shard ved hjælp af modulo
    public int getShardId(long userId) {
        if (userId <= 0) {
            throw new IllegalArgumentException(
                    "Bruger-ID skal være positivt"
            );
        }

        return Math.floorMod(userId, dataSources.size());
    }

    // Henter JDBC-klienten til brugerens shard
    public JdbcClient getJdbcClientForUser(long userId) {
        return getJdbcClientForShard(getShardId(userId));
    }

    // Henter JDBC-klienten til en specifik shard
    public JdbcClient getJdbcClientForShard(int shardId) {
        return jdbcClients.get(shardId);
    }

    // Henter databaseforbindelsen til en specifik shard
    public DataSource getDataSourceForShard(int shardId) {
        return dataSources.get(shardId);
    }

    // Returnerer antallet af tilgængelige shards
    public int getShardCount() {
        return dataSources.size();
    }
}