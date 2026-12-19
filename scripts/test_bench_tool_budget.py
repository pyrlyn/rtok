import json
from pathlib import Path
import unittest
from bench_tool_budget import FULL, benchmark, resolve, scoped

ROOT = Path(__file__).parent
CATALOG = json.loads((ROOT.parent / "rtok/src/commonTest/fixtures/mcp_catalog_github.json").read_text())["tools"]
CASES = json.loads((ROOT / "tool_budget_cases.json").read_text())

class ToolBudgetTest(unittest.TestCase):
    def test_present_schemas_identical(self):
        originals = {t["name"]: t for t in CATALOG}
        for case in CASES:
            for tool in scoped(CATALOG, case["allow"], case.get("descriptions"))[:-1]:
                self.assertEqual({k:v for k,v in originals[tool["name"]].items() if k != "description"},
                                 {k:v for k,v in tool.items() if k != "description"})

    def test_wrong_shortlist_requires_expansion(self):
        case = CASES[-1]
        small = scoped(CATALOG, case["allow"])
        with self.assertRaises(ValueError):
            resolve(CATALOG, small, case["required"][0])
        full = resolve(CATALOG, small, FULL["name"])
        self.assertEqual(CATALOG, resolve(CATALOG, full, case["required"][0]))

    def test_unknown_scope_uses_full(self):
        self.assertEqual(CATALOG, scoped(CATALOG, ["missing"]))
        self.assertEqual(CATALOG, scoped(CATALOG, []))

    def test_control_costs_more_than_full(self):
        rows = list(benchmark(CATALOG, CASES))
        for row in rows[:-1]:
            self.assertFalse(row["missing"])
            self.assertLess(row["scoped_compact"], row["full"])
        self.assertTrue(rows[-1]["missing"])
        self.assertGreater(rows[-1]["initial_plus_full_retry"], rows[-1]["full"])
