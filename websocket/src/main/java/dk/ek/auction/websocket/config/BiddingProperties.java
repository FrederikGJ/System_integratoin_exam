package dk.ek.auction.websocket.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// Indstillingerne under "bidding" i application.yml
@ConfigurationProperties(prefix = "bidding")
public record BiddingProperties(
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue("4096") int maximumMessageLength,
        @DefaultValue("30m") Duration idleTimeout) {
}
