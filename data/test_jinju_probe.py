"""Jinju collector regression tests with synthetic credentials and bodies only."""
import contextlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import MagicMock, patch
from urllib.error import HTTPError, URLError

import jinju_probe as probe


class JinjuProbeTests(unittest.TestCase):
    def run_probe(self, directory, opener):
        output = Path(directory) / "result.json"
        stream = io.StringIO()
        args = ["probe", "routes", "--output", str(output)]
        with patch.dict(os.environ, {"JINJU_SERVICE_KEY": "SYNTHETIC+/KEY="}), patch("sys.argv", args), \
                patch.object(probe, "build_opener", return_value=opener), \
                contextlib.redirect_stdout(stream), contextlib.redirect_stderr(stream):
            code = probe.main()
        self.assertNotIn("SYNTHETIC", stream.getvalue())
        if output.exists():
            self.assertNotIn("SYNTHETIC", output.read_text(encoding="utf-8"))
        return code, output

    def test_approved_service_path_and_redacted_json(self):
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value.read.return_value = json.dumps({
            "resultCode": "200", "routeAll": [], "serviceKey": "SYNTHETIC+/KEY="}).encode()
        with tempfile.TemporaryDirectory() as directory:
            code, output = self.run_probe(directory, opener)
            self.assertEqual(code, 0)
            saved = json.loads(output.read_text(encoding="utf-8"))
            self.assertEqual(saved["endpoint"], "https://apis.data.go.kr/5310000/jinjubus/getRouteList")
            self.assertNotIn("serviceKey", saved["response"])
            self.assertNotIn("serviceKey", saved["parameters"])

    def test_http_error_keeps_only_redacted_gateway_diagnostics(self):
        opener = MagicMock()
        opener.open.side_effect = HTTPError("https://example.com/?serviceKey=SYNTHETIC+/KEY=", 400, "bad", {}, io.BytesIO(
            b'<error><returnReasonCode>12</returnReasonCode><returnAuthMsg>SYNTHETIC+/KEY=</returnAuthMsg><other>secret</other></error>'))
        with tempfile.TemporaryDirectory() as directory:
            code, output = self.run_probe(directory, opener)
            self.assertEqual(code, 1)
            saved = json.loads(output.read_text(encoding="utf-8"))
            self.assertEqual(saved["httpStatus"], 400)
            self.assertEqual(saved["response"]["gatewayDiagnostic"], {"returnReasonCode": "12", "returnAuthMsg": "[REDACTED]"})

    def test_http_html_body_is_not_stored(self):
        opener = MagicMock()
        opener.open.side_effect = HTTPError("https://example.com", 500, "bad", {}, io.BytesIO(b'not XML or JSON: PRIVATE-BODY'))
        with tempfile.TemporaryDirectory() as directory:
            code, output = self.run_probe(directory, opener)
            self.assertEqual(code, 1)
            self.assertNotIn("PRIVATE-BODY", output.read_text(encoding="utf-8"))

    def test_http_error_body_read_failure_does_not_leak(self):
        body = MagicMock()
        body.read.side_effect = OSError("SYNTHETIC+/KEY=")
        opener = MagicMock()
        opener.open.side_effect = HTTPError("https://example.com", 500, "bad", {}, body)
        with tempfile.TemporaryDirectory() as directory:
            code, output = self.run_probe(directory, opener)
            self.assertEqual(code, 1)
            self.assertFalse(output.exists())

    def test_api_error_code_is_not_success(self):
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value.read.return_value = b'{"resultCode":"100","resultMsg":"error"}'
        with tempfile.TemporaryDirectory() as directory:
            self.assertEqual(self.run_probe(directory, opener)[0], 1)

    def test_network_failure_does_not_save_or_leak_url(self):
        opener = MagicMock()
        opener.open.side_effect = URLError("SYNTHETIC+/KEY=")
        with tempfile.TemporaryDirectory() as directory:
            code, output = self.run_probe(directory, opener)
            self.assertEqual(code, 1)
            self.assertFalse(output.exists())

    def test_no_overwrite_or_network_when_output_exists(self):
        opener = MagicMock()
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "result.json"
            output.write_text("existing", encoding="utf-8")
            self.assertEqual(self.run_probe(directory, opener)[0], 2)
            self.assertEqual(output.read_text(encoding="utf-8"), "existing")
            opener.open.assert_not_called()


if __name__ == "__main__":
    unittest.main()
