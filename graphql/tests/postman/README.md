# Postman-tests til GraphQL-API'et

`graphql.postman_collection.json` er den eksporterede collection med positive (P) og negative (N) tests. De samme tests findes som JUnit-tests i `src/test/java/`, hvor også N6 (udløbet token) er med.

## Forberedelse

1. Start `db/` og API'et, og nulstil schemaet først, så seed-data er frisk (se `README.md` i `graphql/`). P6 og N12 opretter anmeldelser, som kun kan oprettes én gang, så collectionen skal køres mod frisk seed-data.
2. I Postman: **Import**, og vælg `graphql.postman_collection.json`.
3. Vælg collectionen, tryk **Run**, og kør alle requests i den rækkefølge, de står i. Mappen "Positive tests" skal køres før "Negative tests".

Collectionen kan også køres fra en terminal med Newman (kræver Node.js). Kør fra `graphql/tests/postman/`:

```bash
npx newman run graphql.postman_collection.json
```

Kommandoen er den samme i PowerShell.

## Variabler

Collectionen har sine egne variabler, så der skal ikke oprettes et environment.

| Variabel | Værdi | Bruges til |
|---|---|---|
| `baseUrl` | `http://localhost:8083` | API'ets adresse |
| `username` | `anna` | Brugeren, der logges ind som |
| `password` | `hemmelig-anna` | Brugerens password (kun lokal udvikling) |
| `token` | Sættes af P3 | Sendes i `Authorization: Bearer {{token}}` i de requests, der kræver login |
| `endCursor` | Sættes af P1a | Sendes som `after` i P1b |

Alle requests bruger GraphQL-variabler i stedet for hardcodede værdier i selve forespørgslen.

## Positive tests

| Test | Request | Forventet |
|---|---|---|
| P1a | `sellers(search: "st", first: 2)` | `totalCount` 3, Retro Møbler og Cykelkælderen, `hasNextPage` true. Gemmer `endCursor` |
| P1b | `sellers(search: "st", first: 2, after: {{endCursor}})` | Galleri Nord, `hasNextPage` false |
| P2a | `seller(id: 1)` med `reviews` | `averageRating` 4.5, `reviewCount` 2, anmeldelser fra bo og clara |
| P2b | To sælgere med aliaserne `firstSeller` og `secondSeller` og fragmentet `sellerSummary` | Retro Møbler og Cykelkælderen i ét svar |
| P3 | `login` | Et token på 43 tegn og ingen cookie. Gemmer tokenet i `{{token}}` |
| P4 | `me { watchlist }` | Brugeren anna med auktion 2 på watchlisten |
| P5 | `addToWatchlist(auctionId: 1)` | Auktion 1 med `addedAt` |
| P6 | `createSellerReview` på sælger 1 med rating 3 | Anmeldelsen, og sælgerens `averageRating` er 4 og `reviewCount` 3 i samme svar |
| P7 | `removeFromWatchlist(auctionId: 1)` | `true` |
| P8 | `logout` | `true` |

## Negative tests

GraphQL-fejl har HTTP-status 200 og en kode i `errors[0].extensions.code`.

| Test | Request | Forventet |
|---|---|---|
| N1 | `login` med forkert password | `INVALID_CREDENTIALS` |
| N2 | `login` med ukendt bruger | `INVALID_CREDENTIALS` med samme besked som N1 |
| N3 | `addToWatchlist` uden token | `UNAUTHENTICATED` |
| N4 | `addToWatchlist` med et token, API'et ikke har udstedt | `UNAUTHENTICATED` |
| N5 | `me` med tokenet fra P3 efter logout i P8 | `UNAUTHENTICATED` |
| Forberedelse | `login` igen | Nyt token i `{{token}}` til N7 til N12 |
| N7 | `createSellerReview` med rating 6 | `VALIDATION_ERROR` |
| N8a | `addToWatchlist(auctionId: 9999)` | `NOT_FOUND` |
| N8b | `createSellerReview` på sælger 9999 | `NOT_FOUND` |
| N9 | `addToWatchlist(auctionId: 2)`, som allerede står på watchlisten | `ALREADY_EXISTS` |
| N10 | `createSellerReview` på sælger 2, som anna allerede har anmeldt | `ALREADY_EXISTS` |
| N11a | `sellers(search: "' OR '1'='1")` | Ingen fejl og `totalCount` 0 |
| N11b | `login` med brugernavnet `anna' OR '1'='1` | `INVALID_CREDENTIALS` |
| N12 | `createSellerReview` med kommentaren `<script>alert('xss')</script>` | Kommentaren kommer tilbage som `&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt;` |
| N13 | `sellers` med det ukendte felt `passwordHash` | Valideringsfejl med `classification` `ValidationError` |
| N14a | En forespørgsel med dybde 9 | `QUERY_TOO_COMPLEX` |
| N14b | 51 aliaser af `seller` (102 felter) | `QUERY_TOO_COMPLEX` |
| N15 | `POST` som formular (`application/x-www-form-urlencoded`) med gyldigt token | HTTP 415, og ingenting bliver udført |
| N16 | `sellers(first: 101)` | `VALIDATION_ERROR` |

### N6: Udløbet token

Kan ikke laves i Postman uden at vente 60 minutter. Testen findes i JUnit: `AuthenticationTest` flytter tokenets udløb tilbage i tiden i databasen og får `UNAUTHENTICATED`.

### Tjek i databasen

Efter en kørsel kan det ses, at tokens kun er gemt som hashes, og at kommentaren fra N12 er gemt escapet:

```bash
docker exec auction-postgres psql -U auction -d auction -c "SELECT user_id, token_hash, revoked_at FROM graphql.access_tokens"
docker exec auction-postgres psql -U auction -d auction -c "SELECT id, seller_id, rating, comment FROM graphql.seller_reviews ORDER BY id"
```
