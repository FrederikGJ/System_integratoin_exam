package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// En lille WebSocket-klient til testene, bygget på JDK'ens indbyggede klient
final class WebSocketTestClient implements WebSocket.Listener, AutoCloseable {

    private static final Duration MESSAGE_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration SILENCE_PERIOD = Duration.ofMillis(400);
    private static final JsonMapper JSON_MAPPER = JsonMapper.shared();

    private final BlockingQueue<String> receivedMessages = new LinkedBlockingQueue<>();
    private final CompletableFuture<Integer> closeStatusCode = new CompletableFuture<>();
    private final StringBuilder partialMessage = new StringBuilder();
    private WebSocket webSocket;

    // Opretter en klient uden forbindelse. Bruges kun af connect
    private WebSocketTestClient() {
    }

    // Åbner en forbindelse til endpointet. Origin-headeren sendes kun, hvis origin ikke er null
    static WebSocketTestClient connect(URI endpoint, String origin) {
        WebSocketTestClient client = new WebSocketTestClient();
        WebSocket.Builder builder = HttpClient.newHttpClient().newWebSocketBuilder();
        if (origin != null) {
            builder.header("Origin", origin);
        }
        client.webSocket = builder.buildAsync(endpoint, client).join();
        return client;
    }

    // Sender en tekstbesked til serveren
    void send(String message) {
        webSocket.sendText(message, true).join();
    }

    // Sender en tekstbesked uden at vente på, at den er afsendt, så to klienter kan sende samtidig
    CompletableFuture<WebSocket> sendWithoutWaiting(String message) {
        return webSocket.sendText(message, true);
    }

    // Venter på næste besked fra serveren og fejler, hvis den ikke kommer inden for tidsfristen
    JsonNode awaitMessage() {
        try {
            String message = receivedMessages.poll(MESSAGE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            assertThat(message).as("besked fra serveren inden for %s", MESSAGE_TIMEOUT).isNotNull();
            return JSON_MAPPER.readTree(message);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Testen blev afbrudt, mens den ventede på en besked", exception);
        }
    }

    // Sender en besked og returnerer det næste svar fra serveren
    JsonNode sendAndAwait(String message) {
        send(message);
        return awaitMessage();
    }

    // Kontrollerer, at serveren ikke sender noget til denne klient i en kort periode
    void expectNoMessage() {
        try {
            String message = receivedMessages.poll(SILENCE_PERIOD.toMillis(), TimeUnit.MILLISECONDS);
            assertThat(message).as("uventet besked fra serveren").isNull();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Testen blev afbrudt, mens den ventede", exception);
        }
    }

    // Returnerer alle beskeder, der når at komme, indtil serveren har været stille i en kort periode
    List<JsonNode> drainMessages() {
        List<JsonNode> messages = new ArrayList<>();
        try {
            String message = receivedMessages.poll(SILENCE_PERIOD.toMillis(), TimeUnit.MILLISECONDS);
            while (message != null) {
                messages.add(JSON_MAPPER.readTree(message));
                message = receivedMessages.poll(SILENCE_PERIOD.toMillis(), TimeUnit.MILLISECONDS);
            }
            return messages;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Testen blev afbrudt, mens den ventede", exception);
        }
    }

    // Venter på, at serveren lukker forbindelsen, og returnerer lukkekoden
    int awaitCloseStatusCode() {
        return closeStatusCode.orTimeout(MESSAGE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS).join();
    }

    // Samler en besked, der kan komme i flere dele, og lægger den i køen, når den er hel
    @Override
    public CompletionStage<?> onText(WebSocket sendingWebSocket, CharSequence data, boolean isLastPart) {
        partialMessage.append(data);
        if (isLastPart) {
            receivedMessages.add(partialMessage.toString());
            partialMessage.setLength(0);
        }
        sendingWebSocket.request(1);
        return null;
    }

    // Gemmer lukkekoden, når serveren lukker forbindelsen
    @Override
    public CompletionStage<?> onClose(WebSocket closingWebSocket, int statusCode, String reason) {
        closeStatusCode.complete(statusCode);
        return null;
    }

    // Gemmer fejlen, hvis forbindelsen afbrydes uden en lukkekode
    @Override
    public void onError(WebSocket failingWebSocket, Throwable error) {
        closeStatusCode.completeExceptionally(error);
    }

    // Lukker forbindelsen, når testen er færdig
    @Override
    public void close() {
        if (!webSocket.isOutputClosed()) {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "").exceptionally(error -> null).join();
        }
    }
}
