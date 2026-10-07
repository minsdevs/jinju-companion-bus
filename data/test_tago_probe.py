"""Offline safety tests. These do not establish upstream API availability."""
import contextlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from urllib.error import HTTPError, URLError
from urllib.parse import quote

import tago_probe as probe


class ProbeTests(unittest.TestCase):
    def test_redaction_in_nested_values_and_keys(self):
        key = "SYNTHETIC+/KEY="
        clean = probe.sanitize({"serviceKey": key, key: [key, quote(key, safe="")]}, key)
        self.assertEqual(clean, {"[REDACTED]": ["[REDACTED]", "[REDACTED]"]})

    def test_api_errors_and_unknown_shapes_are_not_success(self):
        for value in ([], None, {"response": None}, {"response": {"header": ""}},
                      {"response": {"header": {"resultCode": 99}}},
                      {"OpenAPI_ServiceResponse": {"cmmMsgHeader": {"returnReasonCode": "04"}}}):
            self.assertFalse(probe.api_ok(value))
        self.assertTrue(probe.api_ok({"response": {"header": {"resultCode": "00"}}}))

    def test_redirect_is_refused(self):
        self.assertIsNone(probe.NoRedirect().redirect_request(None, None, 302, "", {}, "https://example.com"))

    def run_probe(self, directory, key="SYNTHETIC-TEST-KEY", opener=None, extra=()):
        output = Path(directory) / "result.json"
        args = ["probe", "cities", "--env-file", str(Path(directory) / ".env"), "--output", str(output), *extra]
        stream = io.StringIO()
        with patch.dict(os.environ, {"TAGO_SERVICE_KEY": key}), patch("sys.argv", args), \
                patch.object(probe, "build_opener", return_value=opener), \
                contextlib.redirect_stdout(stream), contextlib.redirect_stderr(stream):
            result = probe.main()
        self.assertNotIn("SYNTHETIC-TEST-KEY", stream.getvalue())
        return result, output, stream.getvalue()

    def test_missing_key_does_not_write(self):
        with tempfile.TemporaryDirectory() as directory:
            result, output, _ = self.run_probe(directory, key="")
            self.assertEqual(result, 2)
            self.assertFalse(output.exists())

    def test_network_errors_do_not_expose_request_url(self):
        from unittest.mock import Mock
        for error in (URLError("https://example.com/?serviceKey=SYNTHETIC-TEST-KEY"),
                      HTTPError("https://example.com/?serviceKey=SYNTHETIC-TEST-KEY", 403, "denied", {}, None)):
            opener = Mock()
            opener.open.side_effect = error
            with tempfile.TemporaryDirectory() as directory:
                result, output, message = self.run_probe(directory, opener=opener)
                self.assertEqual(result, 1)
                self.assertFalse(output.exists())
                self.assertNotIn("https://", message)

    def test_output_is_not_overwritten(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "result.json"
            output.write_text("existing", encoding="utf-8")
            result, _, _ = self.run_probe(directory)
            self.assertEqual(result, 2)
            self.assertEqual(output.read_text(encoding="utf-8"), "existing")

    def test_empty_success_preserves_response_and_timing(self):
        from unittest.mock import MagicMock
        payload = {"response": {"header": {"resultCode": "00"}, "body": {"items": "", "totalCount": 0}}}
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value.read.return_value = json.dumps(payload).encode()
        with tempfile.TemporaryDirectory() as directory:
            result, output, _ = self.run_probe(directory, opener=opener)
            self.assertEqual(result, 0)
            saved = json.loads(output.read_text(encoding="utf-8"))
            self.assertEqual(saved["response"], payload)
            self.assertNotIn("observedAt", saved)
            self.assertIn("fetchedAt", saved)
            self.assertNotIn("serviceKey", saved["parameters"])

    def test_bom_env_and_environment_precedence(self):
        with tempfile.TemporaryDirectory() as directory:
            env = Path(directory) / ".env"
            env.write_text('TAGO_SERVICE_KEY="SYNTHETIC-FILE-KEY"\n', encoding="utf-8-sig")
            with patch.dict(os.environ, {"TAGO_SERVICE_KEY": ""}):
                self.assertEqual(probe.load_key(env), "SYNTHETIC-FILE-KEY")
            with patch.dict(os.environ, {"TAGO_SERVICE_KEY": "SYNTHETIC-ENV-KEY"}):
                self.assertEqual(probe.load_key(env), "SYNTHETIC-ENV-KEY")

    def test_xml_gateway_error_is_saved_redacted_and_fails(self):
        from unittest.mock import MagicMock
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value.read.return_value = (
            b'<OpenAPI_ServiceResponse><returnReasonCode>30</returnReasonCode>'
            b'<message>SYNTHETIC-TEST-KEY</message></OpenAPI_ServiceResponse>')
        with tempfile.TemporaryDirectory() as directory:
            result, output, _ = self.run_probe(directory, opener=opener)
            self.assertEqual(result, 1)
            saved = json.loads(output.read_text(encoding="utf-8"))
            self.assertEqual(saved["responseFormat"], "xml")
            self.assertNotIn("SYNTHETIC-TEST-KEY", saved["response"])
            self.assertIn("[REDACTED]", saved["response"])

    def test_unknown_body_is_not_saved(self):
        from unittest.mock import MagicMock
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value.read.return_value = b'not json or xml'
        with tempfile.TemporaryDirectory() as directory:
            result, output, _ = self.run_probe(directory, opener=opener)
            self.assertEqual(result, 1)
            self.assertFalse(output.exists())


if __name__ == "__main__":
    unittest.main()
