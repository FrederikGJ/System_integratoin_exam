package dk.ek.auction.grpc.session;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

// Holder styr på, hvilken auktion og budgiver hver åben bud-stream følger
@Component
public class AuctionStreamRegistry {

    private final Map<BidStreamConnection, Participation> participationsByConnection = new ConcurrentHashMap<>();
    private final Map<Long, Set<BidStreamConnection>> connectionsByAuctionId = new ConcurrentHashMap<>();

    // Tilmelder en stream til en auktion og framelder den fra en eventuel tidligere auktion
    public synchronized void join(BidStreamConnection connection, long auctionId, long bidderId) {
        leaveCurrentAuction(connection);
        participationsByConnection.put(connection, new Participation(auctionId, bidderId));
        connectionsByAuctionId.computeIfAbsent(auctionId, unusedAuctionId -> ConcurrentHashMap.newKeySet()).add(connection);
    }

    // Fjerner en stream, der er lukket, fra den auktion, den fulgte
    public synchronized void unregister(BidStreamConnection connection) {
        leaveCurrentAuction(connection);
    }

    // Finder den auktion og budgiver, som streamen har joinet
    public Optional<Participation> findParticipation(BidStreamConnection connection) {
        return Optional.ofNullable(participationsByConnection.get(connection));
    }

    // Finder alle streams, der følger en auktion
    public List<BidStreamConnection> findConnectionsFollowing(long auctionId) {
        return List.copyOf(connectionsByAuctionId.getOrDefault(auctionId, Set.of()));
    }

    // Framelder streamen fra den auktion, den følger, hvis den følger en
    private void leaveCurrentAuction(BidStreamConnection connection) {
        Participation previousParticipation = participationsByConnection.remove(connection);
        if (previousParticipation == null) {
            return;
        }
        Set<BidStreamConnection> connections = connectionsByAuctionId.get(previousParticipation.auctionId());
        if (connections == null) {
            return;
        }
        connections.remove(connection);
        if (connections.isEmpty()) {
            connectionsByAuctionId.remove(previousParticipation.auctionId());
        }
    }
}
