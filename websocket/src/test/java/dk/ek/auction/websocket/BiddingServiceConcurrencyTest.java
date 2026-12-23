package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import dk.ek.auction.websocket.protocol.BiddingException;
import dk.ek.auction.websocket.protocol.ErrorCode;
import dk.ek.auction.websocket.service.BiddingService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// Det atomare UPDATE afprøvet direkte på servicen. Handleren behandler bud på samme auktion ét ad gangen,
// så her kaldes servicen uden om WebSocket-laget for at vise, at databasen også selv afviser dobbeltbud
class BiddingServiceConcurrencyTest extends IntegrationTestBase {

    private static final int COMPETING_BID_COUNT = 8;

    @Autowired
    BiddingService biddingService;

    // Otte tråde byder samme beløb på samme tid. Databasen må kun acceptere ét af buddene
    @Test
    @DisplayName("N12 (service): otte samtidige bud på samme beløb giver præcis ét accepteret bud")
    void simultaneousBidsOfSameAmountAreAcceptedOnlyOnce() throws Exception {
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Boolean>> outcomes = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(COMPETING_BID_COUNT)) {
            for (int bidderNumber = 0; bidderNumber < COMPETING_BID_COUNT; bidderNumber++) {
                long bidderId = 1 + bidderNumber % 4;
                outcomes.add(executor.submit(() -> {
                    startSignal.await();
                    return tryToPlaceBid(bidderId, 150000);
                }));
            }
            startSignal.countDown();
        }

        int acceptedBidCount = 0;
        for (Future<Boolean> outcome : outcomes) {
            if (outcome.get()) {
                acceptedBidCount++;
            }
        }
        assertThat(acceptedBidCount).isEqualTo(1);
        assertThat(countBids(1)).isEqualTo(3);
    }

    // Forsøger at afgive et bud og fortæller, om det blev accepteret eller afvist som for lavt
    private boolean tryToPlaceBid(long bidderId, long amount) {
        try {
            biddingService.placeBid(1, bidderId, amount);
            return true;
        } catch (BiddingException exception) {
            assertThat(exception.errorCode()).isEqualTo(ErrorCode.BID_TOO_LOW);
            return false;
        }
    }
}
