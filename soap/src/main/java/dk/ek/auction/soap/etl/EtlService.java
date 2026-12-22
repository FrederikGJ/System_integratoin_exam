package dk.ek.auction.soap.etl;

import dk.ek.auction.soap.etl.model.ShardSnapshot;
import dk.ek.auction.soap.etl.model.StatsSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EtlService {

    private static final Logger logger =
            LoggerFactory.getLogger(EtlService.class);

    private final EtlExtractor extractor;
    private final EtlTransformer transformer;
    private final EtlLoader loader;

    // Modtager de tre ETL-komponenter fra Spring
    public EtlService(
            EtlExtractor extractor,
            EtlTransformer transformer,
            EtlLoader loader
    ) {
        this.extractor = extractor;
        this.transformer = transformer;
        this.loader = loader;
    }

    // Gennemfører den samlede ETL-proces
    public void runEtl() {

        logger.info("ETL-processen starter");

        List<ShardSnapshot> snapshots = extractor.extractAll();

        for (ShardSnapshot snapshot : snapshots) {
            logger.info(
                    "Extract: Shard {} - {} brugere og {} bud",
                    snapshot.shardId(),
                    snapshot.users().size(),
                    snapshot.bids().size()
            );
        }

        StatsSnapshot transformed = transformer.transform(snapshots);

        logger.info(
                "Transform: {} brugere og {} bud",
                transformed.users().size(),
                transformed.bids().size()
        );

        loader.load(transformed);

        logger.info(
                "Load: {} brugere og {} bud indlaest",
                transformed.users().size(),
                transformed.bids().size()
        );

        logger.info("ETL-processen gennemfoert");
    }
}