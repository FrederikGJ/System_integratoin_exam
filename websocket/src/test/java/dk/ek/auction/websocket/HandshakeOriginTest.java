package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.net.http.WebSocketHandshakeException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

// Origin-whitelisten på handshaket, som beskytter mod Cross-Site WebSocket Hijacking
class HandshakeOriginTest extends IntegrationTestBase {

    private static final int HTTP_STATUS_FORBIDDEN = 403;

    // P5: klienter uden Origin-header er ikke browsere og får lov at forbinde
    @Test
    @DisplayName("P5: handshake uden Origin opretter forbindelsen")
    void handshakeWithoutOriginIsAccepted() {
        try (WebSocketTestClient client = WebSocketTestClient.connect(biddingEndpoint(), null)) {
            JsonNode reply = client.sendAndAwait(getAuctionMessage("r1", 1));

            assertThat(reply.get("type").stringValue()).isEqualTo("AUCTION");
        }
    }

    // P5: en origin, der står på whitelisten, får lov at forbinde
    @Test
    @DisplayName("P5: handshake med tilladt Origin opretter forbindelsen")
    void handshakeWithAllowedOriginIsAccepted() {
        try (WebSocketTestClient client = WebSocketTestClient.connect(biddingEndpoint(), ALLOWED_ORIGIN)) {
            JsonNode reply = client.sendAndAwait(getAuctionMessage("r1", 1));

            assertThat(reply.get("type").stringValue()).isEqualTo("AUCTION");
        }
    }

    // N11: en origin uden for whitelisten afvises med HTTP 403, før der oprettes en forbindelse
    @ParameterizedTest(name = "N11: handshake med Origin {0} giver HTTP 403")
    @ValueSource(strings = {"https://evil.example", "http://auktion.example", "https://auktion.example.evil.example", "null"})
    void handshakeWithForeignOriginIsRejected(String foreignOrigin) {
        Throwable failure = catchThrowable(() -> WebSocketTestClient.connect(biddingEndpoint(), foreignOrigin));

        assertThat(failure).hasCauseInstanceOf(WebSocketHandshakeException.class);
        WebSocketHandshakeException handshakeException = (WebSocketHandshakeException) failure.getCause();
        assertThat(handshakeException.getResponse().statusCode()).isEqualTo(HTTP_STATUS_FORBIDDEN);
    }
}
