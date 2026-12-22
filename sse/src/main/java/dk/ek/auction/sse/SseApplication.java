package dk.ek.auction.sse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class SseApplication {

    // Starter SSE-API'et
    public static void main(String[] arguments) {
        SpringApplication.run(SseApplication.class, arguments);
    }
}
