package dk.ek.auction.soap.endpoint;

import dk.ek.auction.soap.generated.GetUserBalanceRequest;
import dk.ek.auction.soap.generated.GetUserBalanceResponse;
import dk.ek.auction.soap.generated.GetPaymentStatusRequest;
import dk.ek.auction.soap.generated.GetPaymentStatusResponse;
import dk.ek.auction.soap.generated.PayAuctionRequest;
import dk.ek.auction.soap.generated.PayAuctionResponse;
import dk.ek.auction.soap.generated.SettleAuctionRequest;
import dk.ek.auction.soap.generated.SettleAuctionResponse;
import dk.ek.auction.soap.generated.PaymentStatus;
import dk.ek.auction.soap.model.Payment;
import dk.ek.auction.soap.service.PaymentService;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

@Endpoint
public class PaymentEndpoint {

    private static final String NAMESPACE_URI =
            "urn:dk:ek:auction:soap";

    private final PaymentService paymentService;

    // Modtager betalingsservicen fra Spring
    public PaymentEndpoint(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    // Modtager forespørgslen om brugerens saldo
    @PayloadRoot(
            namespace = NAMESPACE_URI,
            localPart = "GetUserBalanceRequest"
    )
    @ResponsePayload
    public GetUserBalanceResponse getUserBalance(
            @RequestPayload GetUserBalanceRequest request
    ) {
        long balanceOre = paymentService.getUserBalance(
                request.getUserId()
        );

        GetUserBalanceResponse response = new GetUserBalanceResponse();
        response.setUserId(request.getUserId());
        response.setBalanceOre(balanceOre);

        return response;
    }

    // Modtager forespørgslen om betalingsstatus
    @PayloadRoot(
            namespace = NAMESPACE_URI,
            localPart = "GetPaymentStatusRequest"
    )
    @ResponsePayload
    public GetPaymentStatusResponse getPaymentStatus(
            @RequestPayload GetPaymentStatusRequest request
    ) {
        String status = paymentService.getPaymentStatus(
                request.getUserId(),
                request.getAuctionId()
        );

        GetPaymentStatusResponse response =
                new GetPaymentStatusResponse();

        response.setAuctionId(request.getAuctionId());
        response.setStatus(PaymentStatus.fromValue(status));

        return response;
    }

    // Modtager forespørgslen om betaling af en auktion
    @PayloadRoot(
            namespace = NAMESPACE_URI,
            localPart = "PayAuctionRequest"
    )
    @ResponsePayload
    public PayAuctionResponse payAuction(
            @RequestPayload PayAuctionRequest request
    ) {
        Payment payment = paymentService.payAuction(
                request.getUserId(),
                request.getAuctionId()
        );

        PayAuctionResponse response = new PayAuctionResponse();
        response.setPaymentId(payment.id());
        response.setAmountOre(payment.amountOre());
        response.setStatus(PaymentStatus.fromValue(payment.status()));

        return response;
    }

    // Modtager forespørgslen om afregning til sælgeren
    @PayloadRoot(
            namespace = NAMESPACE_URI,
            localPart = "SettleAuctionRequest"
    )
    @ResponsePayload
    public SettleAuctionResponse settleAuction(
            @RequestPayload SettleAuctionRequest request
    ) {
        Payment payment = paymentService.settleAuction(
                request.getUserId(),
                request.getAuctionId()
        );

        SettleAuctionResponse response = new SettleAuctionResponse();
        response.setPaymentId(payment.id());
        response.setAmountOre(payment.amountOre());
        response.setStatus(PaymentStatus.fromValue(payment.status()));

        return response;
    }
}
