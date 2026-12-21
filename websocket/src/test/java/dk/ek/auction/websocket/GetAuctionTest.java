package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

// Unary-operationen GET_AUCTION: én forespørgsel giver præcis ét svar
class GetAuctionTest extends IntegrationTestBase {

    // P1: svaret har samme requestId og indeholder auktionens data fra seed
    @Test
    @DisplayName("P1: GET_AUCTION giver ét AUCTION-svar med samme requestId og data fra seed")
    void getAuctionReturnsOneReplyWithSeedData() {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait(getAuctionMessage("r1", 1));

            assertThat(reply.get("type").stringValue()).isEqualTo("AUCTION");
            assertThat(reply.get("requestId").stringValue()).isEqualTo("r1");
            JsonNode auction = reply.get("auction");
            assertThat(auction.get("id").longValue()).isEqualTo(1);
            assertThat(auction.get("title").stringValue()).isEqualTo("Teaktræsskænk fra 1960'erne");
            assertThat(auction.get("sellerName").stringValue()).isEqualTo("Retro Møbler");
            assertThat(auction.get("startingPrice").longValue()).isEqualTo(100000);
            assertThat(auction.get("minimumIncrement").longValue()).isEqualTo(5000);
            assertThat(auction.get("currentPrice").longValue()).isEqualTo(145000);
            assertThat(auction.get("minimumNextBid").longValue()).isEqualTo(150000);
            assertThat(auction.get("highestBidderName").stringValue()).isEqualTo("david");
            assertThat(auction.get("status").stringValue()).isEqualTo("OPEN");
            assertThat(auction.get("bidCount").longValue()).isEqualTo(2);
            client.expectNoMessage();
        }
    }

    // Status udledes af tidspunkterne: auktion 3 er lukket, og auktion 4 er ikke startet
    @Test
    @DisplayName("GET_AUCTION viser status CLOSED for auktion 3 og UPCOMING for auktion 4")
    void getAuctionDerivesStatusFromTimestamps() {
        try (WebSocketTestClient client = connect()) {
            JsonNode closedAuction = client.sendAndAwait(getAuctionMessage("r1", 3)).get("auction");
            JsonNode upcomingAuction = client.sendAndAwait(getAuctionMessage("r2", 4)).get("auction");

            assertThat(closedAuction.get("status").stringValue()).isEqualTo("CLOSED");
            assertThat(closedAuction.get("highestBidderName").stringValue()).isEqualTo("anna");
            assertThat(upcomingAuction.get("status").stringValue()).isEqualTo("UPCOMING");
            assertThat(upcomingAuction.get("highestBidderName").isNull()).isTrue();
        }
    }

    // N3: en auktion, der ikke findes, giver AUCTION_NOT_FOUND
    @Test
    @DisplayName("N3: GET_AUCTION med id 9999 giver AUCTION_NOT_FOUND")
    void getAuctionWithUnknownIdReturnsAuctionNotFound() {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait(getAuctionMessage("r1", 9999));

            assertError(reply, "AUCTION_NOT_FOUND", "r1");
        }
    }

    // N4: et forsøg på SQL injection afvises som ugyldig besked, og tabellen bids er uberørt
    @Test
    @DisplayName("N4: auctionId med SQL injection giver INVALID_MESSAGE, og tabellen bids findes stadig")
    void getAuctionWithSqlInjectionIsRejectedAndTableSurvives() {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait("""
                    {"type": "GET_AUCTION", "requestId": "r1", "auctionId": "1; DROP TABLE bids"}""");

            assertError(reply, "INVALID_MESSAGE", "r1");
            assertThat(countBids(1)).isEqualTo(2);
            assertThat(countBids(3)).isEqualTo(3);
        }
    }
}
