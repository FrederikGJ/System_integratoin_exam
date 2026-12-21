package dk.ek.auction.websocket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class WebsocketApplication {

    // Starter WebSocket-API'et
    public static void main(String[] arguments) {
        SpringApplication.run(WebsocketApplication.class, arguments);
    }
}
