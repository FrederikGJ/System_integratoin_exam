package dk.ek.auction.sse.session;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import dk.ek.auction.sse.model.AuctionSnapshot;
import dk.ek.auction.sse.model.AuctionStatus;
import dk.ek.auction.sse.model.Countdown;
import dk.ek.auction.sse.model.PlacedBid;

import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// Én tilskuer med en åben stream. Husker det senest sendte bud, så hvert bud kun bliver sendt én gang
public class Spectator {

    private static final long NO_TIMEOUT = 0L;

    private final long auctionId;
    private final SseEmitter emitter = new SseEmitter(NO_TIMEOUT);
    private volatile long latestSentBidId;
    private AuctionStatus latestSentStatus;
    private long latestCountdownNanoseconds = System.nanoTime();

    // Opretter en tilskuer til en auktion, der allerede kender auktionens status og alle bud indtil nu
    public Spectator(AuctionSnapshot auction) {
        this.auctionId = auction.id();
        this.latestSentBidId = auction.latestBidId();
        this.latestSentStatus = auction.status();
    }

    // Returnerer id'et på den auktion, tilskueren følger
    public long auctionId() {
        return auctionId;
    }

    // Returnerer id'et på det senest sendte bud
    public long latestSentBidId() {
        return latestSentBidId;
    }

    // Returnerer Springs forbindelse til browseren
    public SseEmitter emitter() {
        return emitter;
    }

    // Kører handlingen, når streamen slutter, uanset om det er serveren eller tilskueren, der lukker den
    public void whenClosed(Runnable action) {
        emitter.onCompletion(action);
        emitter.onTimeout(action);
        emitter.onError(throwable -> action.run());
    }

    // Sender hele auktionen, som den ser ud lige nu
    public void sendAuction(AuctionSnapshot auction) throws IOException {
        send("auction", auction);
    }

    // Sender de bud, tilskueren ikke har fået endnu
    public void sendNewBids(List<PlacedBid> bids) throws IOException {
        for (PlacedBid bid : bids) {
            if (bid.bidId() > latestSentBidId) {
                send("bid", bid);
                latestSentBidId = bid.bidId();
            }
        }
    }

    // Sender nedtællingen, hvis status har ændret sig, eller der er gået længe nok siden sidst
    public void sendCountdownIfDue(Countdown countdown, Duration countdownInterval) throws IOException {
        boolean statusHasChanged = countdown.status() != latestSentStatus;
        boolean intervalHasPassed = System.nanoTime() - latestCountdownNanoseconds >= countdownInterval.toNanos();
        if (!statusHasChanged && !intervalHasPassed) {
            return;
        }
        send("countdown", countdown);
        latestSentStatus = countdown.status();
        latestCountdownNanoseconds = System.nanoTime();
    }

    // Sender slutresultatet og lukker streamen
    public void sendClosedAndFinish(AuctionSnapshot auction) throws IOException {
        send("closed", auction);
        emitter.complete();
    }

    // Sender én hændelse med et navn og data som JSON
    private void send(String eventName, Object data) throws IOException {
        emitter.send(SseEmitter.event().name(eventName).data(data, MediaType.APPLICATION_JSON));
    }
}
