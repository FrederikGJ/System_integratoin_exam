# Validering af beskeder. N1, N2, N8, N10, ugyldigt requestId, manglende felter og for store beskeder
# testes i JUnit (MessageValidationTest). Her testes kun det, JUnit ikke dækker.

from bidding_client import assert_error, get_auction_message


# Det længste tilladte requestId på 64 tegn med alle tilladte tegntyper sendes uændret tilbage
def test_longest_valid_request_id_is_echoed_in_reply(connect):
    client = connect()
    longest_request_id = "Request_id-0123456789".ljust(64, "x")

    reply = client.send_and_await(get_auction_message(longest_request_id, 1))

    assert reply["type"] == "AUCTION"
    assert reply["requestId"] == longest_request_id


# Et id skal være et positivt helt tal, så auctionId nul afvises (JUnit tester kun tekst i auctionId i N4)
def test_auction_id_zero_returns_invalid_message(connect):
    client = connect()

    reply = client.send_and_await(get_auction_message("r1", 0))

    assert_error(reply, "INVALID_MESSAGE", "r1")
