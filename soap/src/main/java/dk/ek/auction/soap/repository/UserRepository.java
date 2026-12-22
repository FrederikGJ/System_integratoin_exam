package dk.ek.auction.soap.repository;

import dk.ek.auction.soap.sharding.ShardRouter;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class UserRepository {

    private final ShardRouter shardRouter;

    // Modtager shard-routeren fra Spring
    public UserRepository(ShardRouter shardRouter) {
        this.shardRouter = shardRouter;
    }

    // Henter brugerens saldo fra den korrekte shard
    public Optional<Long> findBalanceById(long userId) {
        return shardRouter.getJdbcClientForUser(userId).sql("""
                SELECT balance_ore
                FROM soap.users
                WHERE id = :userId
                """)
                .param("userId", userId)
                .query(Long.class)
                .optional();
    }

    // Henter og låser brugerens saldo under en transaktion
    public Optional<Long> findBalanceByIdForUpdate(long userId) {
        return shardRouter.getJdbcClientForUser(userId).sql("""
                SELECT balance_ore
                FROM soap.users
                WHERE id = :userId
                FOR UPDATE
                """)
                .param("userId", userId)
                .query(Long.class)
                .optional();
    }

    // Trækker beløbet fra brugerens saldo ved tilstrækkelige midler
    public boolean debitBalance(long userId, long amountOre) {
        return shardRouter.getJdbcClientForUser(userId).sql("""
                UPDATE soap.users
                SET balance_ore = balance_ore - :amountOre
                WHERE id = :userId
                  AND balance_ore >= :amountOre
                  AND :amountOre > 0
                """)
                .param("userId", userId)
                .param("amountOre", amountOre)
                .update() == 1;
    }

    // Tilføjer beløbet til brugerens saldo på den korrekte shard
    public boolean creditBalance(long userId, long amountOre) {
        return shardRouter.getJdbcClientForUser(userId).sql("""
                UPDATE soap.users
                SET balance_ore = balance_ore + :amountOre
                WHERE id = :userId
                  AND :amountOre > 0
                """)
                .param("userId", userId)
                .param("amountOre", amountOre)
                .update() == 1;
    }
}