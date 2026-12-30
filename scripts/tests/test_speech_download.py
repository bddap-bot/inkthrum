import io
import pathlib
import runpy
import unittest
import urllib.error
from unittest.mock import patch


class SpeechDownload(unittest.TestCase):
    @patch("time.sleep")
    @patch("urllib.request.urlopen")
    def test_rate_limit_then_success(self, request, sleep):
        retry = urllib.error.HTTPError("https://example.org", 429, "", {}, None)
        request.side_effect = [retry, retry, io.BytesIO(b"payload")]
        script = pathlib.Path(__file__).resolve().parents[1] / "prepare-speech.py"
        with patch("pathlib.Path.exists", return_value=False), patch("pathlib.Path.mkdir"), \
                patch("pathlib.Path.write_bytes") as write, patch("pathlib.Path.read_bytes", return_value=b"bad"):
            with self.assertRaisesRegex(SystemExit, "digest mismatch"):
                runpy.run_path(str(script))
        write.assert_called_once_with(b"payload")
        self.assertEqual([c.args[0] for c in sleep.call_args_list], [5, 10])
