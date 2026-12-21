package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

// Validering af beskeder: alt, der ikke følger protokollen, afvises, før det når databasen eller andre klienter
class MessageValidationTest extends IntegrationTestBase {

    private static final int WEBSOCKET_CLOSE_CODE_MESSAGE_TOO_BIG = 1009;

    // N1: tekst, der ikke er et JSON-objekt, afvises uden at forbindelsen lukker
    @ParameterizedTest(name = "N1: \"{0}\" giver INVALID_MESSAGE")
    @ValueSource(strings = {"{not json", "", "[1, 2]", "\"tekst\"", "null", "42",
            "{\"type\": \"GET_AUCTION\", \"requestId\": \"r1\", \"auctionId\": 1} ekstra"})
    void invalidJsonReturnsInvalidMessage(String invalidMessage) {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait(invalidMessage);

            assertThat(reply.get("type").stringValue()).isEqualTo("ERROR");
            assertThat(reply.get("code").stringValue()).isEqualTo("INVALID_MESSAGE");
            assertThat(reply.get("requestId").isNull()).isTrue();
        }
    }

    // N2: en type, protokollen ikke kender, giver UNKNOWN_TYPE
    @Test
    @DisplayName("N2: ukendt type giver UNKNOWN_TYPE")
    void unknownTypeReturnsUnknownType() {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait("""
                    {"type": "DELETE_AUCTION", "requestId": "r1", "auctionId": 1}""");

            assertError(reply, "UNKNOWN_TYPE", "r1");
        }
    }

    // N8: beløbet skal være et positivt helt tal inden for den øvre grænse
    @ParameterizedTest(name = "N8: amount {0} giver INVALID_MESSAGE")
    @ValueSource(strings = {"-5", "0", "\"mange\"", "\"150000\"", "1.5", "null", "true", "1000000000001",
            "99999999999999999999"})
    void invalidAmountReturnsInvalidMessage(String invalidAmount) {
        try (WebSocketTestClient client = connect()) {
            client.sendAndAwait(joinAuctionMessage("r1", 1, 1));

            JsonNode reply = client.sendAndAwait("""
                    {"type": "PLACE_BID", "requestId": "r2", "amount": %s}""".formatted(invalidAmount));

            assertError(reply, "INVALID_MESSAGE", "r2");
            assertThat(countBids(1)).isEqualTo(2);
        }
    }

    // N10: et ukendt felt med et XSS-forsøg afvises, og teksten sendes hverken tilbage eller videre til andre
    @Test
    @DisplayName("N10: ekstra felt med <script> giver INVALID_MESSAGE og sendes ikke videre")
    void unknownFieldWithScriptIsRejectedAndNotForwarded() {
        try (WebSocketTestClient clientA = connect(); WebSocketTestClient clientB = connect()) {
            clientA.sendAndAwait(joinAuctionMessage("a1", 1, 1));
            clientB.sendAndAwait(joinAuctionMessage("b1", 1, 2));

            JsonNode reply = clientA.sendAndAwait("""
                    {"type": "PLACE_BID", "requestId": "a2", "amount": 150000, "comment": "<script>alert(1)</script>"}""");

            assertError(reply, "INVALID_MESSAGE", "a2");
            assertThat(reply.toString()).doesNotContain("script");
            clientB.expectNoMessage();
            assertThat(countBids(1)).isEqualTo(2);
        }
    }

    // Et requestId må kun bestå af bogstaver, tal, bindestreg og understreg, så klientens tekst aldrig gentages i svaret
    @ParameterizedTest(name = "requestId {0} giver INVALID_MESSAGE")
    @ValueSource(strings = {"\"<script>alert(1)</script>\"", "\"\"", "\"med mellemrum\"", "17", "null",
            "\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\""})
    void invalidRequestIdReturnsInvalidMessage(String invalidRequestId) {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait("""
                    {"type": "GET_AUCTION", "requestId": %s, "auctionId": 1}""".formatted(invalidRequestId));

            assertThat(reply.get("code").stringValue()).isEqualTo("INVALID_MESSAGE");
            assertThat(reply.get("requestId").isNull()).isTrue();
            assertThat(reply.toString()).doesNotContain("script");
        }
    }

    // Påkrævede felter må ikke mangle
    @ParameterizedTest(name = "{0} giver INVALID_MESSAGE")
    @ValueSource(strings = {
            "{\"requestId\": \"r1\", \"auctionId\": 1}",
            "{\"type\": \"GET_AUCTION\", \"auctionId\": 1}",
            "{\"type\": \"GET_AUCTION\", \"requestId\": \"r1\"}",
            "{\"type\": \"JOIN_AUCTION\", \"requestId\": \"r1\", \"auctionId\": 1}",
            "{\"type\": \"PLACE_BID\", \"requestId\": \"r1\"}",
            "{\"type\": 7, \"requestId\": \"r1\", \"auctionId\": 1}"})
    void missingRequiredFieldReturnsInvalidMessage(String incompleteMessage) {
        try (WebSocketTestClient client = connect()) {
            JsonNode reply = client.sendAndAwait(incompleteMessage);

            assertThat(reply.get("type").stringValue()).isEqualTo("ERROR");
            assertThat(reply.get("code").stringValue()).isEqualTo("INVALID_MESSAGE");
        }
    }

    // En fejl lukker ikke forbindelsen: den næste gyldige besked bliver besvaret som normalt
    @Test
    @DisplayName("Forbindelsen forbliver åben efter en ERROR-besked")
    void connectionStaysOpenAfterError() {
        try (WebSocketTestClient client = connect()) {
            JsonNode errorReply = client.sendAndAwait("{not json");
            JsonNode auctionReply = client.sendAndAwait(getAuctionMessage("r1", 1));

            assertThat(errorReply.get("type").stringValue()).isEqualTo("ERROR");
            assertThat(auctionReply.get("type").stringValue()).isEqualTo("AUCTION");
        }
    }

    // Beskeder over loftet for beskedstørrelse lukker forbindelsen med lukkekode 1009
    @Test
    @DisplayName("For stor besked lukker forbindelsen med kode 1009")
    void oversizedMessageClosesConnection() {
        try (WebSocketTestClient client = connect()) {
            String padding = "x".repeat(20_000);

            client.send("""
                    {"type": "GET_AUCTION", "requestId": "r1", "auctionId": 1, "padding": "%s"}""".formatted(padding));

            assertThat(client.awaitCloseStatusCode()).isEqualTo(WEBSOCKET_CLOSE_CODE_MESSAGE_TOO_BIG);
        }
    }
}
