# db – lokal udviklingsdatabase

PostgreSQL 18 og pgAdmin 4 i hver sin container. Databasen `auction` starter helt tom, og API'erne opretter selv deres tabeller.

## Start og stop

Kør kommandoerne fra `db/`-mappen:

```bash
docker compose up -d      # start begge containere
docker compose down       # stop dem (data bevares)
docker compose down -v    # stop dem og slet alt data, så databasen er tom igen
```

## Forbindelse

| Felt     | Værdi       |
|----------|-------------|
| Host     | `localhost` (fra en anden container på samme netværk: `postgres`) |
| Port     | `5432`      |
| Database | `auction`   |
| Bruger   | `auction`   |
| Password | `auction`   |

Connection string: `postgresql://auction:auction@localhost:5432/auction`

## pgAdmin

Åbn http://localhost:5050. Der er intet login. Serveren **auction (lokal)** er allerede sat op, og første gang du åbner den, skal du skrive passwordet `auction` (sæt flueben i "Save password").

## Ændre standardværdier

Kopiér `.env.example` til `.env` og ret værdierne. `.env` er ignoreret af git. Værdierne gælder kun lokal udvikling.

## Fejlfinding: Mullvad VPN

Mullvad blokerer som standard trafik fra værten til Dockers interne netværk, så porte som 5432 og 5050 lukker forbindelsen med det samme ("connection reset"). Slå "Local network sharing" til i Mullvad-appen, eller kør `mullvad lan set allow`.
