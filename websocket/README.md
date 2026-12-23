# websocket – realtidsbud over WebSocket

WebSocket-API'et i auktionsplatformen. En klient kan hente en auktion med én forespørgsel (unary) og åbne en tovejs-stream, hvor den sender bud og samtidig modtager de andre budgiveres bud (bidirectional streaming). Det er de samme to operationer som i gRPC-API'et.

Bygget med Java 21, Spring Boot 4 og rå WebSocket med JSON-beskeder. Data ligger i schemaet `websocket` i den fælles PostgreSQL fra `db/`.

## Start

Kræver Java 21 og Docker. Maven skal ikke installeres, for `mvnw` henter selv den rigtige version.

```bash
# 1. Start den fælles database (kør fra db/-mappen)
docker compose up -d

# 2. Start API'et (kør fra websocket/-mappen)
./mvnw spring-boot:run
```

På Windows hedder kommandoen i trin 2 `.\mvnw.cmd spring-boot:run`.

API'et lytter på `ws://localhost:8085/ws/v1/bidding`. Ved opstart opretter det selv schemaet `websocket`, tabellerne og fast seed-data. Der er en lille demo-klient på `http://localhost:8085/`.

## Nulstil data

Seed-auktionernes tidspunkter er relative til det øjeblik, de bliver indsat. Nulstil derfor schemaet kort før en demo. Stop API'et, og kør:

```bash
docker exec auction-postgres psql -U auction -d auction -c "DROP SCHEMA IF EXISTS websocket CASCADE"
```

Kommandoen er den samme i PowerShell. Næste gang API'et starter, opretter det schema, tabeller og seed-data igen. De andre API'ers data bliver ikke rørt.

Brug ikke `docker compose down -v` i `db/` til at nulstille. Det sletter hele den fælles database.

## Seed-data

Alle beløb er i øre (150000 er 1.500,00 kr.).

| Auktion | Titel | Tilstand | Pris | Mindste forhøjelse |
|---|---|---|---|---|
| 1 | Teaktræsskænk fra 1960'erne | Åben, 2 bud, david fører | 145000 | 5000 |
| 2 | Racercykel med stålstel | Åben, ingen bud | 250000 (startpris) | 10000 |
| 3 | Signeret litografi | Lukkede i går, anna vandt | 75000 | 2500 |
| 4 | Mekanisk armbåndsur fra 1970'erne | Starter om 7 dage | 300000 (startpris) | 10000 |

Budgivere: 1 `anna`, 2 `bo`, 3 `clara`, 4 `david`.

## Protokol

Alle beskeder er JSON i tekst-frames på én forbindelse. Klienten vælger selv `requestId` (1 til 64 tegn: bogstaver, tal, `-` og `_`), og serveren sender det tilbage i svaret.

### Klient til server

```json
{ "type": "GET_AUCTION",  "requestId": "r1", "auctionId": 1 }
{ "type": "JOIN_AUCTION", "requestId": "r2", "auctionId": 1, "bidderId": 2 }
{ "type": "PLACE_BID",    "requestId": "r3", "amount": 150000 }
```

| Type | Operation | Svar |
|---|---|---|
| `GET_AUCTION` | Unary: henter én auktion | Præcis ét `AUCTION` (eller `ERROR`) |
| `JOIN_AUCTION` | Åbner bud-streamen for en budgiver på en auktion | `JOINED`, og derefter `BID_PLACED` for hvert nyt bud på auktionen |
| `PLACE_BID` | Sender et bud på den auktion, forbindelsen har joinet | `BID_PLACED` til alle på auktionen (eller `ERROR` til afsenderen) |

En ny `JOIN_AUCTION` på samme forbindelse flytter forbindelsen til den nye auktion. Streamen slutter, når klienten lukker forbindelsen.

### Server til klient

```json
{ "type": "AUCTION", "requestId": "r1", "auction": { "id": 1, "title": "Teaktræsskænk fra 1960'erne", "description": "...", "sellerName": "Retro Møbler", "startingPrice": 100000, "minimumIncrement": 5000, "currentPrice": 145000, "minimumNextBid": 150000, "highestBidderName": "david", "startsAt": "2026-12-19T14:08:34.090782Z", "endsAt": "2027-01-20T14:08:34.090782Z", "status": "OPEN", "bidCount": 2 } }
{ "type": "JOINED", "requestId": "r2", "auction": { "...": "samme form som ovenfor" } }
{ "type": "BID_PLACED", "auctionId": 1, "bidId": 6, "bidderId": 2, "bidderName": "bo", "amount": 150000, "placedAt": "2026-12-21T14:08:59.047657Z" }
{ "type": "ERROR", "requestId": "r3", "code": "BID_TOO_LOW", "message": "Buddet skal være mindst 155000" }
```

- `status` er `UPCOMING`, `OPEN` eller `CLOSED` og udledes af `startsAt` og `endsAt`.
- `minimumNextBid` er startprisen, hvis ingen har budt, og ellers `currentPrice + minimumIncrement`.
- `highestBidderName` er `null`, hvis ingen har budt.
- `BID_PLACED` sendes til alle, der har joinet auktionen, også afsenderen. Den har intet `requestId`.
- `ERROR` sendes kun til den klient, der lavede fejlen, og forbindelsen forbliver åben. `requestId` er `null`, hvis det ikke kunne læses.

### Fejlkoder

| Kode | Hvornår | Tilsvarende gRPC-status |
|---|---|---|
| `INVALID_MESSAGE` | Ugyldig JSON, manglende felt, forkert type, ukendt felt | `INVALID_ARGUMENT` |
| `UNKNOWN_TYPE` | `type` findes ikke i protokollen | `UNIMPLEMENTED` |
| `AUCTION_NOT_FOUND` | Auktionen findes ikke | `NOT_FOUND` |
| `BIDDER_NOT_FOUND` | Budgiveren findes ikke | `NOT_FOUND` |
| `NOT_JOINED` | `PLACE_BID` før `JOIN_AUCTION` | `FAILED_PRECONDITION` |
| `AUCTION_NOT_OPEN` | Auktionen er lukket eller ikke startet | `FAILED_PRECONDITION` |
| `BID_TOO_LOW` | Buddet er under `minimumNextBid` | `FAILED_PRECONDITION` |
| `INTERNAL_ERROR` | Uventet fejl på serveren, fx at databasen er nede | `INTERNAL` |

### Sammenhæng med gRPC

| gRPC | WebSocket |
|---|---|
| `rpc GetAuction` (unary) | `GET_AUCTION` ind, `AUCTION` ud |
| `rpc BidStream` (bidirectional), besked `JoinAuction` | `JOIN_AUCTION` ind, `JOINED` ud |
| `rpc BidStream`, besked `PlaceBid` | `PLACE_BID` ind, `BID_PLACED` ud til alle på auktionen |
| Afvist bud | `ERROR` med en af fejlkoderne ovenfor |
| `onCompleted` | Klienten lukker forbindelsen |

## Sikkerhed

- **SQL injection:** Al SQL ligger som faste tekster i `repository/` og bruger navngivne parametre (`:auctionId`). Ingen SQL bygges ved at sætte strenge sammen. Derudover slipper kun hele tal igennem valideringen i `MessageParser`, så `"1; DROP TABLE bids"` afvises, før det når databasen.
- **XSS:** Klienten kan kun sende hele tal, faste typer og et `requestId` uden specialtegn. Ukendte felter afvises, og fejlbeskeder gentager aldrig klientens tekst. Tekst fra databasen sendes som JSON, og demo-klienten indsætter den med `textContent`.
- **CSRF:** For WebSocket hedder truslen Cross-Site WebSocket Hijacking. Serveren afviser handshakes med HTTP 403, hvis `Origin` ikke står på whitelisten (`bidding.allowed-origins` i `application.yml`) eller er samme origin som serveren selv. API'et bruger ingen cookies, så der er heller ingen session at kapre. Klienter uden `Origin`-header (Postman, andre servere) er ikke browsere og bliver ikke afvist.
- **Misbrug:** Beskeder over 4096 tegn lukker forbindelsen med kode 1009, og forbindelser uden trafik i 30 minutter bliver lukket. Stack traces og SQL-fejl logges kun på serveren; klienten får `INTERNAL_ERROR`.

### Samtidige bud

To budgivere kan byde samme beløb i samme millisekund. Et bud accepteres derfor med ét atomart `UPDATE`, der både tjekker reglerne og hæver prisen (se `AuctionRepository`), i samme transaktion som buddet indsættes i `bids`. Rammer `UPDATE` nul rækker, er buddet afvist. Handleren behandler desuden bud på samme auktion ét ad gangen, så `BID_PLACED` sendes ud i samme rækkefølge, som buddene blev accepteret.

## Konfiguration

Standardværdierne passer til `db/.env.example`. De kan overstyres med miljøvariabler:

| Miljøvariabel | Standard | Betydning |
|---|---|---|
| `POSTGRES_HOST` | `localhost` | Databaseserver |
| `POSTGRES_PORT` | `5432` | Databaseport |
| `POSTGRES_DB` | `auction` | Database |
| `POSTGRES_USER` | `auction` | Bruger |
| `POSTGRES_PASSWORD` | `auction` | Password (kun lokal udvikling) |
| `SERVER_PORT` | `8085` | API'ets port |
| `BIDDING_ALLOWED_ORIGINS` | `http://localhost:8085,http://127.0.0.1:8085` | Origin-whitelist, adskilt med komma |
| `BIDDING_MAXIMUM_MESSAGE_LENGTH` | `4096` | Største besked i tegn |
| `BIDDING_IDLE_TIMEOUT` | `30m` | Timeout på inaktive forbindelser |

Skal frontenden i `frontend/` forbinde fra en anden adresse, så tilføj dens origin til `BIDDING_ALLOWED_ORIGINS`.

## Tests

### JUnit (kan køres uden db/)

```bash
./mvnw test
```

Testene starter API'et på en tilfældig port mod en PostgreSQL 18 i Testcontainers (kræver kun, at Docker kører) og taler med det over rigtige WebSocket-forbindelser. De bruger de samme SQL-filer som API'et og rører ikke den fælles database.

| Testklasse | Dækker |
|---|---|
| `GetAuctionTest` | P1, N3, N4 og status for lukket og kommende auktion |
| `BidStreamTest` | P2, P3, P4, N5, N6, N7, N9, N12, første bud og skift af auktion |
| `MessageValidationTest` | N1, N2, N8, N10, ugyldigt `requestId`, manglende felter og for store beskeder |
| `HandshakeOriginTest` | P5 og N11 |
| `BiddingServiceConcurrencyTest` | N12 direkte mod databasen: otte samtidige bud, ét accepteret |
| `DatabaseInitializationTest` | Tabeller kun i schemaet `websocket`, og SQL-filerne kan køres igen uden at ændre data |

### Python (supplerer JUnit)

`tests/` har otte pytest-tests af det, JUnit ikke dækker: `INTERNAL_ERROR`, lukkede forbindelser, `BID_PLACED` uden `requestId`, auktioner uden bud, det længste gyldige `requestId`, `auctionId` nul, en `Origin`, der ikke kan læses, og at handshaket ikke sætter cookies. De gentager ikke P1 til P5 og N1 til N12. Testene taler med det kørende API over WebSocket, så start `db/` og API'et først, og kør derefter fra `websocket/tests/`:

```bash
# macOS/Linux
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
pytest -v
```

```powershell
# Windows (PowerShell)
py -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
pytest -v
```

Testene nulstiller selv schemaet `websocket` til frisk seed-data før hver test, så bud afgivet i demo-klienten forsvinder, når de køres. `tests/README.md` viser, hvad hver test dækker, og hvad JUnit tester i forvejen.

## Demo-drejebog

1. `docker compose up -d` i `db/`, hvis containeren ikke allerede kører.
2. Nulstil schemaet (se "Nulstil data"), så seed-data er frisk.
3. `./mvnw spring-boot:run` i `websocket/`.
4. Postman fane A: forbind til `ws://localhost:8085/ws/v1/bidding`, og send `GET_AUCTION` på auktion 1. Der kommer ét svar (unary).
5. Fane A og B: `JOIN_AUCTION` på auktion 1 som budgiver 1 og 2.
6. A sender `PLACE_BID` med 150000. Begge faner modtager `BID_PLACED` (bidirectional streaming).
7. B sender `PLACE_BID` med 150000. Kun B får `BID_TOO_LOW`.
8. B sender `JOIN_AUCTION` på auktion 3 og byder. Svaret er `AUCTION_NOT_OPEN`.
9. Vis rækkerne i databasen:

```bash
docker exec auction-postgres psql -U auction -d auction -c "SELECT * FROM websocket.bids ORDER BY id DESC LIMIT 5"
```

Trin 4 til 8 kan også vises i demo-klienten ved at åbne `http://localhost:8085/` i to browserfaner.

## Mappestruktur

```
websocket/
├── pom.xml, mvnw, mvnw.cmd, .mvn/
├── src/main/java/dk/ek/auction/websocket/
│   ├── config/        endpoint, origin-whitelist, beskedstørrelse og timeout
│   ├── handler/       modtager beskeder, validerer dem og fordeler dem på operationer
│   ├── protocol/      beskedtyper og fejlkoder
│   ├── service/       forretningsregler for auktioner og bud
│   ├── repository/    SQL mod databasen
│   └── session/       hvilke forbindelser følger hvilken auktion
├── src/main/resources/
│   ├── application.yml
│   ├── database/      01_schema.sql og 02_seed.sql, som køres ved opstart
│   └── static/        demo-klienten
├── src/test/java/     integrationstests i JUnit
└── tests/             pytest-tests af det, JUnit ikke dækker
```
