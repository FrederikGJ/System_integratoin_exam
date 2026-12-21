package dk.ek.auction.websocket.handler;

import java.util.OptionalLong;
import java.util.Set;
import java.util.regex.Pattern;

import dk.ek.auction.websocket.protocol.BiddingException;
import dk.ek.auction.websocket.protocol.ClientMessage;
import dk.ek.auction.websocket.protocol.ClientMessageType;
import dk.ek.auction.websocket.protocol.ErrorCode;
import dk.ek.auction.websocket.protocol.GetAuctionRequest;
import dk.ek.auction.websocket.protocol.JoinAuctionRequest;
import dk.ek.auction.websocket.protocol.PlaceBidRequest;

import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Validerer beskeder fra klienten. Kun hele tal og faste typer slipper igennem, og fejlbeskederne
// gentager aldrig klientens egen tekst, så der ikke er fritekst at misbruge til SQL injection eller XSS
@Component
public class MessageParser {

    private static final Pattern REQUEST_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final long MAXIMUM_AMOUNT = 1_000_000_000_000L;

    private static final Set<String> GET_AUCTION_FIELD_NAMES = Set.of("type", "requestId", "auctionId");
    private static final Set<String> JOIN_AUCTION_FIELD_NAMES = Set.of("type", "requestId", "auctionId", "bidderId");
    private static final Set<String> PLACE_BID_FIELD_NAMES = Set.of("type", "requestId", "amount");

    private final JsonMapper jsonMapper;

    // Modtager JSON-mapperen fra Spring
    public MessageParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    // Læser beskeden som et JSON-objekt og afviser alt andet
    public JsonNode parseJsonObject(String payload) {
        JsonNode messageNode;
        try {
            messageNode = jsonMapper.readTree(payload);
        } catch (JacksonException exception) {
            throw new BiddingException(ErrorCode.INVALID_MESSAGE, "Beskeden er ikke gyldig JSON");
        }
        if (messageNode == null || !messageNode.isObject()) {
            throw new BiddingException(ErrorCode.INVALID_MESSAGE, "Beskeden skal være et JSON-objekt");
        }
        return messageNode;
    }

    // Læser det requestId, klienten har valgt, og afviser alt andet end korte id'er uden specialtegn
    public String readRequestId(JsonNode messageNode) {
        JsonNode requestIdNode = messageNode.get("requestId");
        if (requestIdNode == null || !requestIdNode.isString()
                || !REQUEST_ID_PATTERN.matcher(requestIdNode.stringValue()).matches()) {
            throw new BiddingException(ErrorCode.INVALID_MESSAGE,
                    "requestId skal være en tekst på 1 til 64 tegn med bogstaver, tal, bindestreg eller understreg");
        }
        return requestIdNode.stringValue();
    }

    // Oversætter JSON-objektet til den klientbesked, som feltet type angiver
    public ClientMessage readClientMessage(JsonNode messageNode, String requestId) {
        return switch (readType(messageNode)) {
            case GET_AUCTION -> {
                rejectUnknownFields(messageNode, GET_AUCTION_FIELD_NAMES);
                yield new GetAuctionRequest(requestId, readIdentifier(messageNode, "auctionId"));
            }
            case JOIN_AUCTION -> {
                rejectUnknownFields(messageNode, JOIN_AUCTION_FIELD_NAMES);
                yield new JoinAuctionRequest(requestId,
                        readIdentifier(messageNode, "auctionId"),
                        readIdentifier(messageNode, "bidderId"));
            }
            case PLACE_BID -> {
                rejectUnknownFields(messageNode, PLACE_BID_FIELD_NAMES);
                yield new PlaceBidRequest(requestId, readAmount(messageNode));
            }
        };
    }

    // Læser feltet type og afviser typer, som protokollen ikke kender
    private ClientMessageType readType(JsonNode messageNode) {
        JsonNode typeNode = messageNode.get("type");
        if (typeNode == null || !typeNode.isString()) {
            throw new BiddingException(ErrorCode.INVALID_MESSAGE, "type mangler eller er ikke en tekst");
        }
        try {
            return ClientMessageType.valueOf(typeNode.stringValue());
        } catch (IllegalArgumentException exception) {
            throw new BiddingException(ErrorCode.UNKNOWN_TYPE, "Ukendt beskedtype. Brug GET_AUCTION, JOIN_AUCTION eller PLACE_BID");
        }
    }

    // Afviser beskeder med felter, som beskedtypen ikke har
    private void rejectUnknownFields(JsonNode messageNode, Set<String> allowedFieldNames) {
        for (String fieldName : messageNode.propertyNames()) {
            if (!allowedFieldNames.contains(fieldName)) {
                throw new BiddingException(ErrorCode.INVALID_MESSAGE, "Beskeden indeholder et ukendt felt");
            }
        }
    }

    // Læser et påkrævet id, der skal være et positivt helt tal
    private long readIdentifier(JsonNode messageNode, String fieldName) {
        OptionalLong identifier = readWholeNumber(messageNode, fieldName);
        if (identifier.isEmpty() || identifier.getAsLong() < 1) {
            throw new BiddingException(ErrorCode.INVALID_MESSAGE, fieldName + " skal være et positivt helt tal");
        }
        return identifier.getAsLong();
    }

    // Læser budbeløbet i øre, der skal være et helt tal mellem 1 og det højeste tilladte beløb
    private long readAmount(JsonNode messageNode) {
        OptionalLong amount = readWholeNumber(messageNode, "amount");
        if (amount.isEmpty() || amount.getAsLong() < 1 || amount.getAsLong() > MAXIMUM_AMOUNT) {
            throw new BiddingException(ErrorCode.INVALID_MESSAGE,
                    "amount skal være et helt tal i øre mellem 1 og " + MAXIMUM_AMOUNT);
        }
        return amount.getAsLong();
    }

    // Læser et felt som et helt tal. Resultatet er tomt, hvis feltet mangler eller er tekst, decimaltal eller for stort
    private OptionalLong readWholeNumber(JsonNode messageNode, String fieldName) {
        JsonNode valueNode = messageNode.get(fieldName);
        if (valueNode == null || !valueNode.isIntegralNumber() || !valueNode.canConvertToLong()) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(valueNode.longValue());
    }
}
