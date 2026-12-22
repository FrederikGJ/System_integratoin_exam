package dk.ek.auction.grpc.handler;

import java.util.regex.Pattern;

import dk.ek.auction.grpc.model.BiddingException;
import dk.ek.auction.grpc.protocol.BidErrorCode;

import org.springframework.stereotype.Component;

// Validerer værdierne i klientens beskeder. Protobuf sikrer allerede felternes typer, så her tjekkes kun
// værdierne, og fejlbeskederne gentager aldrig klientens egen tekst
@Component
public class RequestValidator {

    private static final Pattern REQUEST_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final long MAXIMUM_AMOUNT = 1_000_000_000_000L;

    // Læser det request_id, klienten har valgt, og afviser alt andet end korte id'er uden specialtegn
    public String readRequestId(String requestId) {
        if (!REQUEST_ID_PATTERN.matcher(requestId).matches()) {
            throw new BiddingException(BidErrorCode.INVALID_MESSAGE,
                    "request_id skal være en tekst på 1 til 64 tegn med bogstaver, tal, bindestreg eller understreg");
        }
        return requestId;
    }

    // Læser et påkrævet id, der skal være et positivt helt tal. Et manglende felt har værdien 0 og afvises også
    public long readIdentifier(long identifier, String fieldName) {
        if (identifier < 1) {
            throw new BiddingException(BidErrorCode.INVALID_MESSAGE, fieldName + " skal være et positivt helt tal");
        }
        return identifier;
    }

    // Læser budbeløbet i øre, der skal være et helt tal mellem 1 og det højeste tilladte beløb
    public long readAmount(long amount) {
        if (amount < 1 || amount > MAXIMUM_AMOUNT) {
            throw new BiddingException(BidErrorCode.INVALID_MESSAGE,
                    "amount skal være et helt tal i øre mellem 1 og " + MAXIMUM_AMOUNT);
        }
        return amount;
    }
}
