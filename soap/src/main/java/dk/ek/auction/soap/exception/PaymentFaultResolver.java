package dk.ek.auction.soap.exception;

import dk.ek.auction.soap.generated.PaymentFaultType;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.ws.server.endpoint.MethodEndpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.soap.SoapFault;
import org.springframework.ws.soap.server.endpoint.AbstractSoapFaultDefinitionExceptionResolver;
import org.springframework.ws.soap.server.endpoint.SoapFaultDefinition;

import javax.xml.namespace.QName;
import java.util.Locale;

@Component
public class PaymentFaultResolver
        extends AbstractSoapFaultDefinitionExceptionResolver {

    private static final String NAMESPACE_URI =
            "urn:dk:ek:auction:soap";

    private static final Logger LOGGER =
            LoggerFactory.getLogger(PaymentFaultResolver.class);

    private final JAXBContext faultContext;

    // Initialiserer SOAP-fejlhåndteringen
    public PaymentFaultResolver() throws JAXBException {
        this.faultContext =
                JAXBContext.newInstance(PaymentFaultType.class);

        setOrder(Ordered.HIGHEST_PRECEDENCE);
    }

    // Bestemmer typen og beskrivelsen af SOAP-fejlen
    @Override
    protected SoapFaultDefinition getFaultDefinition(
            Object endpoint,
            Exception exception
    ) {
        SoapFaultDefinition definition = new SoapFaultDefinition();

        definition.setLocale(Locale.forLanguageTag("da-DK"));

        if (exception instanceof PaymentException paymentException) {
            definition.setFaultCode(SoapFaultDefinition.CLIENT);
            definition.setFaultStringOrReason(
                    paymentException.getMessage()
            );
        } else {
            LOGGER.error("Intern SOAP-fejl", exception);

            definition.setFaultCode(SoapFaultDefinition.SERVER);
            definition.setFaultStringOrReason(
                    "Der opstod en intern fejl"
            );
        }

        return definition;
    }

    // Tilføjer fejlkode og fejlbesked til SOAP Fault
    @Override
    protected void customizeFault(
            Object endpoint,
            Exception exception,
            SoapFault fault
    ) {
        if (!(endpoint instanceof MethodEndpoint methodEndpoint)) {
            return;
        }

        PayloadRoot payloadRoot = methodEndpoint.getMethod()
                .getAnnotation(PayloadRoot.class);

        if (payloadRoot == null) {
            return;
        }

        String faultName = payloadRoot.localPart()
                .replace("Request", "Fault");

        PaymentFaultType faultDetails = new PaymentFaultType();

        if (exception instanceof PaymentException paymentException) {
            faultDetails.setCode(paymentException.getCode());
            faultDetails.setMessage(paymentException.getMessage());
        } else {
            faultDetails.setCode("INTERNAL_ERROR");
            faultDetails.setMessage("Der opstod en intern fejl");
        }

        JAXBElement<PaymentFaultType> faultElement =
                new JAXBElement<>(
                        new QName(NAMESPACE_URI, faultName),
                        PaymentFaultType.class,
                        faultDetails
                );

        try {
            faultContext.createMarshaller().marshal(
                    faultElement,
                    fault.addFaultDetail().getResult()
            );
        } catch (JAXBException marshallingException) {
            LOGGER.error(
                    "Kunne ikke generere SOAP Fault-detaljer",
                    marshallingException
            );
        }
    }
}
