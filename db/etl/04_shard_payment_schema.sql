BEGIN;

-- Registrerer betalinger på køberens shard
CREATE TABLE IF NOT EXISTS soap.payments (
                                             id BIGINT PRIMARY KEY,
                                             auction_id BIGINT NOT NULL UNIQUE,
                                             buyer_id BIGINT NOT NULL REFERENCES soap.users(id),
    seller_id BIGINT NOT NULL,
    amount_ore BIGINT NOT NULL CHECK (amount_ore > 0),
    status VARCHAR(20) NOT NULL
    CHECK (status IN ('PAID', 'SETTLED')),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    settled_at TIMESTAMPTZ,

    CHECK (id = auction_id),
    CHECK (buyer_id <> seller_id)
    );

-- Registrerer krediteringer på sælgerens shard
CREATE TABLE IF NOT EXISTS soap.settlement_credits (
                                                       auction_id BIGINT PRIMARY KEY,
                                                       buyer_id BIGINT NOT NULL,
                                                       seller_id BIGINT NOT NULL REFERENCES soap.users(id),
    amount_ore BIGINT NOT NULL CHECK (amount_ore > 0),
    credited_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CHECK (buyer_id <> seller_id)
    );

COMMIT;