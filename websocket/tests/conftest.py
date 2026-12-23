# Fælles opsætning for Python-testene: de kører mod det kørende API over rigtige WebSocket-forbindelser
# og nulstiller schemaet websocket til frisk seed-data før hver test, så testene ikke afhænger af hinanden.

import psycopg
import pytest
from websockets.exceptions import WebSocketException

# Giver hjælpefunktionen assert_error de samme detaljerede fejlbeskeder, som pytest giver i testfilerne.
pytest.register_assert_rewrite("bidding_client")

from bidding_client import BiddingClient  # noqa: E402
from settings import DATABASE_SETTINGS, ENDPOINT_URL, SEED_FILE  # noqa: E402

# Alle tre tabeller tømmes i én sætning, så fremmednøglerne mellem dem er opfyldt uden CASCADE.
# Schemaet er skrevet ud, så nulstillingen aldrig kan ramme de andre API'ers tabeller.
EMPTY_TABLES_SQL = "TRUNCATE websocket.bids, websocket.auctions, websocket.bidders RESTART IDENTITY"


# Tømmer tabellerne i schemaet websocket og indsætter seed-data igen fra API'ets egen seed-fil
def reset_to_seed_data(connection):
    seed_sql = SEED_FILE.read_text(encoding="utf-8")
    with connection.transaction():
        connection.execute(EMPTY_TABLES_SQL)
        connection.execute(seed_sql)


# Stopper hele testkørslen med en klar besked, hvis API'et ikke kører
@pytest.fixture(scope="session", autouse=True)
def running_api():
    try:
        BiddingClient(ENDPOINT_URL).close()
    except (OSError, WebSocketException) as connection_error:
        pytest.exit(
            f"Kan ikke forbinde til API'et på {ENDPOINT_URL}. "
            f"Start det med ./mvnw spring-boot:run i websocket/-mappen. Detaljer: {connection_error}",
            returncode=1)


# Åbner én databaseforbindelse til schemaet websocket, som deles af alle tests, og efterlader frisk seed-data
@pytest.fixture(scope="session")
def database_connection(running_api):
    try:
        connection = psycopg.connect(autocommit=True, **DATABASE_SETTINGS)
    except psycopg.OperationalError as connection_error:
        pytest.exit(
            "Kan ikke forbinde til databasen. "
            f"Start den med docker compose up -d i db/-mappen. Detaljer: {connection_error}",
            returncode=1)
    yield connection
    reset_to_seed_data(connection)
    connection.close()


# Nulstiller schemaet websocket til frisk seed-data før hver test
@pytest.fixture(autouse=True)
def fresh_seed_data(database_connection):
    reset_to_seed_data(database_connection)


# Giver testen en funktion, der åbner forbindelser til API'et, og lukker dem igen efter testen
@pytest.fixture
def connect():
    opened_clients = []

    # Åbner en forbindelse, eventuelt med en Origin-header, og husker den, så den bliver lukket
    def open_client(origin=None):
        client = BiddingClient(ENDPOINT_URL, origin)
        opened_clients.append(client)
        return client

    yield open_client
    for client in opened_clients:
        client.close()


# Giver testen en funktion, der tæller rækkerne i bids for en auktion direkte i databasen
@pytest.fixture
def count_bids(database_connection):

    # Tæller rækkerne i bids for en auktion
    def count_bids_for_auction(auction_id):
        row = database_connection.execute(
            "SELECT count(*) FROM bids WHERE auction_id = %s", (auction_id,)).fetchone()
        return row[0]

    return count_bids_for_auction
