package dk.ek.auction.sse.handler;

import java.io.IOException;

import dk.ek.auction.sse.service.AuctionStreamService;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class AuctionStreamController {

    private final AuctionStreamService auctionStreamService;

    // Modtager stream-servicen fra Spring
    public AuctionStreamController(AuctionStreamService auctionStreamService) {
        this.auctionStreamService = auctionStreamService;
    }

    // Åbner en stream, hvor tilskueren følger pris, bud og nedtælling for én auktion
    @GetMapping(path = "/sse/v1/auctions/{auctionId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter followAuction(@PathVariable long auctionId) throws IOException {
        return auctionStreamService.openStream(auctionId).emitter();
    }
}
