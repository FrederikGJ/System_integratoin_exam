# Bidirectional streaming. P2, P3, P4, N5, N6, N7, N9 og N12 testes i JUnit (BidStreamTest og
# BiddingServiceConcurrencyTest). Her testes kun det, JUnit ikke dækker.

from bidding_client import assert_error, get_auction_message, join_auction_message, place_bid_message


# BID_PLACED er en hændelse til alle på auktionen og har derfor intet requestId, heller ikke hos afsenderen
def test_bid_placed_event_has_no_request_id(connect):
    client = connect()
    client.send_and_await(join_auction_message("r1", 1, 1))

    event = client.send_and_await(place_bid_message("r2", 150000))

    assert event["type"] == "BID_PLACED"
    assert "requestId" not in event


# Når en deltager lukker sin forbindelse, slutter dens stream, og de andre på auktionen kan stadig byde og modtage bud
def test_closed_connection_does_not_disturb_remaining_participants(connect, count_bids):
    leaving_client = connect()
    remaining_client = connect()
    leaving_client.send_and_await(join_auction_message("leave-join", 1, 1))
    remaining_client.send_and_await(join_auction_message("stay-join", 1, 2))

    leaving_client.close()
    first_event = remaining_client.send_and_await(place_bid_message("stay-bid-1", 150000))
    second_event = remaining_client.send_and_await(place_bid_message("stay-bid-2", 155000))

    assert first_event["type"] == "BID_PLACED"
    assert first_event["amount"] == 150000
    assert second_event["type"] == "BID_PLACED"
    assert second_event["amount"] == 155000
    assert count_bids(1) == 4


# INTERNAL_ERROR: en uventet databasefejl giver en fejlbesked uden detaljer, og hele buddet rulles tilbage.
# Fejlen fremkaldes ved at stille tælleren for bud-id'er tilbage, så det næste bud får et id, der allerede er brugt
def test_unexpected_database_error_returns_internal_error_and_rolls_back_bid(connect, count_bids, database_connection):
    bidding_client = connect()
    other_client = connect()
    bidding_client.send_and_await(join_auction_message("join-a", 1, 1))
    other_client.send_and_await(join_auction_message("join-b", 1, 2))
    database_connection.execute("SELECT setval(pg_get_serial_sequence('websocket.bids', 'id'), 1)")

    reply = bidding_client.send_and_await(place_bid_message("bid", 150000))
    auction = bidding_client.send_and_await(get_auction_message("after", 1))["auction"]

    assert_error(reply, "INTERNAL_ERROR", "bid")
    assert reply["message"] == "Der opstod en intern fejl"
    other_client.expect_no_message()
    assert auction["currentPrice"] == 145000
    assert auction["highestBidderName"] == "david"
    assert count_bids(1) == 2
