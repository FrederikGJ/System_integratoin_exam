package dk.ek.auction.soap.sharding;

import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

@Component
public class ShardTransactionExecutor {

    private final ShardRouter shardRouter;
    private final List<TransactionTemplate> transactionTemplates;

    // Opretter en separat transaktionsmanager for hver shard
    public ShardTransactionExecutor(ShardRouter shardRouter) {
        this.shardRouter = shardRouter;
        this.transactionTemplates = new ArrayList<>();

        for (int shardId = 0;
             shardId < shardRouter.getShardCount();
             shardId++) {

            DataSourceTransactionManager transactionManager =
                    new DataSourceTransactionManager(
                            shardRouter.getDataSourceForShard(shardId)
                    );

            transactionTemplates.add(
                    new TransactionTemplate(transactionManager)
            );
        }
    }

    // Udfører en transaktion på brugerens korrekte shard
    public <T> T executeForUser(
            long userId,
            Supplier<T> operation
    ) {
        int shardId = shardRouter.getShardId(userId);

        return transactionTemplates.get(shardId)
                .execute(status -> operation.get());
    }
}