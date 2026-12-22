package dk.ek.auction.soap.service;

import dk.ek.auction.soap.exception.PaymentException;
import dk.ek.auction.soap.model.AuctionResult;
import dk.ek.auction.soap.model.Payment;
import dk.ek.auction.soap.repository.AuctionRepository;
import dk.ek.auction.soap.repository.PaymentRepository;
import dk.ek.auction.soap.repository.SettlementCreditRepository;
import dk.ek.auction.soap.repository.UserRepository;
import dk.ek.auction.soap.sharding.ShardTransactionExecutor;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private final UserRepository userRepository;
    private final AuctionRepository auctionRepository;
    private final PaymentRepository paymentRepository;
    private final SettlementCreditRepository settlementCreditRepository;
    private final ShardTransactionExecutor shardTransactionExecutor;

    // Modtager repositories og shard-transaktionshåndtering fra Spring
    public PaymentService(
            UserRepository userRepository,
            AuctionRepository auctionRepository,
            PaymentRepository paymentRepository,
            SettlementCreditRepository settlementCreditRepository,
            ShardTransactionExecutor shardTransactionExecutor
    ) {
        this.userRepository = userRepository;
        this.auctionRepository = auctionRepository;
        this.paymentRepository = paymentRepository;
        this.settlementCreditRepository = settlementCreditRepository;
        this.shardTransactionExecutor = shardTransactionExecutor;
    }

    // Henter brugerens saldo fra den korrekte shard
    public long getUserBalance(long userId) {
        validateId(userId, "Bruger-ID");

        return userRepository.findBalanceById(userId)
                .orElseThrow(() -> new PaymentException(
                        "USER_NOT_FOUND",
                        "Brugeren findes ikke"
                ));
    }

    // Henter betalingsstatus for en auktion og køber
    public String getPaymentStatus(long userId, long auctionId) {
        getUserBalance(userId);
        validateId(auctionId, "Auktions-ID");

        auctionRepository.findById(auctionId)
                .orElseThrow(() -> new PaymentException(
                        "AUCTION_NOT_FOUND",
                        "Auktionen findes ikke"
                ));

        return paymentRepository
                .findByAuctionIdAndBuyerId(auctionId, userId)
                .map(Payment::status)
                .orElse("NOT_PAID");
    }

    // Gennemfører betalingen på køberens shard
    public Payment payAuction(long userId, long auctionId) {
        AuctionResult auction = findPayableAuction(userId, auctionId);

        getUserBalance(auction.sellerId());

        return shardTransactionExecutor.executeForUser(userId, () -> {

            userRepository.findBalanceByIdForUpdate(userId)
                    .orElseThrow(() -> new PaymentException(
                            "USER_NOT_FOUND",
                            "Brugeren findes ikke"
                    ));

            if (paymentRepository
                    .findByAuctionIdAndBuyerId(auctionId, userId)
                    .isPresent()) {
                throw new PaymentException(
                        "PAYMENT_ALREADY_COMPLETED",
                        "Auktionen er allerede betalt"
                );
            }

            if (!userRepository.debitBalance(
                    userId, auction.winningAmountOre())) {
                throw new PaymentException(
                        "INSUFFICIENT_FUNDS",
                        "Brugeren har utilstrækkelig saldo"
                );
            }

            return paymentRepository.createPayment(
                    auctionId,
                    userId,
                    auction.sellerId(),
                    auction.winningAmountOre()
            );
        });
    }

    // Afregner betalingen på tværs af køberens og sælgerens shards
    public Payment settleAuction(long userId, long auctionId) {
        AuctionResult auction = findPayableAuction(userId, auctionId);

        Payment payment = paymentRepository
                .findByAuctionIdAndBuyerId(auctionId, userId)
                .orElseThrow(() -> new PaymentException(
                        "PAYMENT_NOT_FOUND",
                        "Auktionen er endnu ikke betalt"
                ));

        if (!"PAID".equals(payment.status())) {
            throw new PaymentException(
                    "PAYMENT_ALREADY_SETTLED",
                    "Betalingen er allerede afregnet"
            );
        }

        if (payment.sellerId() != auction.sellerId()
                || payment.amountOre() != auction.winningAmountOre()) {
            throw new PaymentException(
                    "INVALID_AUCTION_RESULT",
                    "Auktionsresultatet er ugyldigt"
            );
        }

        creditSeller(payment);

        return shardTransactionExecutor.executeForUser(userId, () ->
                paymentRepository.markAsSettled(auctionId, userId)
                        .orElseThrow(() -> new PaymentException(
                                "PAYMENT_ALREADY_SETTLED",
                                "Betalingen er allerede afregnet"
                        ))
        );
    }

    // Krediterer sælgeren uden at overføre den samme betaling to gange
    private void creditSeller(Payment payment) {
        shardTransactionExecutor.executeForUser(payment.sellerId(), () -> {

            userRepository.findBalanceByIdForUpdate(payment.sellerId())
                    .orElseThrow(() -> new PaymentException(
                            "SELLER_NOT_FOUND",
                            "Sælgeren findes ikke"
                    ));

            boolean registered = settlementCreditRepository.registerCredit(
                    payment.auctionId(),
                    payment.buyerId(),
                    payment.sellerId(),
                    payment.amountOre()
            );

            if (!registered) {
                if (!settlementCreditRepository.matchesCredit(
                        payment.auctionId(),
                        payment.buyerId(),
                        payment.sellerId(),
                        payment.amountOre()
                )) {
                    throw new IllegalStateException(
                            "Afregningsregistreringen stemmer ikke overens"
                    );
                }

                return null;
            }

            if (!userRepository.creditBalance(
                    payment.sellerId(), payment.amountOre())) {
                throw new PaymentException(
                        "SELLER_NOT_FOUND",
                        "Sælgeren findes ikke"
                );
            }

            return null;
        });
    }

    // Finder og validerer en auktion før betalingsbehandling
    private AuctionResult findPayableAuction(
            long userId,
            long auctionId
    ) {
        validateId(userId, "Bruger-ID");
        validateId(auctionId, "Auktions-ID");

        AuctionResult auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new PaymentException(
                        "AUCTION_NOT_FOUND",
                        "Auktionen findes ikke"
                ));

        if (!"CLOSED".equals(auction.status())) {
            throw new PaymentException(
                    "AUCTION_NOT_CLOSED",
                    "Auktionen er endnu ikke afsluttet"
            );
        }

        if (auction.winnerId() == null ||
                auction.winnerId() != userId) {
            throw new PaymentException(
                    "NOT_AUCTION_WINNER",
                    "Brugeren har ikke vundet auktionen"
            );
        }

        if (auction.winningAmountOre() == null ||
                auction.winningAmountOre() <= 0 ||
                auction.sellerId() <= 0 ||
                auction.sellerId() == userId) {
            throw new PaymentException(
                    "INVALID_AUCTION_RESULT",
                    "Auktionsresultatet er ugyldigt"
            );
        }

        return auction;
    }

    // Validerer at et ID er positivt
    private void validateId(long id, String fieldName) {
        if (id <= 0) {
            throw new PaymentException(
                    "INVALID_ID",
                    fieldName + " skal være positivt"
            );
        }
    }
}