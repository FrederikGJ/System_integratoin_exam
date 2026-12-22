package dk.ek.auction.sse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SseApplication {

    // Starter SSE-API'et
    public static void main(String[] arguments) {
        SpringApplication.run(SseApplication.class, arguments);
    }
}
