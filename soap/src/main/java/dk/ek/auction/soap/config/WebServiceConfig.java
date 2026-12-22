package dk.ek.auction.soap.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

    @Configuration(proxyBeanMethods = false)
    public class WebServiceConfig {

        // Indlæser SOAP-API'ets XSD-kontrakt
        @Bean
        public XsdSchema paymentSchema() {
            return new SimpleXsdSchema(
                    new ClassPathResource("xsd/payment.xsd")
            );
        }

        // Genererer WSDL ud fra betalingskontrakten
        @Bean(name = "payment")
        public DefaultWsdl11Definition paymentWsdl(XsdSchema paymentSchema) {
            DefaultWsdl11Definition wsdlDefinition =
                    new DefaultWsdl11Definition();

            wsdlDefinition.setPortTypeName("PaymentPort");
            wsdlDefinition.setLocationUri("/ws");
            wsdlDefinition.setTargetNamespace("urn:dk:ek:auction:soap");
            wsdlDefinition.setSchema(paymentSchema);

            return wsdlDefinition;
        }
    }

