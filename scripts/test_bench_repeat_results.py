import json
import unittest
from dataclasses import replace

from bench_repeat_results import eligible, estimate, fixture, replay, substitute, wire


class RepeatResultsTest(unittest.TestCase):
    def test_exact_reconstruction_and_no_pointer_chains(self):
        baseline = fixture()
        output = list(replay(baseline))
        for i, (original, reduced) in enumerate(zip(baseline, output)):
            if original is reduced:
                continue
            receipt = json.loads(reduced.body[reduced.body.index("{"):])
            self.assertEqual(i, receipt["base"])
            self.assertEqual(i + 1, receipt["expand"])
            self.assertIs(output[i - 1], baseline[i - 1])
            lines = baseline[i - 1].body.splitlines(keepends=True)
            for start, end, changed in reversed(receipt["changes"]):
                lines[start:end] = changed
            self.assertEqual(original.body, "".join(lines))
            self.assertEqual((original.cwd, original.argv, original.status),
                             (reduced.cwd, reduced.argv, reduced.status))
            self.assertLess(estimate(wire(reduced)), estimate(wire(original)))
        self.assertEqual(2, sum(a is not b for a, b in zip(baseline, output)))

    def test_failure_and_error_location_remain_verbatim(self):
        baseline = fixture()
        failed = baseline[2]
        self.assertIs(substitute(baseline[1], failed, 3), failed)
        self.assertIn("suite/test_settings.py:42", wire(failed))
        self.assertIn("AssertionError", wire(failed))
        self.assertEqual(1, failed.status)
        self.assertIs(list(replay(baseline))[2], failed)

    def test_no_gain_and_context_changes_remain_raw(self):
        row = fixture()[0]
        tiny = replace(row, body="ok\n")
        for current in (tiny, replace(row, session="other"), replace(row, cwd="/other"),
                        replace(row, argv=("npm", "test")), replace(row, stderr="warning"),
                        replace(row, body="x\0"), replace(row, body="x" * 24_001)):
            self.assertIs(substitute(row, current, 2), current)
        self.assertTrue(eligible(row))


if __name__ == "__main__":
    unittest.main()
