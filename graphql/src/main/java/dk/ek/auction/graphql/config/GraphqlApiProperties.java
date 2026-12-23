package dk.ek.auction.graphql.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// Indstillingerne under "graphql" i application.yml
@ConfigurationProperties(prefix = "graphql")
public record GraphqlApiProperties(
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue("60m") Duration tokenLifetime,
        @DefaultValue("8") int maximumQueryDepth,
        @DefaultValue("100") int maximumQueryComplexity,
        @DefaultValue("100") int maximumPageSize) {
}
