package dk.ek.auction.websocket.handler;

import java.io.IOException;
import java.util.stream.Stream;

import dk.ek.auction.websocket.protocol.AuctionReply;
import dk.ek.auction.websocket.protocol.AuctionView;
import dk.ek.auction.websocket.protocol.BidPlacedEvent;
import dk.ek.auction.websocket.protocol.BiddingException;
import dk.ek.auction.websocket.protocol.ClientMessage;
import dk.ek.auction.websocket.protocol.ErrorCode;
import dk.ek.auction.websocket.protocol.ErrorReply;
import dk.ek.auction.websocket.protocol.GetAuctionRequest;
import dk.ek.auction.websocket.protocol.JoinAuctionRequest;
import dk.ek.auction.websocket.protocol.JoinedReply;
import dk.ek.auction.websocket.protocol.PlaceBidRequest;
import dk.ek.auction.websocket.protocol.ServerMessage;
import dk.ek.auction.websocket.service.BiddingService;
import dk.ek.auction.websocket.session.AuctionSessionRegistry;
import dk.ek.auction.websocket.session.Participation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Modtager beskederne på /ws/v1/bidding og fordeler dem på operationerne GET_AUCTION, JOIN_AUCTION og PLACE_BID
@Component
public class BiddingWebSocketHandler extends TextWebSocketHandler {

    private static final Logger logger = LoggerFactory.getLogger(BiddingWebSocketHandler.class);
    private static final int AUCTION_LOCK_COUNT = 64;

    private final MessageParser messageParser;
    private final BiddingService biddingService;
    private final AuctionSessionRegistry auctionSessionRegistry;
    private final JsonMapper jsonMapper;

    // Låse, der sørger for, at hændelser på samme auktion sendes ud i den rækkefølge, de skete.
    // Antallet er fast, så klienter ikke kan få serveren til at oprette ubegrænset mange låse.
    private final Object[] auctionLocks = Stream.generate(Object::new).limit(AUCTION_LOCK_COUNT).toArray();

    // Modtager parser, service, forbindelsesregister og JSON-mapper fra Spring
    public BiddingWebSocketHandler(MessageParser messageParser, BiddingService biddingService,
            AuctionSessionRegistry auctionSessionRegistry, JsonMapper jsonMapper) {
        this.messageParser = messageParser;
        this.biddingService = biddingService;
        this.auctionSessionRegistry = auctionSessionRegistry;
        this.jsonMapper = jsonMapper;
    }

    // Registrerer forbindelsen, når handshaket er gennemført
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        auctionSessionRegistry.register(session);
    }

    // Behandler én besked fra klienten og svarer med et resultat eller en ERROR-besked. Forbindelsen forbliver åben
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) {
        String sessionId = session.getId();
        String requestId = null;
        try {
            JsonNode messageNode = messageParser.parseJsonObject(textMessage.getPayload());
            requestId = messageParser.readRequestId(messageNode);
            dispatch(sessionId, messageParser.readClientMessage(messageNode, requestId));
        } catch (BiddingException exception) {
            sendToSession(sessionId, new ErrorReply(requestId, exception.errorCode(), exception.getMessage()));
        } catch (RuntimeException exception) {
            // Detaljerne (fx SQL-fejl og stack trace) logges kun på serveren og sendes aldrig til klienten.
            logger.error("Uventet fejl under behandling af en besked", exception);
            sendToSession(sessionId, new ErrorReply(requestId, ErrorCode.INTERNAL_ERROR, "Der opstod en intern fejl"));
        }
    }

    // Fjerner forbindelsen fra registeret, når den lukker. Det afslutter også dens bud-stream
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) {
        auctionSessionRegistry.unregister(session.getId());
    }

    // Logger transportfejl på serveren uden at sende detaljer til klienten
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        logger.debug("Transportfejl på forbindelse {}", session.getId(), exception);
    }

    // Fordeler beskeden til den operation, som beskedtypen angiver
    private void dispatch(String sessionId, ClientMessage clientMessage) {
        switch (clientMessage) {
            case GetAuctionRequest request -> handleGetAuction(sessionId, request);
            case JoinAuctionRequest request -> handleJoinAuction(sessionId, request);
            case PlaceBidRequest request -> handlePlaceBid(sessionId, request);
        }
    }

    // Unary-operationen: henter en auktion og sender præcis ét svar til den, der spurgte
    private void handleGetAuction(String sessionId, GetAuctionRequest request) {
        AuctionView auction = biddingService.getAuction(request.auctionId());
        sendToSession(sessionId, new AuctionReply(request.requestId(), auction));
    }

    // Åbner bud-streamen: tilmelder forbindelsen til auktionen, så den modtager alle nye bud
    private void handleJoinAuction(String sessionId, JoinAuctionRequest request) {
        synchronized (lockForAuction(request.auctionId())) {
            AuctionView auction = biddingService.joinAuction(request.auctionId(), request.bidderId());
            auctionSessionRegistry.join(sessionId, request.auctionId(), request.bidderId());
            sendToSession(sessionId, new JoinedReply(request.requestId(), auction));
        }
    }

    // Afgiver et bud på den joinede auktion og sender det ud til alle, der følger auktionen
    private void handlePlaceBid(String sessionId, PlaceBidRequest request) {
        Participation participation = auctionSessionRegistry.findParticipation(sessionId)
                .orElseThrow(() -> new BiddingException(ErrorCode.NOT_JOINED, "Send JOIN_AUCTION, før der kan bydes"));
        synchronized (lockForAuction(participation.auctionId())) {
            BidPlacedEvent bidPlacedEvent = biddingService.placeBid(
                    participation.auctionId(), participation.bidderId(), request.amount());
            broadcastToAuction(participation.auctionId(), bidPlacedEvent);
        }
    }

    // Finder låsen for en auktion
    private Object lockForAuction(long auctionId) {
        return auctionLocks[Math.floorMod(Long.hashCode(auctionId), AUCTION_LOCK_COUNT)];
    }

    // Sender en besked til alle forbindelser, der følger auktionen, også den der afgav buddet
    private void broadcastToAuction(long auctionId, ServerMessage serverMessage) {
        TextMessage textMessage = new TextMessage(jsonMapper.writeValueAsString(serverMessage));
        for (WebSocketSession recipient : auctionSessionRegistry.findSessionsFollowing(auctionId)) {
            sendTextMessage(recipient, textMessage);
        }
    }

    // Sender en besked til én forbindelse, hvis den stadig er åben
    private void sendToSession(String sessionId, ServerMessage serverMessage) {
        TextMessage textMessage = new TextMessage(jsonMapper.writeValueAsString(serverMessage));
        auctionSessionRegistry.findSession(sessionId)
                .ifPresent(recipient -> sendTextMessage(recipient, textMessage));
    }

    // Skriver beskeden til forbindelsen og lukker forbindelsen, hvis det ikke kan lade sig gøre
    private void sendTextMessage(WebSocketSession recipient, TextMessage textMessage) {
        try {
            recipient.sendMessage(textMessage);
        } catch (IOException | RuntimeException exception) {
            logger.debug("Kunne ikke sende til forbindelse {}, så den lukkes", recipient.getId(), exception);
            closeQuietly(recipient);
        }
    }

    // Lukker en forbindelse, der ikke længere kan skrives til
    private void closeQuietly(WebSocketSession session) {
        try {
            session.close(CloseStatus.SERVER_ERROR);
        } catch (IOException | RuntimeException exception) {
            logger.debug("Forbindelse {} var allerede lukket", session.getId());
        }
    }
}
