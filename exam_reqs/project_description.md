# Projektbeskrivelse: Live-auktionsplatform

Vi bygger en platform til online auktioner, hvor sælgere kan sætte varer til salg, og købere kan byde i realtid. Platformen består af seks selvstændige API'er, der hver dækker en del af auktionsforløbet, samt en ETL-proces.

REST-API'et er platformens kerne. Her håndteres varer, kategorier og sælgere med søgning og paginering, og brugerne logger ind via OAuth2 med JWT. Betaling og afregning efter en vundet auktion ligger i et SOAP-API, der fungerer som en klassisk B2B-integration med WSDL og faults, fx ved utilstrækkelige midler eller en lukket auktion. Via GraphQL kan brugerne administrere deres watchlists og skrive anmeldelser af sælgere.

Selve budgivningen foregår i realtid. Over både gRPC og WebSockets kan en klient hente en auktion med et enkelt kald og åbne en tovejs-stream, hvor den sender bud og samtidig modtager de andre budgiveres bud. Tilskuere, der ikke selv byder, kan følge prisen og nedtællingen live via Server-Sent Events.

Brugere og deres bud fordeles på tre databaseshards ud fra en hash af bruger-id'et, så en bruger og brugerens bud altid ligger på samme shard. En ETL-proces samler data fra alle tre shards i en separat statistikdatabase, løser id-konflikter mellem shards og kan køres igen uden at skabe dubletter.
