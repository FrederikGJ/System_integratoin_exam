package dk.ek.auction.soap.etl;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "soap.etl.run",
        havingValue = "true"
)
public class EtlRunner implements ApplicationRunner {

    private final EtlService etlService;

    // Modtager ETL-servicen fra Spring
    public EtlRunner(EtlService etlService) {
        this.etlService = etlService;
    }

    // Starter ETL-processen ved aktiveret konfiguration
    @Override
    public void run(ApplicationArguments arguments) {
        etlService.runEtl();
    }
}