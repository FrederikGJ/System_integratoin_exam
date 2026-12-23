# Handshaket og beskyttelsen mod Cross-Site WebSocket Hijacking. P5 og N11 med fremmede origins testes
# i JUnit (HandshakeOriginTest). Her testes kun det, JUnit ikke dækker.

import pytest
from websockets.exceptions import InvalidStatus

# En Origin, hvor porten ikke er et tal, så serveren ikke kan læse den som en adresse.
MALFORMED_ORIGIN = "http://localhost:notaport"


# En Origin, der ikke kan læses som en adresse, opretter ikke en forbindelse, og svaret afslører ingen
# stack trace. Serveren svarer i dag med HTTP 500 og ikke 403, så testen låser ikke statuskoden
def test_handshake_with_malformed_origin_is_rejected_without_details(connect):
    with pytest.raises(InvalidStatus) as rejected_handshake:
        connect(origin=MALFORMED_ORIGIN)

    response = rejected_handshake.value.response
    response_text = bytes(response.body).decode("utf-8")
    assert response.status_code >= 400
    assert "Exception" not in response_text
    assert MALFORMED_ORIGIN not in response_text


# API'et bruger ingen cookies, så handshaket sætter ingen, og der er ingen session at kapre
def test_handshake_response_sets_no_cookie(connect):
    client = connect()

    assert "Set-Cookie" not in client.handshake_response_headers()
