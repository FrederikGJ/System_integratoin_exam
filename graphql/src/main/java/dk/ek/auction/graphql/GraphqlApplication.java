package dk.ek.auction.graphql;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GraphqlApplication {

    // Starter GraphQL-API'et
    public static void main(String[] arguments) {
        SpringApplication.run(GraphqlApplication.class, arguments);
    }
}
