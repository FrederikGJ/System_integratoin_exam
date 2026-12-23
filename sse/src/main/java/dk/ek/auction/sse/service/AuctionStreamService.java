package dk.ek.auction.sse.service;

import java.io.IOException;
import java.util.List;

import dk.ek.auction.sse.config.SseProperties;
import dk.ek.auction.sse.model.AuctionSnapshot;
import dk.ek.auction.sse.model.AuctionStatus;
import dk.ek.auction.sse.model.Countdown;
import dk.ek.auction.sse.model.PlacedBid;
import dk.ek.auction.sse.repository.AuctionRepository;
import dk.ek.auction.sse.session.Spectator;
import dk.ek.auction.sse.session.SpectatorRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

// Åbner streams til tilskuere og sender dem nye bud og nedtælling, så længe auktionen er i gang
@Service
public class AuctionStreamService {

    private static final Logger logger = LoggerFactory.getLogger(AuctionStreamService.class);

    private final AuctionRepository auctionRepository;
    private final SpectatorRegistry spectatorRegistry;
    private final SseProperties sseProperties;

    // Modtager databaseadgang, tilskuerregister og indstillinger fra Spring
    public AuctionStreamService(AuctionRepository auctionRepository, SpectatorRegistry spectatorRegistry,
            SseProperties sseProperties) {
        this.auctionRepository = auctionRepository;
        this.spectatorRegistry = spectatorRegistry;
        this.sseProperties = sseProperties;
    }

    // Åbner en stream, der starter med hele auktionen. Er auktionen slut, sendes resultatet, og streamen lukkes
    public Spectator openStream(long auctionId) throws IOException {
        AuctionSnapshot auction = auctionRepository.findSnapshot(auctionId).orElseThrow(AuctionNotFoundException::new);
        Spectator spectator = new Spectator(auction);
        spectator.whenClosed(() -> spectatorRegistry.remove(spectator));
        spectator.sendAuction(auction);
        if (auction.status() == AuctionStatus.CLOSED) {
            spectator.sendClosedAndFinish(auction);
        } else {
            spectatorRegistry.add(spectator);
        }
        return spectator;
    }

    // Opdaterer hvert sekund alle auktioner, der har tilskuere. Fejler én auktion, fortsætter de andre
    @Scheduled(fixedRateString = "${sse.update-interval}")
    public void updateAllSpectators() {
        for (long auctionId : spectatorRegistry.findWatchedAuctionIds()) {
            try {
                updateSpectators(auctionId);
            } catch (RuntimeException exception) {
                logger.error("Kunne ikke opdatere tilskuerne til auktion {}", auctionId, exception);
            }
        }
    }

    // Henter auktionen og de nye bud én gang og sender dem til alle, der følger auktionen
    private void updateSpectators(long auctionId) {
        List<Spectator> spectators = spectatorRegistry.findSpectators(auctionId);
        if (spectators.isEmpty()) {
            return;
        }
        AuctionSnapshot auction = auctionRepository.findSnapshot(auctionId).orElseThrow(AuctionNotFoundException::new);
        long oldestSentBidId = spectators.stream().mapToLong(Spectator::latestSentBidId).min().getAsLong();
        List<PlacedBid> newBids = auctionRepository.findBidsAfter(auctionId, oldestSentBidId);
        for (Spectator spectator : spectators) {
            sendUpdate(spectator, auction, newBids);
        }
    }

    // Sender nye bud og nedtælling til én tilskuer, eller resultatet, hvis auktionen er slut
    private void sendUpdate(Spectator spectator, AuctionSnapshot auction, List<PlacedBid> newBids) {
        try {
            spectator.sendNewBids(newBids);
            if (auction.status() == AuctionStatus.CLOSED) {
                spectator.sendClosedAndFinish(auction);
            } else {
                Countdown countdown = new Countdown(auction.status(), auction.secondsRemaining());
                spectator.sendCountdownIfDue(countdown, sseProperties.countdownInterval());
            }
        } catch (IOException | IllegalStateException exception) {
            // Tilskueren har lukket siden. Det er normalt og ikke en fejl
            logger.debug("En tilskuer til auktion {} er væk", spectator.auctionId());
            spectatorRegistry.remove(spectator);
        }
    }
}
