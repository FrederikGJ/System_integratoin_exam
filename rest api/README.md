# REST API

REST er katalogdelen af live-auktionsplatformen. Modulet er en selvstændig Spring Boot 3.5.16-applikation med Java 21, Maven, PostgreSQL, Spring Security, Spring Authorization Server, Spring HATEOAS og Redis.

REST håndterer varer, kategorier, sælgere og login. Selve budgivningen ligger hos gRPC/WebSocket, og betaling/afregning ligger hos SOAP. ETL-processen i SOAP samler fortsat brugere og bud fra de tre shards.

## 1. Placering og opstart

```text
System_integratoin_exam/
├── AGENTS.md
├── db/
├── soap/
└── rest api/
    ├── .mvn/
    ├── src/
    │   ├── main/
    │   └── test/
    │       ├── java/
    │       ├── postman/
    │       └── resources/
    ├── docker-compose.redis.yml
    ├── docker-compose.test.yml
    ├── mvnw
    ├── mvnw.cmd
    ├── pom.xml
    ├── run_rest_postman.py
    └── README.md
```

REST bruger den eksisterende centrale PostgreSQL-container `auction-postgres`, database `auction`, port 5432. SQL ved opstart opretter kun schemaet `rest` og dets tabeller. Det ændrer ikke `soap`, sharding eller ETL.

Fra projektroden i IntelliJ-terminalen:

```powershell
cd db
docker compose up -d
cd "..\rest api"
docker compose -f docker-compose.redis.yml up -d
docker ps
```

På macOS/Linux bruges `cd "../rest api"`. Hvis REST-modulet hedder `rest` i din kopi af projektet, skal du blot bruge det mappenavn i stedet.

Vælg Java 21 som Project SDK og Maven JDK i IntelliJ. Åbn REST-modulets `pom.xml` som Maven-projekt (Add as Maven Project, hvis nødvendigt), og genindlæs Maven.

Kompilér og kør enhedstest fra REST-modulets mappe:

```powershell
.\mvnw.cmd clean test
```

```bash
./mvnw clean test
```

### Lokal demo

Demo-data er deaktiveret som standard. Åbn en Run Configuration for
`dk.ek.auction.rest.RestApplication`. Tilføj under **Environment variables**:

- `REST_DEMO_SEED=true`
- `REST_DEMO_PASSWORD` = en selvvalgt lokal adgangskode på 12–64 tegn.

Alternativt start via terminalen (erstat teksten i anførselstegn med din valgte adgangskode):

```powershell
$env:REST_DEMO_SEED = 'true'
$env:REST_DEMO_PASSWORD = 'DIN_LOKALE_ADGANGSKODE'
.\mvnw.cmd spring-boot:run
```

```bash
export REST_DEMO_SEED=true
export REST_DEMO_PASSWORD='DIN_LOKALE_ADGANGSKODE'
./mvnw spring-boot:run
```

REST kører på `http://localhost:8080`. SOAP kan køre samtidig på 8081.
Brug ikke demo-seeding i produktion. Gem ikke adgangskoder eller tokens i Git.
Demo-seeding er idempotent og overskriver ikke eksisterende adgangskodehash eller andre rækker. Hvis demo-konti allerede var oprettet, gælder det oprindelige password stadig.

| Brugernavn | Bruger-ID | Registreret sælger |
|---|---:|---|
| anna | 1 | Ja |
| bo | 2 | Nej |
| clara | 3 | Nej |
| david | 4 | Ja |
| seller | 5 | Ja |

Der oprettes tre kategorier, tre sælgerprofiler og seks aktive varer med ID 1–6. De lokale loginoplysninger benytter de samme demo-bruger-ID'er som SOAP-shards. Katalogets varer er demo-katalogdata, ikke live-auktionsrækker. Nye varer får ID fra 1000 og opefter.

### Konfiguration

| Miljøvariabel | Standard |
|---|---|
| REST_PORT | 8080 |
| REST_ISSUER | http://localhost:8080 |
| POSTGRES_HOST | localhost |
| POSTGRES_PORT | 5432 |
| POSTGRES_DB | auction |
| POSTGRES_USER | auction |
| POSTGRES_PASSWORD | auction (lokal udvikling) |
| REST_REDIS_HOST | localhost |
| REST_REDIS_PORT | 6379 |
| REST_REDIS_PASSWORD | tom (lokal Redis) |
| REST_OAUTH_REDIRECT_URI | tom (ekstra eksakt callback kan konfigureres) |
| REST_DEMO_SEED | false |
| REST_DEMO_PASSWORD | tom |

Testopsætningen benytter standardport 8080. Hvis den ændres, skal REST_PORT, REST_ISSUER, Postmans baseUrl og BASE_URL i testhjælperen justeres tilsvarende. Redis er bundet til loopback på værtsmaskinen. Ved produktion skal Redis beskyttes med autentifikation, netværksafgrænsning og passende driftskonfiguration.

## 2. OAuth2-login med JWT

Spring Authorization Server udsteder RSA-signerede access tokens gennem **Authorization Code med PKCE (S256)**. Der er ikke implementeret et selvopfundet password-grant. Det browserbaserede login findes på `/login` og anvender BCrypt samt CSRF-token. Token endpointet er `POST /oauth2/token`.

OAuth2-klienten er konfigureret som en offentlig klient uden client secret:

| Felt | Værdi |
|---|---|
| Grant Type | Authorization Code med PKCE |
| Auth URL | http://localhost:8080/oauth2/authorize |
| Access Token URL | http://localhost:8080/oauth2/token |
| Client ID | auction-postman |
| Code Challenge Method | S256 |
| Scope | catalog.read catalog.write |
| Registreret callback til testhjælper | http://127.0.0.1:18080/callback |

Postmans standard-callbacks er også registreret. Ved individuel manuel afprøvning kan Postmans OAuth2-funktion derfor fortsat anvendes. Til den samlede test anvendes i stedet den automatiske tokenhjælper beskrevet i afsnit 4.

Hjælperen gennemfører det almindelige OAuth2 Authorization Code-flow med PKCE, inklusive loginformular, CSRF-token, authorization code og tokenudveksling. Den bruger to separate login-sessioner for `seller` (ID 5) og `david` (ID 4) og kontrollerer begge access tokens mod REST-serveren. Ingen sikkerhedsregler i REST API'et omgås.

JWT er gyldigt i 15 minutter. Katalog-API'et er stateless og accepterer kun Authorization: Bearer-token, ikke login-cookie. GET kræver `catalog.read`; POST/PUT/DELETE kræver `catalog.write`. Kun registrerede sælgere kan oprette varer, og kun ejeren kan ændre eller fjerne sin vare.

Logout: `POST /api/v1/auth/logout` med brugerens bearer token. Redis lagrer det unikke JWT-ID (jti) på nøglen `rest:revoked:<jti>` indtil udløbstid + 60 sekunder. Efter logout afvises det pågældende token med HTTP 401. Hvis Redis er utilgængelig, afvises tokenet i stedet for at omgå spærringskontrollen. Logout spærrer kun det token, klienten sender; browserens login-session kan afsluttes separat på `/logout`. Der anvendes ingen refresh tokens.

## 3. Endpoints

Alle katalogressourcer bruger version `/api/v1`. Eksempler:

| Metode | Sti | Formål |
|---|---|---|
| GET | /api/v1 | Katalogets indgang og links |
| GET | /api/v1/items?search=Laptop&page=0&size=10 | Søg og paginér varer |
| GET | /api/v1/categories?search=Elektronik&page=0&size=10 | Søg og paginér kategorier |
| GET | /api/v1/sellers?search=David&page=0&size=10 | Søg og paginér sælgere |
| GET | /api/v1/items/1 | Find en vare |
| GET | /api/v1/categories/1 | Find en kategori |
| GET | /api/v1/sellers/5 | Find en sælger |
| POST | /api/v1/items | Opret en vare |
| PUT | /api/v1/items/{itemId} | Opdater en vare |
| DELETE | /api/v1/items/{itemId} | Fjern en vare |
| GET, POST | /login | Browserbaseret OAuth2-login |
| GET | /oauth2/authorize | Authorization Code |
| POST | /oauth2/token | Udveksl kode og PKCE-verifier for JWT |
| POST | /api/v1/auth/logout | Spær access token |

POST/PUT JSON-body:

```json
{
  "title": "Laptop",
  "description": "Bærbar computer i god stand",
  "categoryId": 1,
  "startingPriceOre": 50000
}
```

Priser er heltal i øre. `sellerId` udledes af access token og kan ikke vælges af klienten. POST returnerer 201 og Location-header; PUT returnerer 200; DELETE returnerer 204. DELETE er soft delete: varen forsvinder fra kataloget, men række og ID bevares til historiske referencer. GET af en fjernet vare giver 404.

Søgning er case-insensitiv og matcher dele af navn/titel eller beskrivelse. `page` er nulbaseret; `size` er 1–100. Resultater sorteres efter ID. HAL-responser indeholder `_links`, `_embedded` (ved ikke-tomme samlinger) og `page`-metadata. Links til næste/forrige side bevarer søgningen. Varelinks indeholder self, collection, category og seller; update/delete vises kun til ejeren med write-scope. Ved tomme resultater kan `_embedded` mangle. Links er relative til REST-serveren.

## 4. Postman og automatiske tests

Postman-samlingen ligger i `src/test/postman/`. Scriptet `run_rest_postman.py` ligger i REST-modulets rodmappe ved siden af `pom.xml`. Testene køres lokalt med Postman Desktop og Python 3 (kun standardbiblioteket, ingen ekstra Python-pakker).

1. Start PostgreSQL, Redis og RestApplication med demo-data som beskrevet i afsnit 1.
2. Åbn Postman-samlingen fra `src/test/postman/` i Postman Desktop. Vælg den lokale Collection Runner uden et Postman-environment.
3. Kør tokenhjælperen i en terminal fra REST-modulets mappe:

   På Windows:

   ```powershell
   python .\run_rest_postman.py
   ```

   På macOS/Linux:

   ```bash
   python3 ./run_rest_postman.py
   ```

4. Indtast den lokale demo-adgangskode. Adgangskoden vises ikke, mens den indtastes. Hjælperen kontrollerer, at begge brugere har gyldige tokens:

   ```text
   PASS: seller (user_id=5) -> HTTP 200.
   PASS: david (user_id=4) -> HTTP 200.
   ```

5. Når terminalen viser **KLAR**, start en ny lokal kørsel af hele den automatiske Postman-samling i den viste rækkefølge. Hjælperen venter i op til tre minutter på, at den første test henter de to tokens.
6. Forvent **26 beståede tests, 0 fejlede og 0 runner-fejl**. De negative tests forventer bl.a. HTTP 400, 401, 403 og 404. Logout ligger sidst og spærrer begge tokens. Start derfor tokenhjælperen igen inden hver ny samlet testkørsel.

Tokenhjælperen åbner midlertidigt en lokal engangsforbindelse på `127.0.0.1:18081` og lukker, når Postman har modtaget begge tokens. Tokens overføres automatisk til midlertidige variabler for den aktuelle kørsel. Der skal ikke kopieres eller indsættes tokens manuelt. Hjælperen gemmer ikke adgangskoder eller tokens i en fil. Kør ikke testen i Postman Cloud. Del eller eksportér ikke aktive tokens, adgangskoder eller runner-logfiler med følsomme oplysninger.

Testvaren oprettes i P08 og fjernes af samlingen. Seed-varerne berøres ikke. Ved afbrudt gennemkørsel kan en testvare være aktiv og fjernes af dens ejer. Den dynamiske vare-ID-værdi tilhører kun den aktuelle kørsel.

### Ved fejl

- Hvis login afvises, kontrollér adgangskoden for de eksisterende demo-konti. Ændring af miljøvariablen overskriver ikke eksisterende adgangskodehash.
- Hvis Postman ikke modtager de to tokens, kontrollér at hjælperen viser **KLAR**, at den automatiske samling anvendes, og at port 18081 er ledig.
- Hvis en ny gennemkørsel giver HTTP 401, kontrollér, at der er startet en ny tokenhjælper, og at REST-applikationen ikke er genstartet efter tokenudstedelsen.

### Unit- og integrationstests

Automatiske unit-tests kontrollerer paginering, ejerregler, manglende data og Redis-revocation. Den separate integrationstest gennemfører reelt OAuth2/PKCE-login med PostgreSQL og Redis, REST-CRUD samt negative security-tests. Den er opt-in for ikke at røre den fælles database.

Fra REST-modulets mappe, start isolerede testdatabaser:

```powershell
docker compose -f docker-compose.test.yml up -d --wait
$env:REST_INTEGRATION_TESTS = 'true'
.\mvnw.cmd clean test
Remove-Item Env:REST_INTEGRATION_TESTS
docker compose -f docker-compose.test.yml down -v
```

```bash
docker compose -f docker-compose.test.yml up -d --wait
REST_INTEGRATION_TESTS=true ./mvnw clean test
docker compose -f docker-compose.test.yml down -v
```

Testprofilen anvender kun localhost-port 55432 (PostgreSQL) og 56379 (Redis). `down -v` i dette eksempel sletter kun testprojektets containere/volumener; brug ikke kommandoen på gruppens fælles db-projekt.

## 5. Eksamenskrav og sikkerhed

| Krav | Implementering |
|---|---|
| Tre samlings-GET med søgning og paginering | Items, categories, sellers |
| Tre GET efter ID | Samme ressourcer |
| POST, PUT, DELETE | Varer |
| Login/logout | OAuth2 Authorization Code + PKCE, Redis-revocation |
| HATEOAS | Spring HATEOAS, HAL-links og navigation |
| API-versionering | /api/v1 |
| OAuth2 + JWT | Spring Authorization Server, RSA-signatur, audience, issuer og scopes |
| Uafhængig key-value store | Redis med TTL |
| SQL injection | Navngivne SQL-parametre, ingen klientstyret SQL |
| XSS | Validering af varetekst, JSON/HAL, sikkerhedsheaders; frontend skal vise data som tekst, ikke rå HTML |
| CSRF | Browserlogin med CSRF-token, stateless bearer-only katalogkald |
| Positive/negative tests | Postman samt unit- og integrationstests |

REST-ressourcer og versionering bruger substantiver, de almindelige HTTP-metoder og passende statussvar. Kataloget henter oplysninger fra PostgreSQL. OAuth2-login er en særskilt protokol med en browser-session, mens adgang til kataloget er stateless. Fejl i kataloglogikken returneres som ProblemDetail.

## 6. Arkitektur og integrationsgrænser

```text
REST-klient -> OAuth2 Authorization Server -> PostgreSQL (rest.accounts)
            -> Bearer JWT -> REST Security -> Redis (token-revocation)
                                             -> CatalogController
                                             -> CatalogService
                                             -> Repositories -> PostgreSQL (rest.*)

SOAP -> de tre shards (brugere, bud og betaling)
ETL  -> statistikdatabasen
gRPC/WebSocket -> live-budgivning (eget ansvar)
```

Udviklingsopsætningen genererer RSA-nøgler ved opstart og gemmer OAuth2-autorisationer i hukommelsen. Derfor skal klienten hente nyt token efter genstart. Det er et bevidst lokalt exam-setup; skal løsningen køre på flere instanser, skal signeringsnøgler og autorisationer deles/styres persistent, HTTPS bruges, og login beskyttes mod brute force. Redis er uafhængig af PostgreSQL.

REST opretter ikke nye platformbrugere eller auktioner, da dette ligger uden for REST-modulets ansvarsområde. `rest.accounts` er en lokal loginprojektion; bruger-ID'erne skal deles/koordineres med gruppens shard-router. En rigtig registrerings-/synkroniseringsproces og katalogets fælles ID-kontrakt til gRPC/GraphQL kræver gruppens aftale. Der foretages ingen direkte ændringer i de andre API'er eller deres tabeller. SQL-seeding af demo-data må ikke antages at være en synkronisering af live-data.

Egen Java-kode følger repoets AGENTS.md med danske metodekommentarer, korte metoder og beskrivende navne. Maven Wrapper-filerne er uændrede tredjepartsscripts.

## 7. Verificering ved levering

Alle 22 produktionsklasser og fire testklasser er kompileret med Eclipse Compiler for Java (Java 21). Seks unit-tests og den ene sammensatte integrationstest bestod i et isoleret miljø med PostgreSQL 18.7 og Redis 6.2.11. Integrationstesten kørte Spring Boot, faktisk PKCE-tokenudveksling, CRUD, ejerbeskyttelse, test af SQL-injection og XSS, CSRF og token-revocation mod rigtige databaser.

Den 23. december 2026 blev den lokale REST-applikation med PostgreSQL og Redis afprøvet via Postman med følgende resultat:

| Resultat | Måling |
|---|---:|
| Tests bestået | 26/26 |
| Fejlede tests | 0 |
| Sprunget over | 0 |
| Runner-fejl | 0 |
| Samlet køretid | 4,353 sekunder |
| Gennemsnitlig svartid | 38 ms |

Den almindelige Maven-test kan køres med Java 21 som beskrevet i afsnit 1. Den samlede integration med gruppens øvrige API'er er ikke omfattet af ovenstående testresultater.
