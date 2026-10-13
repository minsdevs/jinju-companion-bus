"""MIN-39: one bounded request to Jinju's approved official bus API."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import build_opener
from xml.etree import ElementTree

from tago_probe import NoRedirect, load_key, sanitize

# Official Swagger: https://www.data.go.kr/data/15157536/openapi.do
ENDPOINTS = {
    "routes": ("getRouteList", ()),
    "stops": ("getBstaList", ()),
    "route-stops": ("getRouteBsta", ("routeNo", "suptNo")),
    "location": ("getBusLoc", ("routeNo", "suptNo")),
    "arrival": ("getBstaArrival", ("bstaSrvcId",)),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("kind", choices=ENDPOINTS)
    parser.add_argument("--param", action="append", default=[], metavar="NAME=VALUE")
    parser.add_argument("--env-file", type=Path, default=Path(__file__).resolve().parents[1] / ".env")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    endpoint, required = ENDPOINTS[args.kind]
    params = {}
    for entry in args.param:
        name, sep, value = entry.partition("=")
        if not sep or name not in required or not value.strip() or name in params:
            parser.error("Parameters must be unique, nonempty NAME=VALUE entries for this endpoint")
        params[name] = value
    if set(params) != set(required):
        parser.error("Required parameters: " + ", ".join(required))
    # Public-data portal general key; no key values in arguments or output.
    key = os.environ.get("JINJU_SERVICE_KEY", "").strip() or load_key(args.env_file)
    if not key:
        print("MISSING_KEY: use JINJU_SERVICE_KEY or local portal key", file=sys.stderr)
        return 2
    if args.output.exists():
        print("OUTPUT_EXISTS: choose a new output path", file=sys.stderr)
        return 2
    # Account approval detail includes /jinjubus; public Swagger omitted it.
    url = "https://apis.data.go.kr/5310000/jinjubus/" + endpoint
    started = datetime.now(timezone.utc).isoformat()
    http_status = 200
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
            ElementTree.fromstring(raw)
            payload = raw.decode("utf-8-sig")
            response_format = "xml"
    except HTTPError as exc:
        http_status = exc.code
        # Keep only known gateway diagnostic fields; never store HTML or URL.
        try:
            raw = exc.read(2_000_001)
        except (URLError, TimeoutError, OSError):
            print("NETWORK_ERROR: error body unavailable; credentials suppressed", file=sys.stderr)
            return 1
        diagnostics = {}
        try:
            root = ElementTree.fromstring(raw)
            for item in root.iter():
                name = item.tag.rsplit("}", 1)[-1]
                if name in {"returnAuthMsg", "returnReasonCode", "errMsg", "resultCode", "resultMsg"}:
                    diagnostics[name] = sanitize((item.text or "")[:500], key)
        except ElementTree.ParseError:
            pass
        payload = {"httpStatus": http_status, "gatewayDiagnostic": diagnostics}
        response_format = "http-error-summary"
    except (URLError, TimeoutError, OSError):
        print("NETWORK_ERROR: URL and credentials suppressed", file=sys.stderr)
        return 1
    except (ValueError, UnicodeError, ElementTree.ParseError):
        print("UNRECOGNIZED_RESPONSE: raw body not saved", file=sys.stderr)
        return 1
    envelope = {
        "sourceMode": "LIVE", "provider": "JINJU", "requestStartedAt": started,
        "fetchedAt": datetime.now(timezone.utc).isoformat(), "endpoint": url,
        "parameters": params, "responseFormat": response_format,
        "httpStatus": http_status,
        "response": sanitize(payload, key),
        "scope": "Single official request; source time semantics and field validity require review",
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8") as output:
        json.dump(envelope, output, ensure_ascii=False, indent=2)
        output.write("\n")
    success = http_status == 200 and isinstance(payload, dict) and str(payload.get("resultCode")) == "200"
    print("SAVED: " + ("API_OK (fields not yet verified)" if success else "API_ERROR_OR_UNKNOWN_SCHEMA"))
    return 0 if success else 1


if __name__ == "__main__":
    sys.exit(main())
