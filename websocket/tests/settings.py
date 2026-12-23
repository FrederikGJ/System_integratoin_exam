# Indstillinger for Python-testene. Standardværdierne passer til application.yml og db/.env.example
# og kan overstyres med miljøvariabler. Databasevariablerne hedder det samme som dem, API'et selv bruger.

import os
from pathlib import Path

# Adressen på bud-endpointet i det kørende API.
ENDPOINT_URL = os.environ.get("WEBSOCKET_URL", "ws://localhost:8085/ws/v1/bidding")

# Forbindelsen til den fælles PostgreSQL fra db/. search_path gør, at testene kun ser schemaet websocket.
DATABASE_SETTINGS = {
    "host": os.environ.get("POSTGRES_HOST", "localhost"),
    "port": os.environ.get("POSTGRES_PORT", "5432"),
    "dbname": os.environ.get("POSTGRES_DB", "auction"),
    "user": os.environ.get("POSTGRES_USER", "auction"),
    "password": os.environ.get("POSTGRES_PASSWORD", "auction"),
    "options": "-c search_path=websocket",
    "connect_timeout": 5,
}

# Den samme seed-fil, som API'et kører ved opstart, så testene og API'et altid er enige om seed-data.
SEED_FILE = Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "database" / "02_seed.sql"
