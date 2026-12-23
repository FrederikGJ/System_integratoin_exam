CREATE SCHEMA IF NOT EXISTS stats;

CREATE TABLE IF NOT EXISTS stats.users (
                                           shard_id SMALLINT NOT NULL CHECK (shard_id BETWEEN 0 AND 2),
    user_id BIGINT NOT NULL,
    username VARCHAR(50) NOT NULL,
    balance_ore BIGINT NOT NULL CHECK (balance_ore >= 0),

    PRIMARY KEY (shard_id, user_id)
    );

CREATE TABLE IF NOT EXISTS stats.bids (
                                          shard_id SMALLINT NOT NULL CHECK (shard_id BETWEEN 0 AND 2),
    bid_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    auction_id BIGINT NOT NULL,
    amount_ore BIGINT NOT NULL CHECK (amount_ore > 0),
    placed_at TIMESTAMPTZ NOT NULL,

    PRIMARY KEY (shard_id, bid_id),

    FOREIGN KEY (shard_id, user_id)
    REFERENCES stats.users(shard_id, user_id)
    );