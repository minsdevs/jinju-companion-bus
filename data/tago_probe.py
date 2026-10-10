"""MIN-37: one bounded official TAGO request, with no credential in output."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode
from urllib.request import HTTPRedirectHandler, build_opener
from xml.etree import ElementTree

ENDPOINTS = {
    "cities": ("BusRouteInfoInqireService/getCtyCodeList", ()),
    "routes": ("BusRouteInfoInqireService/getRouteNoList", ("cityCode", "routeNo")),
    "route-stops": ("BusRouteInfoInqireService/getRouteAcctoThrghSttnList", ("cityCode", "routeId")),
    "route": ("BusRouteInfoInqireService/getRouteInfoIem", ("cityCode", "routeId")),
    "location": ("BusLcInfoInqireService/getRouteAcctoBusLcList", ("cityCode", "routeId")),
    "arrival": ("ArvlInfoInqireService/getSttnAcctoArvlPrearngeInfoList", ("cityCode", "nodeId")),
    "nearby-stops": ("BusSttnInfoInqireService/getCrdntPrxmtSttnList", ("gpsLati", "gpsLong")),
}


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None  # Never forward serviceKey to another host.


def load_key(env_file):
    key = os.environ.get("TAGO_SERVICE_KEY", "")
    if not key and env_file.is_file():
        for line in env_file.read_text(encoding="utf-8-sig").splitlines():
            name, sep, value = line.partition("=")
            if sep and name.strip() == "TAGO_SERVICE_KEY":
                key = value.strip().strip("\"'")
    return key.strip()


def sanitize(value, key):
    if isinstance(value, dict):
        return {sanitize(k, key): sanitize(v, key) for k, v in value.items()
                if k.lower() not in {"servicekey", "authorization", "token", "apikey"}}
    if isinstance(value, list):
        return [sanitize(v, key) for v in value]
    if isinstance(value, str):
        for secret in (quote(key, safe=""), key):
            if secret:
                value = value.replace(secret, "[REDACTED]")
    return value


def api_ok(payload):
    if not isinstance(payload, dict):
        return False
    response = payload.get("response")
    if not isinstance(response, dict):
        return False
    header = response.get("header")
    return isinstance(header, dict) and str(header.get("resultCode", "")) in {"0", "00"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("kind", choices=ENDPOINTS)
    parser.add_argument("--param", action="append", default=[], metavar="NAME=VALUE")
    parser.add_argument("--env-file", type=Path, default=Path(__file__).resolve().parents[1] / ".env")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    endpoint, required = ENDPOINTS[args.kind]
    params = {}
    for param in args.param:
        name, sep, value = param.partition("=")
        if not sep or name not in required or not value.strip() or name in params:
            parser.error("Parameters must be unique, nonempty NAME=VALUE entries for this endpoint")
        params[name] = value
    if set(params) != set(required):
        parser.error("Required parameters: " + ", ".join(required))
    key = load_key(args.env_file)
    if not key:
        print("MISSING_KEY: set TAGO_SERVICE_KEY in environment or ignored .env", file=sys.stderr)
        return 2
    if args.output.exists():
        print("OUTPUT_EXISTS: choose a new output path", file=sys.stderr)
        return 2
    params.update(_type="json", pageNo="1", numOfRows="100")
    url = "https://apis.data.go.kr/1613000/" + endpoint
    fetched_at = datetime.now(timezone.utc).isoformat()
    # Decoded key is encoded exactly once. Exceptions must never print the request URL.
    try:
        with build_opener(NoRedirect()).open(url + "?" + urlencode({**params, "serviceKey": key}), timeout=20) as response:
            raw = response.read(2_000_001)
        if len(raw) > 2_000_000:
            print("RESPONSE_TOO_LARGE", file=sys.stderr)
            return 1
        try:
            payload = json.loads(raw)
            response_format = "json"
        except (ValueError, UnicodeError):
            # Gateway authentication errors can be XML even with _type=json.
            ElementTree.fromstring(raw)
            payload = raw.decode("utf-8-sig")
            response_format = "xml"
    except HTTPError as exc:
        print("HTTP_ERROR: " + str(exc.code), file=sys.stderr)
        return 1
    except (URLError, TimeoutError, OSError):
        print("NETWORK_ERROR: request failed; URL and credentials suppressed", file=sys.stderr)
        return 1
    except (ValueError, UnicodeError, ElementTree.ParseError):
        print("UNRECOGNIZED_RESPONSE: inspect API approval; raw response not saved", file=sys.stderr)
        return 1
    clean = sanitize(payload, key)
    envelope = {"sourceMode": "LIVE", "requestStartedAt": fetched_at,
                "fetchedAt": datetime.now(timezone.utc).isoformat(),
                "endpoint": url, "parameters": params, "responseFormat": response_format, "response": clean,
                "scope": "Single page only; no completeness or source observation time inferred"}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8") as output:
        json.dump(envelope, output, ensure_ascii=False, indent=2)
        output.write("\n")
    success = api_ok(clean)
    print("SAVED: " + ("API_OK (items not yet verified)" if success else "API_ERROR_OR_UNKNOWN_SCHEMA"))
    return 0 if success else 1


if __name__ == "__main__":
    sys.exit(main())
