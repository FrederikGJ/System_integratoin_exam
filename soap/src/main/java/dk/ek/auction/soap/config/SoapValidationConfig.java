package dk.ek.auction.soap.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.WsConfigurer;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;

import java.util.List;

@Configuration
public class SoapValidationConfig implements WsConfigurer {

    // Konfigurerer validering af SOAP-beskeder mod XSD-kontrakten
    @Bean
    public PayloadValidatingInterceptor paymentPayloadValidator() {
        PayloadValidatingInterceptor validator =
                new PayloadValidatingInterceptor();

        validator.setSchema(
                new ClassPathResource("xsd/payment.xsd")
        );

        validator.setValidateRequest(true);
        validator.setValidateResponse(true);
        validator.setAddValidationErrorDetail(false);
        validator.setFaultStringOrReason(
                "Ugyldig XML-forespørgsel"
        );

        return validator;
    }

    // Registrerer XML-valideringen på SOAP-endpoints
    @Override
    public void addInterceptors(
            List<EndpointInterceptor> interceptors
    ) {
        interceptors.add(paymentPayloadValidator());
    }
}