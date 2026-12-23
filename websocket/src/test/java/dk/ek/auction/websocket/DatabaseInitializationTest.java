package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// SQL-filerne, som API'et kører ved opstart: eget schema, intet i public, og sikre at køre igen
class DatabaseInitializationTest extends IntegrationTestBase {

    // API'et opretter kun tabeller i sit eget schema og aldrig i public
    @Test
    @DisplayName("Tabellerne ligger i schemaet websocket, og public er tomt")
    void tablesAreCreatedInWebsocketSchemaOnly() {
        List<String> websocketTables = findTableNames("websocket");
        List<String> publicTables = findTableNames("public");

        assertThat(websocketTables).containsExactly("auctions", "bidders", "bids");
        assertThat(publicTables).isEmpty();
    }

    // En genstart kører SQL-filerne igen. Det må hverken slette nye bud, nulstille prisen eller lave dubletter
    @Test
    @DisplayName("SQL-filerne kan køres igen uden at ændre data")
    void runningScriptsAgainKeepsExistingData() {
        try (WebSocketTestClient client = connect()) {
            client.sendAndAwait(joinAuctionMessage("r1", 1, 1));
            client.sendAndAwait(placeBidMessage("r2", 150000));

            runDatabaseScripts();

            assertThat(countBids(1)).isEqualTo(3);
            assertThat(jdbcClient.sql("SELECT count(*) FROM bidders").query(Long.class).single()).isEqualTo(4);
            assertThat(jdbcClient.sql("SELECT count(*) FROM auctions").query(Long.class).single()).isEqualTo(4);
            assertThat(client.sendAndAwait(getAuctionMessage("r3", 1)).get("auction").get("currentPrice").longValue())
                    .isEqualTo(150000);
            assertThat(client.sendAndAwait(placeBidMessage("r4", 155000)).get("bidId").longValue()).isEqualTo(7);
        }
    }

    // Finder navnene på tabellerne i et schema i alfabetisk rækkefølge
    private List<String> findTableNames(String schemaName) {
        return jdbcClient.sql("SELECT tablename FROM pg_tables WHERE schemaname = :schemaName ORDER BY tablename")
                .param("schemaName", schemaName)
                .query(String.class)
                .list();
    }
}
