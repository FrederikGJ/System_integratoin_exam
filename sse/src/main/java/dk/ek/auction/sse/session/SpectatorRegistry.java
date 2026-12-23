package dk.ek.auction.sse.session;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

// Holder styr på, hvilke tilskuere der følger hver auktion
@Component
public class SpectatorRegistry {

    private final Map<Long, Set<Spectator>> spectatorsByAuctionId = new ConcurrentHashMap<>();

    // Tilføjer en tilskuer til den auktion, tilskueren følger
    public void add(Spectator spectator) {
        spectatorsByAuctionId.compute(spectator.auctionId(), (auctionId, existingSpectators) -> {
            Set<Spectator> spectators = existingSpectators == null ? ConcurrentHashMap.newKeySet() : existingSpectators;
            spectators.add(spectator);
            return spectators;
        });
    }

    // Fjerner en tilskuer og glemmer auktionen, når den sidste tilskuer er væk
    public void remove(Spectator spectator) {
        spectatorsByAuctionId.computeIfPresent(spectator.auctionId(), (auctionId, spectators) -> {
            spectators.remove(spectator);
            return spectators.isEmpty() ? null : spectators;
        });
    }

    // Finder id'erne på de auktioner, der har mindst én tilskuer
    public Set<Long> findWatchedAuctionIds() {
        return Set.copyOf(spectatorsByAuctionId.keySet());
    }

    // Finder alle, der følger en auktion
    public List<Spectator> findSpectators(long auctionId) {
        return List.copyOf(spectatorsByAuctionId.getOrDefault(auctionId, Set.of()));
    }
}
