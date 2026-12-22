package dk.ek.auction.sse.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// Indstillingerne under "sse" i application.yml
@ConfigurationProperties(prefix = "sse")
public record SseProperties(
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue("10s") Duration countdownInterval) {
}
