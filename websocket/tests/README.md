# Python-tests til WebSocket-API'et

Disse tests supplerer JUnit-testene i `src/test/java/`. JUnit dækker alle de positive (P1 til P5) og negative (N1 til N12) testcases, og dem gentager Python-testene ikke. Her ligger kun tests af det, JUnit ikke tester.

Testene er skrevet i Python med pytest og taler med det kørende API på `localhost:8085` over rigtige WebSocket-forbindelser, ligesom en klient gør.

## Forberedelse

Kræver Python 3.11 eller nyere, og at databasen og API'et kører:

```bash
# 1. Start den fælles database (kør fra db/-mappen)
docker compose up -d

# 2. Start API'et (kør fra websocket/-mappen)
./mvnw spring-boot:run
```

Opret derefter et venv i denne mappe, og installer afhængighederne. Det skal kun gøres én gang.

```bash
# macOS/Linux (kør fra websocket/tests/)
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
```

```powershell
# Windows (PowerShell, kør fra websocket\tests\)
py -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

## Kør testene

Med venv'et aktiveret (kør fra `websocket/tests/`):

```bash
pytest            # alle tests
pytest -v         # én linje per test, god til demo
```

Kommandoerne er de samme i PowerShell.

## Hvad testene dækker

| Test | Dækker | Hvad JUnit tester i forvejen |
|---|---|---|
| `test_get_auction_without_bids_uses_starting_price_as_minimum_next_bid` | En auktion uden bud: `minimumNextBid` er startprisen, og `bidCount` er 0 | P1 på en auktion med bud |
| `test_bid_placed_event_has_no_request_id` | `BID_PLACED` har intet `requestId`, heller ikke hos afsenderen | Resten af felterne i `BID_PLACED` (P3) |
| `test_closed_connection_does_not_disturb_remaining_participants` | Når en deltager lukker forbindelsen, kan de andre stadig byde og modtage bud | Intet om lukkede forbindelser |
| `test_unexpected_database_error_returns_internal_error_and_rolls_back_bid` | `INTERNAL_ERROR` uden detaljer til klienten, og prisændringen rulles tilbage sammen med buddet | De syv andre fejlkoder |
| `test_longest_valid_request_id_is_echoed_in_reply` | Et `requestId` på 64 tegn med bogstaver, tal, `-` og `_` accepteres | At 65 tegn og specialtegn afvises |
| `test_auction_id_zero_returns_invalid_message` | `auctionId` 0 afvises, fordi et id skal være et positivt tal | Tekst i `auctionId` (N4) |
| `test_handshake_with_malformed_origin_is_rejected_without_details` | En `Origin`, der ikke kan læses som en adresse, opretter ingen forbindelse og får ingen detaljer tilbage | Kun origins, der kan læses (N11) |
| `test_handshake_response_sets_no_cookie` | Handshaket sætter ingen cookie | Intet om cookies |

Hver test dækker én ting, som ingen JUnit-test rammer. Flere inputvarianter af en regel, som JUnit allerede tester, er med vilje udeladt.

To ting er værd at vide om enkelte tests:

- Testen af `INTERNAL_ERROR` fremkalder med vilje en databasefejl ved at stille tælleren for bud-id'er tilbage, så det næste bud får et id, der allerede er brugt. Den giver derfor en fejl med stack trace i API'ets log. Det er forventet.
- En `Origin`, der ikke kan læses som en adresse (fx `http://localhost:notaport`), får i dag HTTP 500 og ikke 403. Testen kontrollerer derfor kun, at forbindelsen ikke oprettes, og at svaret ikke afslører detaljer fra serveren.

Timeout på inaktive forbindelser (30 minutter) er hverken testet her eller i JUnit.

## Testene nulstiller seed-data

Før hver test tømmer testene tabellerne `bidders`, `auctions` og `bids` i schemaet `websocket` og indsætter seed-data igen fra API'ets egen fil `src/main/resources/database/02_seed.sql`. Det samme sker, når testkørslen er færdig. Derfor kan testene køres i vilkårlig rækkefølge og så mange gange, det skal være, og API'et skal ikke genstartes imellem.

Det betyder også, at bud afgivet i demo-klienten forsvinder, når testene køres. De andre API'ers schemaer bliver ikke rørt.

## Indstillinger

Standardværdierne passer til `application.yml` og `db/.env.example`. De kan overstyres med miljøvariabler. Databasevariablerne hedder det samme som dem, API'et bruger:

| Miljøvariabel | Standard | Betydning |
|---|---|---|
| `WEBSOCKET_URL` | `ws://localhost:8085/ws/v1/bidding` | Adressen på API'et |
| `POSTGRES_HOST` | `localhost` | Databaseserver |
| `POSTGRES_PORT` | `5432` | Databaseport |
| `POSTGRES_DB` | `auction` | Database |
| `POSTGRES_USER` | `auction` | Bruger |
| `POSTGRES_PASSWORD` | `auction` | Password (kun lokal udvikling) |

## Filer

```
websocket/tests/
├── requirements.txt            pytest, websockets og psycopg
├── settings.py                 adresser og databaseforbindelse
├── conftest.py                 fixtures: nulstilling af seed-data, forbindelser og optælling af bud
├── bidding_client.py           WebSocket-klient, beskedbyggere og kontrol af ERROR-svar
├── test_get_auction.py
├── test_bid_stream.py
├── test_message_validation.py
└── test_handshake_origin.py
```
