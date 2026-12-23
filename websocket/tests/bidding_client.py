# Fælles hjælpekode til testene: en lille WebSocket-klient, beskedbyggere og kontrol af ERROR-svar.

import contextlib
import json

import pytest
from websockets.sync.client import connect

MESSAGE_TIMEOUT_SECONDS = 5
SILENCE_PERIOD_SECONDS = 0.4


# En lille WebSocket-klient til testene, bygget på biblioteket websockets
class BiddingClient:

    # Åbner en forbindelse til endpointet. Origin-headeren sendes kun, hvis origin ikke er None
    def __init__(self, endpoint_url, origin=None):
        # websockets skal bruges som en context manager. ExitStack holder forbindelsen åben, indtil close kaldes.
        # proxy=None: testene taler altid direkte med et lokalt API, også på maskiner med en proxy sat op.
        self.exit_stack = contextlib.ExitStack()
        self.connection = self.exit_stack.enter_context(
            connect(endpoint_url, origin=origin, proxy=None, open_timeout=MESSAGE_TIMEOUT_SECONDS))

    # Sender en besked til serveren. En dict sendes som JSON, og en tekst sendes uændret
    def send(self, message):
        message_text = message if isinstance(message, str) else json.dumps(message)
        self.connection.send(message_text)

    # Venter på næste besked fra serveren og fejler, hvis den ikke kommer inden for tidsfristen
    def await_message(self):
        try:
            return json.loads(self.connection.recv(timeout=MESSAGE_TIMEOUT_SECONDS))
        except TimeoutError:
            pytest.fail(f"Ingen besked fra serveren inden for {MESSAGE_TIMEOUT_SECONDS} sekunder")

    # Sender en besked og returnerer det næste svar fra serveren
    def send_and_await(self, message):
        self.send(message)
        return self.await_message()

    # Kontrollerer, at serveren ikke sender noget til denne klient i en kort periode
    def expect_no_message(self):
        try:
            unexpected_message = self.connection.recv(timeout=SILENCE_PERIOD_SECONDS)
        except TimeoutError:
            return
        pytest.fail(f"Uventet besked fra serveren: {unexpected_message}")

    # Returnerer HTTP-headerne fra serverens svar på handshaket
    def handshake_response_headers(self):
        return self.connection.response.headers

    # Lukker forbindelsen. Det er ufarligt at kalde den flere gange
    def close(self):
        self.exit_stack.close()


# Bygger en GET_AUCTION-besked
def get_auction_message(request_id, auction_id):
    return {"type": "GET_AUCTION", "requestId": request_id, "auctionId": auction_id}


# Bygger en JOIN_AUCTION-besked
def join_auction_message(request_id, auction_id, bidder_id):
    return {"type": "JOIN_AUCTION", "requestId": request_id, "auctionId": auction_id, "bidderId": bidder_id}


# Bygger en PLACE_BID-besked
def place_bid_message(request_id, amount):
    return {"type": "PLACE_BID", "requestId": request_id, "amount": amount}


# Kontrollerer, at svaret er en ERROR-besked med den forventede fejlkode og det forventede requestId
def assert_error(reply, expected_code, expected_request_id):
    assert reply["type"] == "ERROR"
    assert reply["code"] == expected_code
    assert reply["requestId"] == expected_request_id
    assert reply["message"].strip() != ""
