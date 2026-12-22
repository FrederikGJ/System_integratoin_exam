# grpc – realtidsbud over gRPC

## Start

1. Start den fælles database. Kør fra `db/`-mappen:

   ```bash
   docker compose up -d
   ```

2. Start API'et ved at køre `main` i `grpc/src/main/java/dk/ek/auction/grpc/GrpcApplication.java`.

## Tests

Positive (P) og negative (N) tests med kommandolinjeværktøjet `grpcurl`. Skærmbilleder af P1 til P4, N1, N2, N3, N7, N9 og N11 ligger i `src/test/gRPC-tests.pdf`.

Testene forudsætter frisk seed-data og skal køres i rækkefølge. Kommandoerne er de samme i PowerShell, macOS og Linux. Er der budt i databasen før, så stop API'et, nulstil dets data, og start det igen. De andre API'ers data bliver ikke rørt:

```bash
docker exec auction-postgres psql -U auction -d auction -c "DROP SCHEMA IF EXISTS grpc CASCADE"
```

Se, hvilke metoder serveren har:

```bash
grpcurl -plaintext localhost:8084 describe auction.BiddingService
```

### Sådan bruges en stream

Denne kommando åbner en bud-stream:

```bash
grpcurl -plaintext -d '@' localhost:8084 auction.BiddingService/BidStream
```

Indsæt derefter én besked ad gangen, og tryk Enter. Svarene kommer i samme terminal. Ctrl+C lukker streamen.

Hele tal vises i anførselstegn, fx `"145000"`. Sådan skriver Protobuf `int64` i JSON.

### Positive tests

#### P1: Hent en auktion (unary)

```bash
echo '{"auction_id": 1}' | grpcurl -plaintext -d '@' localhost:8084 auction.BiddingService/GetAuction
```

Forventet: `current_price` 145000, `minimum_next_bid` 150000, `highest_bidder_name` "david", `status` OPEN og `bid_count` 2.

#### P2: To budgivere følger samme auktion

Åbn en stream i to terminaler. Anna sender:

```json
{"request_id": "anna-1", "join_auction": {"auction_id": 1, "bidder_id": 1}}
```

Bo sender:

```json
{"request_id": "bo-1", "join_auction": {"auction_id": 1, "bidder_id": 2}}
```

Forventet: hver får `auction_joined` med sit eget `request_id`. Lad begge streams være åbne.

#### P3: Et gyldigt bud sendes til alle på auktionen (bidirectional streaming)

Anna sender:

```json
{"request_id": "anna-2", "place_bid": {"amount": 150000}}
```

Forventet: **både Anna og Bo** modtager `bid_placed` med `bid_id` 6, `bidder_name` "anna" og `amount` 150000.

#### P4: Buddet er gemt

Kør P1 igen i en tredje terminal. Forventet: `current_price` 150000, `minimum_next_bid` 155000, `highest_bidder_name` "anna" og `bid_count` 3.

### Negative tests

#### N1: Auktionen findes ikke (unary)

```bash
echo '{"auction_id": 9999}' | grpcurl -plaintext -d '@' localhost:8084 auction.BiddingService/GetAuction
```

Forventet: statuskode `NotFound` og beskeden `Auktionen findes ikke`.

#### N2: Ugyldigt id (unary)

```bash
echo '{"auction_id": -1}' | grpcurl -plaintext -d '@' localhost:8084 auction.BiddingService/GetAuction
```

Forventet: statuskode `InvalidArgument` og beskeden `auction_id skal være et positivt helt tal`.

#### N3: Bud uden join

Åbn en ny stream i den tredje terminal, og send:

```json
{"request_id": "n3", "place_bid": {"amount": 200000}}
```

Forventet: `bid_error` med koden `NOT_JOINED`. Streamen er stadig åben og bruges til N4 til N8.

#### N4: Tom besked

```json
{"request_id": "n4"}
```

Forventet: `bid_error` med koden `INVALID_MESSAGE`.

#### N5: Ukendt budgiver

```json
{"request_id": "n5", "join_auction": {"auction_id": 1, "bidder_id": 999}}
```

Forventet: `bid_error` med koden `BIDDER_NOT_FOUND`.

#### N6: Ukendt auktion

```json
{"request_id": "n6", "join_auction": {"auction_id": 9999, "bidder_id": 3}}
```

Forventet: `bid_error` med koden `AUCTION_NOT_FOUND`.

#### N7: XSS i request_id

```json
{"request_id": "<script>alert(1)</script>", "place_bid": {"amount": 200000}}
```

Forventet: `bid_error` med koden `INVALID_MESSAGE`. Svaret gentager ikke klientens tekst.

#### N8: SQL injection i request_id

```json
{"request_id": "1; DROP TABLE bids", "place_bid": {"amount": 200000}}
```

Forventet: `bid_error` med koden `INVALID_MESSAGE`.

#### N9: For lavt bud

Bo (som følger auktion 1, hvor prisen nu er 150000) sender:

```json
{"request_id": "bo-2", "place_bid": {"amount": 150000}}
```

Forventet: Bo får `bid_error` med koden `BID_TOO_LOW` og beskeden `Buddet skal være mindst 155000`. **Anna modtager ingenting.**

#### N10: Ugyldigt beløb

Bo sender:

```json
{"request_id": "n10", "place_bid": {"amount": -5}}
```

Forventet: `bid_error` med koden `INVALID_MESSAGE`.

#### N11: Bud på en lukket auktion

Bo sender de to beskeder efter hinanden:

```json
{"request_id": "n11-join", "join_auction": {"auction_id": 3, "bidder_id": 2}}
```

```json
{"request_id": "n11", "place_bid": {"amount": 500000}}
```

Forventet: `auction_joined` med `status` CLOSED og derefter `bid_error` med koden `AUCTION_NOT_OPEN`.

#### N12: Bud på en auktion, der ikke er startet

Bo sender de to beskeder efter hinanden:

```json
{"request_id": "n12-join", "join_auction": {"auction_id": 4, "bidder_id": 2}}
```

```json
{"request_id": "n12", "place_bid": {"amount": 500000}}
```

Forventet: `auction_joined` med `status` UPCOMING og derefter `bid_error` med koden `AUCTION_NOT_OPEN`.
