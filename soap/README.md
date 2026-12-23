# SOAP API og ETL – Live-auktionsplatform

Denne del af eksamensprojektet dækker SOAP API, database-sharding og ETL. SOAP håndterer betaling og afregning efter en vundet auktion. ETL samler brugere og bud fra tre database-shards i en separat statistikdatabase.

Budgivning i realtid hører til gRPC og WebSockets, og liveopdateringer til tilskuere hører til Server-Sent Events. SOAP implementerer ikke selve budgivningen.

## Teknologier og forudsætninger

- Java 21, Spring Boot, Spring Web Services, Spring JDBC og Spring Security.
- SOAP 1.1, XML, XSD og genereret WSDL.
- PostgreSQL 18, Docker og Docker Compose.
- Maven Wrapper og Postman.

## Projektstruktur

```text
System_integratoin_exam/
├── db/
│   ├── docker-compose.yml
│   ├── docker-compose.etl.yml
│   └── etl/
└── soap/
    ├── src/
    │   ├── main/
    │   └── test/
    │       ├── postman/
    │       └── reset_test_data.sql
    ├── mvnw
    ├── mvnw.cmd
    ├── pom.xml
    ├── reset-tests.cmd
    └── README.md
```

## 1. Start databaserne

Kør fra projektets `db/`-mappe:

```bash
docker compose up -d
docker compose -f docker-compose.etl.yml up -d
```

| Container | Database | Lokal port | Formål |
|---|---|---:|---|
| `auction-postgres` | `auction` | 5432 | Centrale auktionsresultater og eksisterende API-data |
| `auction-shard-0` | `auction_shard_0` | 5433 | Shard 0 |
| `auction-shard-1` | `auction_shard_1` | 5434 | Shard 1 |
| `auction-shard-2` | `auction_shard_2` | 5435 | Shard 2 |
| `auction-stats` | `auction_stats` | 5436 | Statistikdatabase |
| `auction-pgadmin` | – | 5050 | Databaseadministration |

Databaserne bruger `auction` som standardbruger og lokal udviklingsadgangskode. `application.yaml` indeholder konfigurerbare databaseforbindelser. Brug miljøvariabler til andre værdier og del aldrig rigtige hemmeligheder i Git.

### Initialisering af ETL-databaser (første opsætning)

Kør følgende fra `db/`, når containerne er klar. SQL-filerne ligger i `db/etl/`. Den centrale SOAP-struktur og dens lokale seed-data initialiseres af Spring Boot ved opstart; shard- og statistikdatabaserne initialiseres her.

**Windows (PowerShell):**

```powershell
0..2 | ForEach-Object {
    $shard = $_
    foreach ($script in @('01_shard_schema.sql', '02_shard_seed.sql', '04_shard_payment_schema.sql')) {
        Get-Content -Raw ".\etl\$script" | docker exec -i "auction-shard-$shard" psql -v ON_ERROR_STOP=1 -U auction -d "auction_shard_$shard"
        if ($LASTEXITCODE -ne 0) { throw "Initialisering fejlede: shard $shard, $script" }
    }
}
Get-Content -Raw .\etl\03_stats_schema.sql | docker exec -i auction-stats psql -v ON_ERROR_STOP=1 -U auction -d auction_stats
if ($LASTEXITCODE -ne 0) { throw 'Initialisering af statistikdatabasen fejlede' }
```

**macOS/Linux (bash):**

```bash
(
  set -e
  for shard in 0 1 2; do
    for script in 01_shard_schema.sql 02_shard_seed.sql 04_shard_payment_schema.sql; do
      docker exec -i "auction-shard-$shard" psql -v ON_ERROR_STOP=1 -U auction -d "auction_shard_$shard" < "etl/$script"
    done
  done
  docker exec -i auction-stats psql -v ON_ERROR_STOP=1 -U auction -d auction_stats < etl/03_stats_schema.sql
)
```

Docker-volumener bevarer data ved almindelig stop/start. Brug ikke `docker compose down -v` til at nulstille testdata, da det sletter volumener.

## 2. Start SOAP-applikationen

Åbn `soap/` som Maven-modul i IntelliJ, vælg Java 21, og angiv en lokal, hemmelig værdi i miljøvariablen `SOAP_API_KEY` i `SoapApplication`-kørselskonfigurationen. Start derefter `SoapApplication`.

Kompilering fra `soap/`:

```powershell
.\mvnw.cmd compile
```

På macOS/Linux: `sh ./mvnw compile`.

| Ressource | Adresse |
|---|---|
| SOAP endpoint (POST) | `http://localhost:8081/ws` |
| WSDL (GET) | `http://localhost:8081/ws/payment.wsdl` |
| XML-namespace | `urn:dk:ek:auction:soap` |
| HTTP Content-Type | `text/xml; charset=utf-8` |
| Autentifikation | HTTP-header `X-API-Key` |

WSDL genereres ud fra `src/main/resources/xsd/payment.xsd`. JAXB-klasser genereres under Maven-build. WSDL kan hentes uden API-nøgle; SOAP-operationer kræver en gyldig nøgle.

Eksempel på XML-body til `GetUserBalance`:

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:pay="urn:dk:ek:auction:soap">
    <soapenv:Header/>
    <soapenv:Body>
        <pay:GetUserBalanceRequest>
            <pay:userId>1</pay:userId>
        </pay:GetUserBalanceRequest>
    </soapenv:Body>
</soapenv:Envelope>
```

API-nøglen angives i HTTP-headeren, ikke i XML-body. Alle beløb gemmes som heltal i øre (100 øre = 1 kr.).

## 3. SOAP-operationer

| Operation | Input | Formål | Type |
|---|---|---|---|
| `GetUserBalance` | `userId` | Henter brugerens saldo | Læsning |
| `GetPaymentStatus` | `userId`, `auctionId` | Henter betalingsstatus: `NOT_PAID`, `PAID` eller `SETTLED` | Læsning |
| `PayAuction` | `userId`, `auctionId` | Trækker vinderens beløb og opretter betaling | Skrivning |
| `SettleAuction` | `userId`, `auctionId` | Krediterer sælgeren og markerer betalingen som afregnet | Skrivning |

Positive operationer returnerer HTTP 200 og en SOAP-response. Forretningsfejl returnerer HTTP 500 med en SOAP 1.1 Client Fault og en specifik fejlkode i `detail`. Manglende/ugyldig API-nøgle returnerer HTTP 401. Ugyldig request afvises med en generisk SOAP Fault.

### Betalingsforløb

1. Et afsluttet auktionsresultat bruges til at kontrollere vinder, sælger, beløb og status `CLOSED`.
2. Køberens saldo låses og reduceres, hvis saldoen er tilstrækkelig. Betalingen oprettes med status `PAID` i samme lokale transaktion.
3. Ved afregning registreres en kredit og sælgerens saldo forhøjes i én lokal transaktion på sælgerens shard.
4. Betalingen opdateres til `SETTLED` på køberens shard.

`paymentId` er i shard-modellen lig `auctionId`. Designet tillader én betaling pr. auktion og forudsætter et entydigt, uforanderligt afsluttet auktionsresultat. `settlement_credits` registrerer afregningen med auktionens ID som primærnøgle, så et nyt afregningsforsøg ikke krediterer samme betaling igen.

En afregning på tværs af shards er ikke en distribueret ACID-transaktion. Hvis krediteringen gennemføres, men opdatering til `SETTLED` fejler, kan et senere afregningsforsøg afslutte processen uden dobbelt kreditering. Automatisk recovery og fejl under denne overgang er ikke verificeret i de manuelle tests.

## 4. Database-sharding

Tre uafhængige PostgreSQL-instanser har identiske tabeller (`soap.users`, `soap.bids`, `soap.payments`, `soap.settlement_credits`). Brugere og deres bud hører til samme shard. `ShardRouter` beregner shard-ID via `Math.floorMod(userId, 3)` for positive bruger-ID'er.

| Shard | Seed-brugere | Seed-bud |
|---|---|---:|
| 0 | Clara (3) | 1 |
| 1 | Anna (1), David (4) | 3 |
| 2 | Bo (2), Seller (5) | 2 |

`UserRepository` anvender brugerens shard. `PaymentRepository` anvender køberens shard, mens `SettlementCreditRepository` anvender sælgerens shard. `ShardTransactionExecutor` anvender en lokal transaktionsmanager for hver shard. `AuctionRepository` læser fortsat fra den centrale database.

Eksempel: Anna (1) betaler 75.000 øre for auktion 3 til Seller (5). Betalingen gemmes på shard 1, mens kreditten registreres på shard 2.

Den oprindelige centrale SOAP-bruger-, bud- og betalingsstruktur er bevaret til lokal kompatibilitet; betalingerne læses/skrives nu på shards. De centrale seed-tabeller er ikke en ekstra autoritativ datakilde. Der er ikke udført en migration af eksisterende produktionsdata.

## 5. ETL (Extract, Transform, Load)

ETL ligger i SOAP-modulets pakke `dk.ek.auction.soap.etl` og samler brugere og bud, ikke betalinger.

| Klasse | Ansvar |
|---|---|
| `EtlExtractor` | Henter brugere og bud fra alle tre shards. Læsning sker i et konsistent snapshot pr. shard (`REPEATABLE_READ`). |
| `EtlTransformer` | Tilføjer kildens shard-ID og samler data i et `StatsSnapshot`. |
| `EtlLoader` | Indlæser brugere først og bud bagefter i én lokal statistiktransaktion. |
| `EtlService` | Koordinerer faserne og logger antal rækker. |
| `EtlRunner` | Starter ETL, når programargumentet aktiverer processen. |

Statistikdatabasens primærnøgler er `(shard_id, user_id)` og `(shard_id, bid_id)`. Fremmednøglen for bud er `(shard_id, user_id)`. Et bud med ID 1 på hver af de tre shards bliver derfor bevaret som tre forskellige bud: `(0, 1)`, `(1, 1)` og `(2, 1)`.

Load anvender PostgreSQL `INSERT ... ON CONFLICT ... DO UPDATE` (UPSERT): nye rækker indsættes og eksisterende opdateres. Gentagne kørsler med samme kildedata ændrer ikke det logiske resultat. Kildedata slettes ikke, og sletninger i kilderne synkroniseres ikke automatisk til statistikdatabasen. Der er ikke ét globalt, tidsmæssigt ens snapshot på tværs af shards.

### Kør ETL

I IntelliJ: **Run → Edit Configurations → SoapApplication → Program arguments**. Tilføj:

```text
--soap.etl.run=true
```

Start (eller genstart) applikationen. ETL kører én gang ved opstart og logger Extract, Transform, Load og en afslutningsbesked. Fjern argumentet ved almindelig SOAP-opstart uden ETL. Programargumentet indeholder ingen hemmeligheder.

Kontrollér statistikdatabasen fra en terminal:

```powershell
docker exec auction-stats psql -U auction -d auction_stats -c "SELECT * FROM stats.users ORDER BY shard_id, user_id;"
docker exec auction-stats psql -U auction -d auction_stats -c "SELECT * FROM stats.bids ORDER BY shard_id, bid_id;"
```

Med de oprindelige seed-data forventes 5 brugere og 6 bud.

## 6. Sikkerhed

- `SoapApiKeyFilter` kontrollerer HTTP-headeren `X-API-Key`. `SecurityConfig` beskytter SOAP-endpointet; løsningen bruger ikke cookie- eller sessionbaseret login til dette B2B-endpoint.
- XSD-validering af requests og responses (bl.a. numeriske ID-felter) og parameteriserede SQL-forespørgsler begrænser ugyldige input og SQL-injection-risikoen.
- XML-request med scripttekst i et numerisk ID afvises. XSS-beskyttelse i en eventuel browserfrontend kræver derudover korrekt output-encoding.
- API-nøglen skal medsendes eksplicit; den lokale CSRF-simulation uden nøgle afvises. Det er ikke en fuld browsertest af CSRF eller XSS.
- API-nøglen autentificerer integrationsklienten, ikke den enkelte bruger og dennes individuelle adgang til et givet `userId`. Ved produktionsbrug kræves bl.a. TLS, stærkere identitets- og autorisationskontrol samt hemmelighedshåndtering.
- Kontrollerede SOAP Faults giver domænefejlkoder. Uventede serverfejl skal ikke eksponere interne detaljer.

## 7. Postman-test (SOAP API Tests)

SOAP-samlingen ligger i `soap/src/test/postman/` og indeholder 16 requests med positive tests, negative tests og sikkerhedstests. Samlingen bruger et fælles After response-script, der kontrollerer forventede HTTP-svar og relevante XML-felter eller fejlkoder.

### Kør Postman-testene

1. Start databaserne og SoapApplication som beskrevet i afsnit 1 og 2.
2. Nulstil de lokale SOAP-testdata som beskrevet nedenfor.
3. Åbn SOAP-samlingen fra `src/test/postman/` i Postman Desktop.
4. Angiv den lokale API-nøgle, der svarer til miljøvariablen `SOAP_API_KEY`, i Postmans lokale nøglekonfiguration for HTTP-headeren `X-API-Key`. Hvis headeren anvender en variabel, angives værdien lokalt i den pågældende variabel. S01 og S05 sendes uden API-nøgle, og S02 sendes med en bevidst ugyldig nøgle. API-nøgler må ikke medfølge i versionsstyrede filer.
5. Kør hele samlingen i den viste rækkefølge med én iteration i Collection Runner. Det forventede resultat er 16/16 beståede tests og 0 runner-fejl.

### Positive tests (4)

| ID | Test | Formål | Forventet |
|---|---|---|---|
| P01 | GetUserBalance | Henter Annas saldo (bruger 1) efter reset | 200, 200000 øre |
| P02 | GetPaymentStatus | Henter status for bruger 1, auktion 3, før betaling | 200, `NOT_PAID` |
| P03 | PayAuction | Anna betaler sin vundne auktion 3 | 200, `PAID`, 75000 øre |
| P04 | SettleAuction | Afregner auktion 3 til sælgeren | 200, `SETTLED`, 75000 øre |

### Negative tests (7)

| ID | Test | Formål | Forventet (HTTP 500 + fault) |
|---|---|---|---|
| N01 | InsufficientFunds | Afviser betaling ved utilstrækkelig saldo | `INSUFFICIENT_FUNDS` |
| N02 | AuctionNotClosed | Afviser betaling af en åben auktion | `AUCTION_NOT_CLOSED` |
| N03 | PaymentAlreadyCompleted | Afviser gentagen betaling | `PAYMENT_ALREADY_COMPLETED` |
| N04 | PaymentAlreadySettled | Afviser gentagen afregning | `PAYMENT_ALREADY_SETTLED` |
| N05 | NotAuctionWinner | Afviser betaling fra en bruger, der ikke har vundet | `NOT_AUCTION_WINNER` |
| N06 | PaymentNotFound | Afviser afregning uden en gennemført betaling | `PAYMENT_NOT_FOUND` |
| N07 | UserNotFound | Afviser opslag på ikke-eksisterende bruger | `USER_NOT_FOUND` |

### Sikkerhedstests (5)

| ID | Test | Formål | Forventet |
|---|---|---|---|
| S01 | MissingApiKey | Request uden API-nøgle | 401 |
| S02 | InvalidApiKey | Request med forkert API-nøgle | 401 |
| S03 | SQLInjection | Numerisk ID-felt med et SQL-injection-lignende input | 500, ugyldig XML-forespørgsel |
| S04 | XSS | Numerisk ID-felt med XML-escaped scripttekst | 500, ugyldig XML-forespørgsel |
| S05 | CSRF | Request med fremmed Origin og uden API-nøgle | 401 |

Sikkerhedstestene dokumenterer de testede afvisninger, men udgør ikke en komplet sikkerhedsrevision.

### Nulstil lokale SOAP-testdata

Før hver ny samlet testkørsel skal betalingsdata for testauktion 3 og de to berørte brugeres testsaldoer nulstilles. Stop aktive betalingsrequests først. Kør fra `soap/`:

```powershell
.\reset-tests.cmd
```

På macOS/Linux køres den samme SQL-fil fra `soap/`:

```bash
(
  set -e
  for shard in 0 1 2; do
    docker exec -i "auction-shard-$shard" psql -v ON_ERROR_STOP=1 -U auction -d "auction_shard_$shard" < src/test/reset_test_data.sql
  done
)
```

Scriptet sletter de konkrete lokale testbetalinger og afregningsregistreringer på shards og gendanner Annas (200000 øre) og Seller's (0 øre) saldo. Det må kun bruges til lokale, kendte testdata; det nulstiller ikke statistikdatabasen eller de øvrige API'ers data. ETL skal genkøres, hvis statistikdata skal afspejle de ændrede saldoer.

## 8. Verificerede lokale resultater (22. december 2026)

| Test | Resultat |
|---|---|
| Maven compile efter ETL-implementeringen | BUILD SUCCESS |
| SOAP collection efter omlægning til sharding | 16/16 bestået, 0 fejl |
| Verificering i shards efter betaling og afregning | Anna: 125000 øre, Seller: 75000 øre; præcis én `SETTLED` betaling og én kreditregistrering |
| Første ETL-kørsel | 5 brugere og 6 bud fra alle tre shards |
| ID-konflikter | Bud-ID 1 fra alle tre shards bevaret |
| Gentagen ETL-kørsel | Stadig 5 brugere og 6 bud, ingen nye dubletter |
| Ændrede data | Efter SOAP-reset blev Annas og Seller's saldo opdateret i statistikdatabasen; fortsat 5 brugere |
| Nye data | Midlertidig bruger og bud på shard 0 blev overført; 6 brugere og 7 bud; testdata efterfølgende fjernet begge steder |

De to sidste tests verificerer UPSERT med både nye og ændrede rækker. Opretning af det midlertidige bud skete direkte med SQL, ikke via gRPC/WebSockets. De planlagte manuelle tests er bestået på det lokale udviklingsmiljø; de er ikke en fuld integrationstest af alle seks API'er. Den samlede SOAP-regressionstest kan gentages efter den fælles merge ved hjælp af den medfølgende Postman-samling.

## 9. Fælles integration og leverance

- Koordinér gRPC/WebSockets, brugeroprettelse og de øvrige API'er, så de anvender samme autoritative bruger-/buddata, globale bruger-ID'er, shard-routing og fælles datamodel. SOAP's lokale `auction_results` skal i den samlede løsning afspejle det autoritative, endelige auktionsresultat; lokale seed-data er kun til udvikling/test.
- Verificér betaling/afregning og ETL med data fra den fælles platform, herunder fejl i overgangen mellem lokale afregningstransaktioner. Kontrollér også sikkerhed og brugeradgang i den samlede løsning.
- Leverancens kildekode, SQL-scripts, ETL-kode og Postman-samling er placeret i de respektive projektmapper. Postman-samlingen ligger i `soap/src/test/postman/`. Afleveringsmaterialet må ikke indeholde aktive API-nøgler eller andre hemmeligheder.
