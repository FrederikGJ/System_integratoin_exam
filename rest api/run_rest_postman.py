"""Lever friske OAuth2-tokens til én lokal Postman-kørsel (KAN-8)."""
import base64
import getpass
import hashlib
import http.cookiejar
import json
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from html.parser import HTMLParser
from http.server import BaseHTTPRequestHandler, HTTPServer

BASE_URL = "http://localhost:8080"
CLIENT_ID = "auction-postman"
REDIRECT_URI = "http://127.0.0.1:18080/callback"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    # Bevarer redirect-svaret til den lokale OAuth2-klient
    def redirect_request(self, request, response, status, message, headers, new_url):
        return None


class LoginFormParser(HTMLParser):
    # Opretter parseren til loginformularens CSRF-token
    def __init__(self):
        super().__init__()
        self.csrf_token = None

    # Finder CSRF-tokenet i loginformularen
    def handle_starttag(self, tag, attributes):
        field = dict(attributes)
        if tag == "input" and field.get("name") == "_csrf":
            self.csrf_token = field.get("value")


# Sender en request til REST-serveren uden automatisk redirect
def request(opener, path, form=None, access_token=None, accept="application/json"):
    headers = {"Accept": accept}
    payload = None
    if form is not None:
        payload = urllib.parse.urlencode(form).encode("utf-8")
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    if access_token is not None:
        headers["Authorization"] = "Bearer " + access_token
    http_request = urllib.request.Request(BASE_URL + path, data=payload, headers=headers)
    try:
        with opener.open(http_request, timeout=15) as response:
            return response.status, response.headers, response.read()
    except urllib.error.HTTPError as response:
        return response.code, response.headers, response.read()


# Afkoder JWT-claims lokalt til identitetskontrol
def read_claims(access_token):
    encoded_claims = access_token.split(".")[1]
    encoded_claims += "=" * (-len(encoded_claims) % 4)
    return json.loads(base64.urlsafe_b64decode(encoded_claims))


# Henter og verificerer et nyt PKCE-token med en separat browser-session
def issue_token(username, password, expected_user_id):
    opener = urllib.request.build_opener(
        urllib.request.ProxyHandler({}),
        urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()),
        NoRedirect(),
    )
    status, _, body = request(opener, "/login", accept="text/html")
    if status != 200:
        raise RuntimeError(f"{username}: loginformularen gav HTTP {status}.")
    login_form = LoginFormParser()
    login_form.feed(body.decode("utf-8", errors="replace"))
    if not login_form.csrf_token:
        raise RuntimeError("Loginformularens CSRF-token mangler.")
    status, headers, _ = request(
        opener, "/login",
        {"username": username, "password": password, "_csrf": login_form.csrf_token},
        accept="text/html",
    )
    if status not in (302, 303) or "error" in headers.get("Location", ""):
        raise RuntimeError(f"{username}: login blev afvist. Kontrollér demoadgangskoden.")

    code_verifier = secrets.token_urlsafe(64)
    code_challenge = base64.urlsafe_b64encode(
        hashlib.sha256(code_verifier.encode("ascii")).digest()
    ).decode("ascii").rstrip("=")
    state = secrets.token_urlsafe(32)
    query = urllib.parse.urlencode({
        "response_type": "code",
        "client_id": CLIENT_ID,
        "redirect_uri": REDIRECT_URI,
        "scope": "catalog.read catalog.write",
        "state": state,
        "code_challenge": code_challenge,
        "code_challenge_method": "S256",
    })
    status, headers, _ = request(opener, "/oauth2/authorize?" + query, accept="text/html")
    location = urllib.parse.urlsplit(headers.get("Location", ""))
    callback = urllib.parse.urlsplit(REDIRECT_URI)
    if status not in (302, 303) or location[:3] != callback[:3]:
        raise RuntimeError(f"{username}: authorization code blev ikke modtaget (HTTP {status}).")
    parameters = urllib.parse.parse_qs(location.query)
    if parameters.get("state") != [state] or len(parameters.get("code", [])) != 1:
        raise RuntimeError(f"{username}: ugyldigt OAuth2-callback.")

    status, _, body = request(opener, "/oauth2/token", {
        "grant_type": "authorization_code",
        "client_id": CLIENT_ID,
        "redirect_uri": REDIRECT_URI,
        "code": parameters["code"][0],
        "code_verifier": code_verifier,
    })
    if status != 200:
        raise RuntimeError(f"{username}: tokenudvekslingen gav HTTP {status}.")
    access_token = json.loads(body)["access_token"]
    claims = read_claims(access_token)
    if str(claims.get("user_id")) != str(expected_user_id) or claims.get("sub") != username:
        raise RuntimeError(f"{username}: tokenet tilhører en forkert bruger.")
    if claims.get("exp", 0) <= time.time():
        raise RuntimeError(f"{username}: tokenet er udløbet.")
    status, _, _ = request(opener, "/api/v1", access_token=access_token)
    if status != 200:
        raise RuntimeError(f"{username}: REST-serveren afviste tokenet med HTTP {status}.")
    print(f"PASS: {username} (user_id={expected_user_id}) -> HTTP 200.")
    return access_token



HELPER_HOST = "127.0.0.1"
HELPER_PORT = 18081
WAIT_SECONDS = 180


# Modtager én lokal anmodning fra Postman uden at logge hemmeligheder
class TokenRequestHandler(BaseHTTPRequestHandler):
    # Begrænser ventetid for hver lokal forbindelse
    def setup(self):
        super().setup()
        self.connection.settimeout(5)

    # Undlader at logge HTTP-anmodninger fra testklienten
    def log_message(self, message_format, *arguments):
        return

    # Returnerer et JSON-svar uden caching
    def send_json(self, status_code, response_data):
        payload = json.dumps(response_data).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(payload)

    # Udleverer tokene én gang til den lokale testkørsel
    def do_POST(self):
        if (self.path != "/postman-tokens"
                or self.headers.get("Host") != f"{HELPER_HOST}:{HELPER_PORT}"
                or self.headers.get("X-Local-Test-Client") != CLIENT_ID
                or self.headers.get("Origin") is not None
                or self.headers.get("Sec-Fetch-Site") is not None):
            self.send_json(403, {"error": "Kun den lokale Postman-klient er tilladt."})
            return
        if self.server.delivered:
            self.send_json(410, {"error": "Tokens er allerede udleveret."})
            return
        self.send_json(200, self.server.token_pair)
        self.server.delivered = True


# Kontrollerer begge tokens igen efter at begge er udstedt
def validate_token_pair(seller_token, david_token):
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    for username, access_token in (("seller", seller_token), ("david", david_token)):
        status, _, _ = request(opener, "/api/v1", access_token=access_token)
        if status != 200:
            raise RuntimeError(f"{username}: ny kontrol gav HTTP {status}.")
    if seller_token == david_token:
        raise RuntimeError("De to tokens må ikke være identiske.")


# Gør den verificerede tokenkombination tilgængelig én gang via loopback
def serve_token_pair(seller_token, david_token):
    with HTTPServer((HELPER_HOST, HELPER_PORT), TokenRequestHandler) as server:
        server.timeout = 0.5
        server.token_pair = {"sellerToken": seller_token, "otherToken": david_token}
        server.delivered = False
        deadline = time.monotonic() + WAIT_SECONDS
        print("\nKLAR: Kør REST API Tests - KAN-8 (automatisk) fra Postman nu.", flush=True)
        print("Ingen kopiering af tokens. Hjælperen venter i op til 3 minutter.", flush=True)
        while not server.delivered and time.monotonic() < deadline:
            server.handle_request()
        if not server.delivered:
            raise RuntimeError("Postman hentede ikke tokens inden 3 minutter.")
        server.token_pair.clear()
        print("PASS: Postman har modtaget begge friske tokens. Lokal hjælper afsluttet.")


# Starter OAuth2-login og lokal udlevering til én testkørsel
def main():
    print("KAN-8 | Automatisk tokenforberedelse til Postman")
    print("RestApplication og Redis skal køre. Password skjules.")
    try:
        password = getpass.getpass("Lokal demoadgangskode: ")
        seller_token = issue_token("seller", password, 5)
        david_token = issue_token("david", password, 4)
        del password
        validate_token_pair(seller_token, david_token)
        serve_token_pair(seller_token, david_token)
        return 0
    except (RuntimeError, urllib.error.URLError, OSError) as error:
        print(f"STOP: {error}")
        return 1
    except (ValueError, KeyError, IndexError):
        print("STOP: Uventet svar fra den lokale OAuth2-server.")
        return 1
    except (KeyboardInterrupt, EOFError):
        print("\nAfbrudt. Hjælperen er lukket.")
        return 1


if __name__ == "__main__":
    sys.exit(main())
