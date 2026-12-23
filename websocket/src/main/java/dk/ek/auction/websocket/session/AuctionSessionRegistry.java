package dk.ek.auction.websocket.session;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

// Holder styr på åbne forbindelser, og hvilken auktion hver forbindelse følger
@Component
public class AuctionSessionRegistry {

    private static final int SEND_TIME_LIMIT_MILLISECONDS = 10_000;
    private static final int SEND_BUFFER_SIZE_LIMIT_BYTES = 64 * 1024;

    private final Map<String, WebSocketSession> sessionsById = new ConcurrentHashMap<>();
    private final Map<String, Participation> participationsBySessionId = new ConcurrentHashMap<>();
    private final Map<Long, Set<String>> sessionIdsByAuctionId = new ConcurrentHashMap<>();

    // Registrerer en ny forbindelse og pakker den ind, så flere tråde kan skrive til den uden at blande beskeder
    public void register(WebSocketSession session) {
        WebSocketSession threadSafeSession = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MILLISECONDS, SEND_BUFFER_SIZE_LIMIT_BYTES);
        sessionsById.put(session.getId(), threadSafeSession);
    }

    // Fjerner en lukket forbindelse fra registeret og fra den auktion, den fulgte
    public synchronized void unregister(String sessionId) {
        leaveCurrentAuction(sessionId);
        sessionsById.remove(sessionId);
    }

    // Tilmelder en forbindelse til en auktion og framelder den fra en eventuel tidligere auktion
    public synchronized void join(String sessionId, long auctionId, long bidderId) {
        if (!sessionsById.containsKey(sessionId)) {
            return;
        }
        leaveCurrentAuction(sessionId);
        participationsBySessionId.put(sessionId, new Participation(auctionId, bidderId));
        sessionIdsByAuctionId.computeIfAbsent(auctionId, unusedAuctionId -> ConcurrentHashMap.newKeySet()).add(sessionId);
    }

    // Finder den auktion og budgiver, som forbindelsen har joinet
    public Optional<Participation> findParticipation(String sessionId) {
        return Optional.ofNullable(participationsBySessionId.get(sessionId));
    }

    // Finder den trådsikre udgave af en forbindelse
    public Optional<WebSocketSession> findSession(String sessionId) {
        return Optional.ofNullable(sessionsById.get(sessionId));
    }

    // Finder alle forbindelser, der følger en auktion
    public List<WebSocketSession> findSessionsFollowing(long auctionId) {
        Set<String> sessionIds = sessionIdsByAuctionId.getOrDefault(auctionId, Set.of());
        return sessionIds.stream()
                .map(sessionsById::get)
                .filter(Objects::nonNull)
                .toList();
    }

    // Framelder forbindelsen fra den auktion, den følger, hvis den følger en
    private void leaveCurrentAuction(String sessionId) {
        Participation previousParticipation = participationsBySessionId.remove(sessionId);
        if (previousParticipation == null) {
            return;
        }
        Set<String> sessionIds = sessionIdsByAuctionId.get(previousParticipation.auctionId());
        if (sessionIds == null) {
            return;
        }
        sessionIds.remove(sessionId);
        if (sessionIds.isEmpty()) {
            sessionIdsByAuctionId.remove(previousParticipation.auctionId());
        }
    }
}
