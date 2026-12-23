# Unary-operationen GET_AUCTION. P1, N3, N4 og status for lukket og kommende auktion testes i JUnit (GetAuctionTest).

from bidding_client import get_auction_message


# Auktion 2 har ingen bud, så mindste næste bud er startprisen på 250000 uden tillæg, og antallet af bud er nul
def test_get_auction_without_bids_uses_starting_price_as_minimum_next_bid(connect):
    client = connect()

    auction = client.send_and_await(get_auction_message("r1", 2))["auction"]

    assert auction["minimumNextBid"] == 250000
    assert auction["bidCount"] == 0
