package dk.ek.auction.websocket.config;

import dk.ek.auction.websocket.handler.BiddingWebSocketHandler;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration
@EnableWebSocket
public class WebSocketConfiguration implements WebSocketConfigurer {

    public static final String BIDDING_ENDPOINT_PATH = "/ws/v1/bidding";

    private final BiddingWebSocketHandler biddingWebSocketHandler;
    private final BiddingProperties biddingProperties;

    // Modtager handleren og indstillingerne fra Spring
    public WebSocketConfiguration(BiddingWebSocketHandler biddingWebSocketHandler, BiddingProperties biddingProperties) {
        this.biddingWebSocketHandler = biddingWebSocketHandler;
        this.biddingProperties = biddingProperties;
    }

    // Registrerer bud-endpointet og afviser handshakes fra origins, der ikke er på whitelisten
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        String[] allowedOrigins = biddingProperties.allowedOrigins().toArray(String[]::new);
        registry.addHandler(biddingWebSocketHandler, BIDDING_ENDPOINT_PATH)
                .setAllowedOrigins(allowedOrigins);
    }

    // Sætter loft over beskedstørrelse og timeout på inaktive forbindelser
    @Bean
    public ServletServerContainerFactoryBean webSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(biddingProperties.maximumMessageLength());
        container.setMaxBinaryMessageBufferSize(biddingProperties.maximumMessageLength());
        container.setMaxSessionIdleTimeout(biddingProperties.idleTimeout().toMillis());
        return container;
    }
}
