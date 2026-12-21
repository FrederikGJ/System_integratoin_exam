# Postman-tests til WebSocket-API'et

Beskeder og forventede svar til de positive (P) og negative (N) tests. De samme tests findes som JUnit-tests i `src/test/java/`, hvor også N12 (samtidige bud) er med.

## Forberedelse

1. Start `db/` og API'et, og nulstil schemaet først, så seed-data er frisk (se `README.md` i `websocket/`). Testene nedenfor forudsætter frisk seed-data og skal køres i rækkefølge.
2. I Postman: **New → WebSocket**, URL `ws://localhost:8085/ws/v1/bidding`, og tryk **Connect**.
3. Åbn to faner med hver sin forbindelse. De hedder fane A og fane B nedenfor.
4. Indsæt beskederne under **Message** (format: JSON), og tryk **Send**. Beskederne kan gemmes i samlingen med **Save message**.

Får Postman HTTP 403 på handshaket, så tjek under **Headers**, at der ikke bliver sendt en `Origin`-header.

## Positive tests

### P1: GET_AUCTION (unary)

Fane A sender:

```json
{ "type": "GET_AUCTION", "requestId": "p1", "auctionId": 1 }
```

Forventet: ét svar med `"type": "AUCTION"`, `"requestId": "p1"`, `"currentPrice": 145000`, `"minimumNextBid": 150000`, `"highestBidderName": "david"`, `"status": "OPEN"` og `"bidCount": 2`.

### P2: JOIN_AUCTION

Fane A sender:

```json
{ "type": "JOIN_AUCTION", "requestId": "p2", "auctionId": 1, "bidderId": 1 }
```

Forventet: `"type": "JOINED"`, `"requestId": "p2"` og `"currentPrice": 145000`.

### P3: Et gyldigt bud sendes til alle på auktionen

Fane B sender først:

```json
{ "type": "JOIN_AUCTION", "requestId": "p3-join", "auctionId": 1, "bidderId": 2 }
```

Fane A sender derefter:

```json
{ "type": "PLACE_BID", "requestId": "p3", "amount": 150000 }
```

Forventet: **både fane A og fane B** modtager `"type": "BID_PLACED"` med `"auctionId": 1`, `"bidId": 6`, `"bidderId": 1`, `"bidderName": "anna"` og `"amount": 150000`.

### P4: Buddet er gemt

Fane B sender:

```json
{ "type": "GET_AUCTION", "requestId": "p4", "auctionId": 1 }
```

Forventet: `"currentPrice": 150000`, `"minimumNextBid": 155000`, `"highestBidderName": "anna"` og `"bidCount": 3`.

### P5: Handshake uden Origin og med tilladt Origin

- Uden `Origin`-header (Postmans standard): forbindelsen oprettes. Det er allerede vist ved, at fane A og B kunne forbinde.
- Ny fane med headeren `Origin: http://localhost:8085` under **Headers**: forbindelsen oprettes.

## Negative tests

### N1: Ugyldig JSON

Fane A sender (format: Text):

```
{not json
```

Forventet: `"type": "ERROR"`, `"requestId": null` og `"code": "INVALID_MESSAGE"`. Forbindelsen er stadig åben.

### N2: Ukendt type

Fane A sender:

```json
{ "type": "DELETE_AUCTION", "requestId": "n2", "auctionId": 1 }
```

Forventet: `"code": "UNKNOWN_TYPE"` og `"requestId": "n2"`.

### N3: Auktionen findes ikke

Fane A sender:

```json
{ "type": "GET_AUCTION", "requestId": "n3", "auctionId": 9999 }
```

Forventet: `"code": "AUCTION_NOT_FOUND"`.

### N4: SQL injection

Fane A sender:

```json
{ "type": "GET_AUCTION", "requestId": "n4", "auctionId": "1; DROP TABLE bids" }
```

Forventet: `"code": "INVALID_MESSAGE"`. Tabellen findes stadig:

```bash
docker exec auction-postgres psql -U auction -d auction -c "SELECT count(*) FROM websocket.bids"
```

### N5: Bud uden JOIN_AUCTION

Åbn en ny fane C, forbind, og send uden at joine først:

```json
{ "type": "PLACE_BID", "requestId": "n5", "amount": 200000 }
```

Forventet: `"code": "NOT_JOINED"`.

### N6: For lavt bud

Fane B (som har joinet auktion 1, hvor prisen nu er 150000) sender:

```json
{ "type": "PLACE_BID", "requestId": "n6", "amount": 150000 }
```

Forventet: fane B får `"code": "BID_TOO_LOW"` med beskeden `Buddet skal være mindst 155000`. **Fane A modtager ingenting.**

### N7: Bud på lukket og på ikke-startet auktion

Fane B sender de fire beskeder efter hinanden:

```json
{ "type": "JOIN_AUCTION", "requestId": "n7-join-3", "auctionId": 3, "bidderId": 2 }
```

```json
{ "type": "PLACE_BID", "requestId": "n7-closed", "amount": 500000 }
```

```json
{ "type": "JOIN_AUCTION", "requestId": "n7-join-4", "auctionId": 4, "bidderId": 2 }
```

```json
{ "type": "PLACE_BID", "requestId": "n7-upcoming", "amount": 500000 }
```

Forventet: begge `JOIN_AUCTION` giver `JOINED` (med `"status": "CLOSED"` og `"status": "UPCOMING"`), og begge `PLACE_BID` giver `"code": "AUCTION_NOT_OPEN"`.

### N8: Ugyldigt beløb

Fane A (som har joinet auktion 1) sender de tre beskeder efter hinanden:

```json
{ "type": "PLACE_BID", "requestId": "n8-negative", "amount": -5 }
```

```json
{ "type": "PLACE_BID", "requestId": "n8-zero", "amount": 0 }
```

```json
{ "type": "PLACE_BID", "requestId": "n8-text", "amount": "mange" }
```

Forventet: alle tre giver `"code": "INVALID_MESSAGE"`.

### N9: Ukendt budgiver

Fane C sender:

```json
{ "type": "JOIN_AUCTION", "requestId": "n9", "auctionId": 1, "bidderId": 999 }
```

Forventet: `"code": "BIDDER_NOT_FOUND"`.

### N10: XSS i et ekstra felt

Fane B sender først, så den igen følger auktion 1:

```json
{ "type": "JOIN_AUCTION", "requestId": "n10-join", "auctionId": 1, "bidderId": 2 }
```

Fane A sender derefter:

```json
{ "type": "PLACE_BID", "requestId": "n10", "amount": 155000, "comment": "<script>alert(1)</script>" }
```

Forventet: fane A får `"code": "INVALID_MESSAGE"`, og svaret indeholder ikke teksten fra `comment`. **Fane B modtager ingenting**, og der er ikke afgivet noget bud.

### N11: Handshake fra en fremmed origin

Åbn en ny fane, tilføj headeren `Origin: https://evil.example` under **Headers**, og tryk **Connect**.

Forventet: forbindelsen bliver ikke oprettet, og Postman viser HTTP 403.

### N12: Samtidige bud

Kan ikke laves pålideligt i hånden. Testen findes i JUnit: `BidStreamTest` (over WebSocket) og `BiddingServiceConcurrencyTest` (direkte mod databasen).
