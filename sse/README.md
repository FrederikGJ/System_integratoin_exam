# sse – følg auktioner live

Server-Sent Events-API'et i auktionsplatformen. Tilskuere følger pris, bud og nedtælling live i browseren. Budene kommer fra gRPC-API'et, og dette API læser dem i dets database uden at kunne ændre noget.

## Start

1. Start den fælles database. Kør fra `db/`-mappen:

   ```bash
   docker compose up -d
   ```

2. Start gRPC-API'et ved at køre `main` i `GrpcApplication`. Det opretter tabellerne og tager imod bud.
3. Start SSE-API'et ved at køre `main` i `SseApplication`.
4. Åbn `http://localhost:8086` i en browser, og tryk **Følg auktion**.

## Streamen

`GET /sse/v1/auctions/{auctionId}` svarer med `text/event-stream` og holder forbindelsen åben:

| Hændelse | Hvornår | Indhold |
|---|---|---|
| `auction` | Med det samme | Hele auktionen, som den ser ud nu |
| `bid` | Når nogen byder | Budgiver, beløb og tidspunkt |
| `countdown` | Cirka hvert 10. sekund, og når en auktion åbner | Status og sekunder tilbage |
| `closed` | Når auktionen slutter | Resultatet. Derefter lukker streamen |

Alle beløb er i øre. Ryger forbindelsen, forbinder browserens `EventSource` selv igen og får en ny `auction`. Efter `closed` skal klienten selv kalde `close()`, ellers forbinder den igen.

## Sikkerhed

- **SQL injection:** Id'et skal være et helt tal, og al SQL bruger navngivne parametre. Databaseforbindelsen kan kun læse.
- **XSS:** Data sendes som JSON, og siden viser dem med `textContent`. Fejl gentager aldrig klientens tekst.
- **CSRF:** API'et bruger ingen cookies og kan ikke ændre noget. Websider fra fremmede origins får HTTP 403.

## Tests

Testene forudsætter, at de fire trin under **Start** er gjort.

### Nulstil data

Gør det før en demo, så auktionerne starter forfra med deres oprindelige priser og tidspunkter:

1. Stop `GrpcApplication`.
2. Slet gRPC-API'ets data. De andre API'ers data bliver ikke rørt. Kommandoen er den samme i PowerShell, macOS og Linux:

   ```bash
   docker exec auction-postgres psql -U auction -d auction -c "DROP SCHEMA IF EXISTS grpc CASCADE"
   ```

3. Start `GrpcApplication` igen. Det opretter tabeller og seed-data på ny.
4. Tryk **Følg auktion** igen i browseren.

### Live-test: fire budgivere

Følg auktion 1 på `http://localhost:8086`, og start budgiverne i en PowerShell-terminal fra `sse/`-mappen (kræver `grpcurl`):

```powershell
powershell -ExecutionPolicy Bypass -File src/test/run_bidders.ps1
```

anna, bo, clara og david byder nu på skift over gRPC, ét bud hvert 5. sekund, til du stopper med Ctrl+C.

Forventet: hvert bud, der bliver skrevet i terminalen, dukker op på siden inden for cirka et sekund, uden at siden bliver genindlæst. Pris, højeste budgiver og antal bud følger med.

Vælg en anden auktion eller et andet tempo sådan her:

```powershell
powershell -ExecutionPolicy Bypass -File src/test/run_bidders.ps1 -AuctionId 2 -SecondsBetweenBids 2
```

### Postman

Træk `src/test/sse.postman_collection.json` ind i Postman, og kør hele samlingen:

| Test | Kald | Forventet |
|---|---|---|
| P1 | Følg auktion 3, som er slut | 200, `auction` og `closed`, og streamen lukker |
| N1 | Auktionen findes ikke | 404 |
| N2 | Id er ikke et tal | 400 |
| N3 | SQL injection i id | 400, og svaret gentager ikke teksten |
| N4 | XSS i id | 400, og svaret gentager ikke teksten |
| N5 | `POST` til streamen | 405 |
| N6 | Fremmed origin | 403 |
