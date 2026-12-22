package dk.ek.auction.sse.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfiguration implements WebMvcConfigurer {

    private final SseProperties sseProperties;

    // Modtager indstillingerne fra Spring
    public WebConfiguration(SseProperties sseProperties) {
        this.sseProperties = sseProperties;
    }

    // Lader kun websider fra de tilladte origins åbne en stream, og kun med GET
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/sse/**")
                .allowedOrigins(sseProperties.allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET");
    }
}
