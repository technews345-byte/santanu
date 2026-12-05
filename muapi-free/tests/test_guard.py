import sys
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import muapi_free as mf  # noqa: E402


class GuardTest(unittest.TestCase):
    def run_with(self, estimate_reply):
        calls = []

        def fake_http(method, path, body=None, timeout=60):
            calls.append(path)
            if path.endswith("/estimate-cost"):
                return estimate_reply
            return 200, {"request_id": "r1", "cost": {"amount_usd": 0.0}}

        with mock.patch.object(mf, "http", fake_http):
            try:
                mf.submit("some-model", {"prompt": "x"})
            except mf.NotFree:
                pass
        return [p for p in calls if not p.endswith("/estimate-cost")]

    def test_free_job_is_submitted(self):
        self.assertEqual(self.run_with((200, {"cost": 0.0})), ["/api/v1/some-model"])

    def test_paid_job_is_refused(self):
        self.assertEqual(self.run_with((200, {"cost": 0.02})), [])

    def test_unpriceable_job_is_refused(self):
        self.assertEqual(self.run_with((400, {"detail": {"error": {"code": "COST_CALC_FAILED"}}})), [])
        self.assertEqual(self.run_with((200, {"cost": None})), [])
        self.assertEqual(self.run_with((200, {"cost": False})), [])

    def test_inputs_parse_json_values(self):
        self.assertEqual(
            mf.parse_inputs(["opacity=0.7", "position=bottom-right", "flag=true"]),
            {"opacity": 0.7, "position": "bottom-right", "flag": True},
        )


if __name__ == "__main__":
    unittest.main()
