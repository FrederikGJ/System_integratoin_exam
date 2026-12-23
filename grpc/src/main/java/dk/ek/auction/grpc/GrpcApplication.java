package dk.ek.auction.grpc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class GrpcApplication {

    // Starter gRPC-API'et
    public static void main(String[] arguments) {
        SpringApplication.run(GrpcApplication.class, arguments);
    }
}
