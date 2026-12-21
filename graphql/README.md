# graphql – watchlists og anmeldelser af sælgere

GraphQL-API'et i auktionsplatformen. Alle kan søge i sælgere og auktioner og læse sælgernes anmeldelser. En indlogget bruger kan desuden holde en watchlist over auktioner og anmelde sælgere.

Bygget med Java 21, Spring Boot 4, Spring for GraphQL og JDBC. Data ligger i schemaet `graphql` i den fælles PostgreSQL fra `db/`. API'et deler hverken tabeller, brugere eller tokens med de andre API'er.

## Start

Kræver Java 21 og Docker. Maven skal ikke installeres, for `mvnw` henter selv den rigtige version.

```bash
# 1. Start den fælles database (kør fra db/-mappen)
docker compose up -d

# 2. Start API'et (kør fra graphql/-mappen)
./mvnw spring-boot:run
```

På Windows hedder kommandoen i trin 2 `.\mvnw.cmd spring-boot:run`.

API'et har ét endpoint uden versionsnummer: `POST http://localhost:8083/graphql`. Ved opstart opretter det selv schemaet `graphql`, tabellerne og fast seed-data. Der er en GraphiQL-klient til demo på `http://localhost:8083/graphiql`. Den henter sine scripts fra `esm.sh`, så browseren skal have internetadgang.

## Nulstil data

Postman-testene forudsætter frisk seed-data. Stop API'et, og kør:

```bash
docker exec auction-postgres psql -U auction -d auction -c "DROP SCHEMA IF EXISTS graphql CASCADE"
```

Kommandoen er den samme i PowerShell. Næste gang API'et starter, opretter det schema, tabeller og seed-data igen. De andre API'ers data bliver ikke rørt.

Brug ikke `docker compose down -v` i `db/` til at nulstille. Det sletter hele den fælles database.

## Seed-data

Passwords gælder kun lokal udvikling. Databasen indeholder kun bcrypt-hashes af dem.

| Bruger | Brugernavn | Password | Watchlist | Har anmeldt |
|---|---|---|---|---|
| 1 | `anna` | `hemmelig-anna` | Auktion 2 | Sælger 2 |
| 2 | `bo` | `hemmelig-bo` | Auktion 1 og 3 | Sælger 1 |
| 3 | `clara` | `hemmelig-clara` | Tom | Sælger 1 |
| 4 | `david` | `hemmelig-david` | Tom | Sælger 3 |

| Sælger | Navn | Anmeldelser | Gennemsnit | Auktion |
|---|---|---|---|---|
| 1 | Retro Møbler | 2 (bo: 5, clara: 4) | 4.5 | 1: Teaktræsskænk fra 1960'erne |
| 2 | Cykelkælderen | 1 (anna: 3) | 3.0 | 2: Racercykel med stålstel |
| 3 | Galleri Nord | 1 (david: 5) | 5.0 | 3: Signeret litografi |
| 4 | Urmager Holm | Ingen | `null` | 4: Mekanisk armbåndsur fra 1970'erne |

## Skema og operationer

SDL-skemaet ligger i `src/main/resources/graphql/schema.graphqls`. Operationerne er:

| Operation | Type | Login | Beskrivelse |
|---|---|---|---|
| `sellers(search, first, after)` | Query | Nej | Sælgere med søgning i navn og beskrivelse og cursor-pagination |
| `seller(id)` | Query | Nej | Én sælger med `averageRating`, `reviewCount` og `reviews`. `null`, hvis sælgeren ikke findes |
| `auctions(search, first, after)` | Query | Nej | Auktioner med søgning i titlen og cursor-pagination |
| `me` | Query | Ja | Den indloggede bruger med `watchlist` |
| `login(username, password)` | Mutation | Nej | Returnerer et bearer-token |
| `logout` | Mutation | Ja | Tilbagekalder det token, kaldet er lavet med |
| `addToWatchlist(auctionId)` | Mutation | Ja | Sætter en auktion på brugerens watchlist |
| `removeFromWatchlist(auctionId)` | Mutation | Ja | `true`, hvis auktionen blev fjernet, og `false`, hvis den ikke stod på watchlisten |
| `createSellerReview(input)` | Mutation | Ja | Opretter en anmeldelse. En bruger kan anmelde hver sælger én gang |

### Pagination

`sellers` og `auctions` bruger cursor-pagination med `first` og `after`. Svaret har `totalCount`, `pageInfo { hasNextPage endCursor }` og `edges { cursor node }`. Næste side hentes ved at sende `endCursor` som `after`. `first` er 10 som standard og må højst være 100.

```graphql
query SellersPage($search: String, $first: Int, $after: String) {
  sellers(search: $search, first: $first, after: $after) {
    totalCount
    pageInfo { hasNextPage endCursor }
    edges { cursor node { id name averageRating } }
  }
}
```

Variabler til side 1: `{ "search": "st", "first": 2 }`. Til side 2 tilføjes `"after": "<endCursor fra side 1>"`.

### Write-then-read

`SellerReview` har feltet `seller`, så klienten kan hente sælgerens nye gennemsnit i samme kald, som opretter anmeldelsen:

```graphql
mutation CreateSellerReview($input: CreateSellerReviewInput!) {
  createSellerReview(input: $input) {
    id
    comment
    seller { averageRating reviewCount }
  }
}
```

Variabler: `{ "input": { "sellerId": "3", "rating": 4, "comment": "Flot litografi." } }`

### Indlejrede felter

`Seller.reviews`, `Auction.seller`, `SellerReview.seller` og `WatchlistEntry.auction` hentes med `@BatchMapping`. En side med 4 sælgere og deres anmeldelser giver derfor 3 SQL-forespørgsler (siden, antallet og alle anmeldelserne) og ikke én per sælger.

## Login og token

`login` og `logout` er mutationer, og tokenet sendes i headeren `Authorization: Bearer <token>`.

1. `login` tjekker passwordet mod bcrypt-hashen i `users` og laver et token af 32 tilfældige bytes (`SecureRandom`, base64url, 43 tegn).
2. Klienten får tokenet denne ene gang. Databasen får kun SHA-256-hashen (`access_tokens.token_hash`) og et udløb 60 minutter senere.
3. Ved hvert kald læser `BearerTokenInterceptor` headeren, hasher tokenet og slår hashen op. Tokenet gælder kun, hvis det hverken er udløbet eller tilbagekaldt.
4. Brugeren lægges i GraphQL-konteksten. De felter, der kræver login, tjekker selv konteksten og svarer `UNAUTHENTICATED`, hvis brugeren mangler. De åbne felter virker uden token.
5. `logout` sætter `revoked_at` på det token, kaldet er lavet med. Brugerens andre tokens virker stadig.

En læk af tabellen `access_tokens` giver altså ingen brugbare tokens, for hashen kan ikke bruges som token. Ukendt bruger og forkert password giver samme fejl (`INVALID_CREDENTIALS`) og tager lige lang tid, så svaret afslører ikke, hvilke brugernavne der findes.

## Fejl

GraphQL-fejl står i `errors` i svaret, og HTTP-status er 200. Hver fejl fra API'et har en kode i `extensions.code`:

```json
{
  "errors": [
    {
      "message": "Du skal være logget ind. Send et gyldigt token i headeren Authorization: Bearer <token>",
      "path": ["me"],
      "extensions": { "code": "UNAUTHENTICATED", "classification": "UNAUTHORIZED" }
    }
  ],
  "data": null
}
```

| Kode | Hvornår |
|---|---|
| `UNAUTHENTICATED` | Feltet kræver login, og tokenet mangler, er ukendt, udløbet eller tilbagekaldt |
| `INVALID_CREDENTIALS` | `login` med ukendt bruger eller forkert password |
| `NOT_FOUND` | Auktionen eller sælgeren i en mutation findes ikke |
| `VALIDATION_ERROR` | Ugyldigt argument: `id`, `first`, `after`, `search`, `rating` eller `comment` |
| `ALREADY_EXISTS` | Auktionen står allerede på watchlisten, eller brugeren har allerede anmeldt sælgeren |
| `QUERY_TOO_COMPLEX` | Forespørgslen er dybere end 8 eller har flere end 100 felter |
| `INTERNAL_ERROR` | Uventet fejl på serveren, fx at databasen er nede. Detaljerne står kun i serverens log |

Syntaksfejl og forespørgsler, der ikke passer til skemaet (fx et ukendt felt), afvises af GraphQL-biblioteket selv. De har ingen `code`, men `extensions.classification` er `InvalidSyntax` eller `ValidationError`.

Kald, der slet ikke er GraphQL-kald, får en HTTP-fejl: 415 hvis `Content-Type` ikke er `application/json`, 405 for `GET`, 403 fra en origin uden for whitelisten og 400 hvis bodyen ikke er JSON.

## Sikkerhed

- **SQL injection:** Al SQL ligger som faste tekster i `repository/` og bruger navngivne parametre (prepared statements). Ingen SQL bygges ved at sætte strenge sammen. Id'er skal desuden være positive heltal, og `%` og `_` i `search` søges som almindelige tegn.
- **XSS:** Alt input valideres på længde og format, og fejlbeskeder gentager aldrig klientens tekst. Fri tekst (`comment`) HTML-escapes, før den gemmes, så `<script>` bliver til `&lt;script&gt;`. Svar fra `/graphql` er JSON med headerne `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'; base-uri 'none'` og `X-Content-Type-Options: nosniff`. `/graphiql` får ikke headeren, for siden skal kunne køre sine scripts.
- **CSRF:** API'et bruger ingen cookies eller sessioner. Tokenet sendes kun i `Authorization`, som en browser ikke vedhæfter af sig selv. Kun `POST` med `Content-Type: application/json` bliver udført, så en HTML-formular på en fremmed side (som kun kan sende `application/x-www-form-urlencoded`, `multipart/form-data` og `text/plain`) får HTTP 415. Kald fra browsere er begrænset til en CORS-whitelist (`graphql.allowed-origins`), og andre origins får HTTP 403.
- **Misbrug:** Typerne peger på hinanden i ring (`Seller` → `reviews` → `seller`), så `QueryLimitInstrumentation` afviser forespørgsler, der er dybere end 8 eller har flere end 100 felter. Aliaser og fragmenter tæller med, hver gang de bruges, og forespørgslen stoppes, før noget felt udføres. `first` må højst være 100. Introspektion (som GraphiQL og Postman bruger til at hente skemaet) tælles ikke med.
- **Passwords og tokens:** Passwords gemmes som bcrypt-hashes og tokens som SHA-256-hashes. Svar har `Cache-Control: no-store`, og stack traces og SQL-fejl logges kun på serveren.

Der er ingen rate limiting på `login`. Det er ikke et krav i projektet.

## Konfiguration

Standardværdierne passer til `db/.env.example`. De kan overstyres med miljøvariabler:

| Miljøvariabel | Standard | Betydning |
|---|---|---|
| `POSTGRES_HOST` | `localhost` | Databaseserver |
| `POSTGRES_PORT` | `5432` | Databaseport |
| `POSTGRES_DB` | `auction` | Database |
| `POSTGRES_USER` | `auction` | Bruger |
| `POSTGRES_PASSWORD` | `auction` | Password (kun lokal udvikling) |
| `SERVER_PORT` | `8083` | API'ets port |
| `GRAPHQL_ALLOWED_ORIGINS` | `http://localhost:8083,http://127.0.0.1:8083` | CORS-whitelist, adskilt med komma |
| `GRAPHQL_TOKEN_LIFETIME` | `60m` | Så længe gælder et token efter login |
| `GRAPHQL_MAXIMUM_QUERY_DEPTH` | `8` | Dybeste tilladte forespørgsel |
| `GRAPHQL_MAXIMUM_QUERY_COMPLEXITY` | `100` | Største antal felter i én forespørgsel |
| `GRAPHQL_MAXIMUM_PAGE_SIZE` | `100` | Største værdi af `first` |

Skal frontenden i `frontend/` kalde API'et fra en anden adresse, så tilføj dens origin til `GRAPHQL_ALLOWED_ORIGINS`.

## Tests

### JUnit (kan køres uden db/)

```bash
./mvnw test
```

Testene starter API'et på en tilfældig port mod en PostgreSQL 18 i Testcontainers (kræver kun, at Docker kører) og kalder det over HTTP med `HttpGraphQlTester`. De bruger de samme SQL-filer som API'et og rører ikke den fælles database.

| Testklasse | Dækker |
|---|---|
| `SellerQueryTest` | P1, P2, N11 (`search`), N13, N16, alias og fragment, jokertegn i søgning, ugyldigt id og ugyldig cursor |
| `AuctionQueryTest` | `auctions` med sælger, søgning, pagination og tidspunkter i ISO 8601 |
| `AuthenticationTest` | P3, P8, N1, N2, N3, N4, N5, N6, N11 (`username`), token-hash i databasen og udløb efter 60 minutter |
| `WatchlistTest` | P4, P5, P7, N8 (auktion), N9, og at brugere kun ser og ændrer deres egen watchlist |
| `SellerReviewTest` | P6, N7, N8 (sælger), N10, N12, kommentarens længde og SQL injection i `comment` |
| `SecurityTest` | N14, N15, CORS, sikkerhedsheadere, introspektion, og at interne fejl ikke afslører detaljer |
| `DatabaseInitializationTest` | Tabeller kun i schemaet `graphql`, seed-data, og at SQL-filerne kan køres igen uden at ændre data |

### Postman

`tests/postman/graphql.postman_collection.json` er den eksporterede collection med de positive (P1 til P8) og negative (N1 til N16) tests. `tests/postman/README.md` beskriver, hvordan den importeres og køres.

## Demo-drejebog

1. `docker compose up -d` i `db/`, hvis containeren ikke allerede kører.
2. Nulstil schemaet (se "Nulstil data"), så seed-data er frisk.
3. `./mvnw spring-boot:run` i `graphql/`.
4. Kør Postman-collectionen fra toppen (logger ind som `anna`). Alle tests er grønne.
5. Åbn `http://localhost:8083/graphiql`, og kør `sellers` med søgning og pagination (se "Pagination").
6. Kør `{ me { username } }` uden token. Svaret er `UNAUTHENTICATED`.
7. Kør `mutation { login(username: "bo", password: "hemmelig-bo") }`, og kopiér tokenet til fanen **Headers**: `{ "Authorization": "Bearer <token>" }`.
8. Kør `{ me { username watchlist { addedAt auction { title seller { name } } } } }`. Watchlisten har auktion 3 og 1.
9. Kør `createSellerReview` på sælger 3 med rating 4 (se "Write-then-read"). `averageRating` går fra 5 til 4.5 i samme kald.
10. Vis, at databasen kun har hashen af tokenet:

```bash
docker exec auction-postgres psql -U auction -d auction -c "SELECT user_id, token_hash, expires_at, revoked_at FROM graphql.access_tokens"
```

11. Kør `mutation { logout }` og derefter `{ me { username } }` med samme token. Svaret er `UNAUTHENTICATED`.

## Mappestruktur

```
graphql/
├── pom.xml, mvnw, mvnw.cmd, .mvn/
├── src/main/java/dk/ek/auction/graphql/
│   ├── config/        indstillinger og CORS-whitelist
│   ├── controller/    resolvers for queries, mutationer og indlejrede felter
│   ├── error/         fejlkoder og oversættelse af fejl til GraphQL-fejl
│   ├── model/         typerne fra skemaet som Java-records
│   ├── pagination/    cursors og sider
│   ├── repository/    SQL mod databasen
│   ├── security/      bearer-token, adgang på feltniveau, grænser for forespørgsler og sikkerhedsheadere
│   ├── service/       forretningsregler for login, watchlists og anmeldelser
│   └── validation/    validering af input
├── src/main/resources/
│   ├── application.yml
│   ├── database/      01_schema.sql og 02_seed.sql, som køres ved opstart
│   └── graphql/       schema.graphqls (SDL)
├── src/test/java/     integrationstests
└── tests/postman/     Postman-collection og vejledning
```
