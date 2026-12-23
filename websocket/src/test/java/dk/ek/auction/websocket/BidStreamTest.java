package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

// Bidirectional streaming: JOIN_AUCTION og PLACE_BID ind, BID_PLACED ud til alle på auktionen
class BidStreamTest extends IntegrationTestBase {

    // P2: JOIN_AUCTION bekræftes med auktionens aktuelle pris
    @Test
    @DisplayName("P2: JOIN_AUCTION giver JOINED med aktuel pris")
    void joinAuctionReturnsJoinedWithCurrentPrice() {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait(joinAuctionMessage("r1", 1, 2));

            assertThat(reply.get("type").stringValue()).isEqualTo("JOINED");
            assertThat(reply.get("requestId").stringValue()).isEqualTo("r1");
            assertThat(reply.get("auction").get("id").longValue()).isEqualTo(1);
            assertThat(reply.get("auction").get("currentPrice").longValue()).isEqualTo(145000);
        }
    }

    // P3: et gyldigt bud sendes til alle, der har joinet auktionen, også afsenderen
    @Test
    @DisplayName("P3: A og B joiner, A byder gyldigt, og begge modtager BID_PLACED")
    void validBidIsBroadcastToAllParticipants() {
        try (WebSocketTestClient clientA = connect(); WebSocketTestClient clientB = connect()) {
            clientA.sendAndAwait(joinAuctionMessage("a1", 1, 1));
            clientB.sendAndAwait(joinAuctionMessage("b1", 1, 2));

            clientA.send(placeBidMessage("a2", 150000));

            for (JsonNode event : List.of(clientA.awaitMessage(), clientB.awaitMessage())) {
                assertThat(event.get("type").stringValue()).isEqualTo("BID_PLACED");
                assertThat(event.get("auctionId").longValue()).isEqualTo(1);
                assertThat(event.get("bidId").longValue()).isEqualTo(6);
                assertThat(event.get("bidderId").longValue()).isEqualTo(1);
                assertThat(event.get("bidderName").stringValue()).isEqualTo("anna");
                assertThat(event.get("amount").longValue()).isEqualTo(150000);
                assertThat(event.get("placedAt").stringValue()).isNotBlank();
            }
        }
    }

    // P4: buddet er gemt i databasen, så en ny GET_AUCTION viser den nye pris og et bud mere
    @Test
    @DisplayName("P4: GET_AUCTION efter et bud viser opdateret currentPrice og bidCount")
    void acceptedBidIsStoredInDatabase() {
        try (WebSocketTestClient client = connect()) {
            client.sendAndAwait(joinAuctionMessage("r1", 1, 1));
            client.sendAndAwait(placeBidMessage("r2", 150000));

            JsonNode auction = client.sendAndAwait(getAuctionMessage("r3", 1)).get("auction");

            assertThat(auction.get("currentPrice").longValue()).isEqualTo(150000);
            assertThat(auction.get("minimumNextBid").longValue()).isEqualTo(155000);
            assertThat(auction.get("highestBidderName").stringValue()).isEqualTo("anna");
            assertThat(auction.get("bidCount").longValue()).isEqualTo(3);
            assertThat(countBids(1)).isEqualTo(3);
        }
    }

    // Det første bud på en auktion uden bud skal mindst være startprisen
    @Test
    @DisplayName("Første bud skal mindst være startprisen")
    void firstBidMustBeAtLeastStartingPrice() {
        try (WebSocketTestClient client = connect()) {
            client.sendAndAwait(joinAuctionMessage("r1", 2, 1));

            JsonNode tooLowReply = client.sendAndAwait(placeBidMessage("r2", 249999));
            JsonNode acceptedReply = client.sendAndAwait(placeBidMessage("r3", 250000));

            assertError(tooLowReply, "BID_TOO_LOW", "r2");
            assertThat(acceptedReply.get("type").stringValue()).isEqualTo("BID_PLACED");
            assertThat(acceptedReply.get("amount").longValue()).isEqualTo(250000);
        }
    }

    // Bud sendes kun til dem, der følger auktionen. En ny JOIN_AUCTION flytter forbindelsen til en anden auktion
    @Test
    @DisplayName("BID_PLACED sendes kun til dem, der følger auktionen")
    void bidIsOnlyBroadcastToParticipantsOfSameAuction() {
        try (WebSocketTestClient clientA = connect(); WebSocketTestClient clientB = connect()) {
            clientA.sendAndAwait(joinAuctionMessage("a1", 1, 1));
            clientB.sendAndAwait(joinAuctionMessage("b1", 1, 2));
            clientB.sendAndAwait(joinAuctionMessage("b2", 2, 2));

            JsonNode eventForA = clientA.sendAndAwait(placeBidMessage("a2", 150000));

            assertThat(eventForA.get("type").stringValue()).isEqualTo("BID_PLACED");
            clientB.expectNoMessage();
        }
    }

    // N5: der kan ikke bydes, før forbindelsen har joinet en auktion
    @Test
    @DisplayName("N5: PLACE_BID uden JOIN_AUCTION giver NOT_JOINED")
    void placeBidWithoutJoinReturnsNotJoined() {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait(placeBidMessage("r1", 150000));

            assertError(reply, "NOT_JOINED", "r1");
            assertThat(countBids(1)).isEqualTo(2);
        }
    }

    // N6: et for lavt bud afvises, og kun afsenderen får fejlen
    @Test
    @DisplayName("N6: for lavt bud giver BID_TOO_LOW, og kun afsenderen får beskeden")
    void tooLowBidIsRejectedAndOnlySenderIsTold() {
        try (WebSocketTestClient clientA = connect(); WebSocketTestClient clientB = connect()) {
            clientA.sendAndAwait(joinAuctionMessage("a1", 1, 1));
            clientB.sendAndAwait(joinAuctionMessage("b1", 1, 2));

            JsonNode reply = clientB.sendAndAwait(placeBidMessage("b2", 149999));

            assertError(reply, "BID_TOO_LOW", "b2");
            assertThat(reply.get("message").stringValue()).contains("150000");
            clientA.expectNoMessage();
            assertThat(countBids(1)).isEqualTo(2);
        }
    }

    // N7: der kan ikke bydes på en lukket auktion (3) eller en auktion, der ikke er startet (4)
    @Test
    @DisplayName("N7: bud på lukket og på ikke-startet auktion giver AUCTION_NOT_OPEN")
    void bidOnClosedOrUpcomingAuctionReturnsAuctionNotOpen() {
        try (WebSocketTestClient client = connect()) {
            client.sendAndAwait(joinAuctionMessage("r1", 3, 2));
            JsonNode closedReply = client.sendAndAwait(placeBidMessage("r2", 500000));
            client.sendAndAwait(joinAuctionMessage("r3", 4, 2));
            JsonNode upcomingReply = client.sendAndAwait(placeBidMessage("r4", 500000));

            assertError(closedReply, "AUCTION_NOT_OPEN", "r2");
            assertError(upcomingReply, "AUCTION_NOT_OPEN", "r4");
            assertThat(countBids(3)).isEqualTo(3);
            assertThat(countBids(4)).isZero();
        }
    }

    // N9: JOIN_AUCTION kræver, at både budgiveren og auktionen findes
    @Test
    @DisplayName("N9: JOIN_AUCTION med ukendt budgiver giver BIDDER_NOT_FOUND")
    void joinWithUnknownBidderOrAuctionIsRejected() {
        try (WebSocketTestClient client = connect()) {
            JsonNode unknownBidderReply = client.sendAndAwait(joinAuctionMessage("r1", 1, 999));
            JsonNode unknownAuctionReply = client.sendAndAwait(joinAuctionMessage("r2", 9999, 1));
            JsonNode bidReply = client.sendAndAwait(placeBidMessage("r3", 150000));

            assertError(unknownBidderReply, "BIDDER_NOT_FOUND", "r1");
            assertError(unknownAuctionReply, "AUCTION_NOT_FOUND", "r2");
            assertError(bidReply, "NOT_JOINED", "r3");
        }
    }

    // N12: når to klienter byder samme beløb på samme tid, bliver præcis ét af buddene accepteret i hver runde
    @Test
    @DisplayName("N12: to klienter byder samme beløb samtidig, og præcis ét bud accepteres")
    void simultaneousBidsOfSameAmountAcceptExactlyOne() {
        int roundCount = 10;
        List<JsonNode> rejections = new ArrayList<>();
        try (WebSocketTestClient clientA = connect(); WebSocketTestClient clientB = connect()) {
            clientA.sendAndAwait(joinAuctionMessage("a-join", 1, 1));
            clientB.sendAndAwait(joinAuctionMessage("b-join", 1, 2));

            for (int round = 0; round < roundCount; round++) {
                long amount = 150000 + round * 5000L;
                CompletableFuture.allOf(
                        clientA.sendWithoutWaiting(placeBidMessage("a-" + round, amount)),
                        clientB.sendWithoutWaiting(placeBidMessage("b-" + round, amount))).join();
                awaitBidPlaced(clientA, amount, rejections);
                awaitBidPlaced(clientB, amount, rejections);
            }
            rejections.addAll(clientA.drainMessages());
            rejections.addAll(clientB.drainMessages());
        }

        assertThat(rejections).hasSize(roundCount);
        assertThat(rejections).allSatisfy(rejection -> assertThat(rejection.get("code").stringValue()).isEqualTo("BID_TOO_LOW"));
        assertThat(countBids(1)).isEqualTo(2 + roundCount);
    }

    // Læser klientens beskeder, indtil BID_PLACED for beløbet er modtaget, og gemmer afvisninger undervejs
    private void awaitBidPlaced(WebSocketTestClient client, long amount, List<JsonNode> rejections) {
        while (true) {
            JsonNode message = client.awaitMessage();
            if (message.get("type").stringValue().equals("BID_PLACED")) {
                assertThat(message.get("amount").longValue()).isEqualTo(amount);
                return;
            }
            rejections.add(message);
        }
    }
}
