package dk.ek.auction.graphql.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfiguration implements WebMvcConfigurer {

    private final GraphqlApiProperties graphqlApiProperties;
    private final String graphQlPath;

    // Modtager indstillingerne og stien til GraphQL-endpointet fra Spring
    public WebConfiguration(GraphqlApiProperties graphqlApiProperties,
            @Value("${spring.graphql.http.path:/graphql}") String graphQlPath) {
        this.graphqlApiProperties = graphqlApiProperties;
        this.graphQlPath = graphQlPath;
    }

    // Lader kun websider på whitelisten kalde GraphQL-endpointet fra en browser, og kun med POST og uden cookies
    @Override
    public void addCorsMappings(CorsRegistry corsRegistry) {
        String[] allowedOrigins = graphqlApiProperties.allowedOrigins().toArray(String[]::new);
        corsRegistry.addMapping(graphQlPath)
                .allowedOrigins(allowedOrigins)
                .allowedMethods(HttpMethod.POST.name())
                .allowedHeaders(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE)
                .allowCredentials(false);
    }
}
