import json
from pathlib import Path
import unittest
from bench_tool_budget import FULL, benchmark, guarded_scope, resolve, scoped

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

    def test_guard_preserves_first_attempt_savings_but_removes_ambiguous_retry(self):
        rows = list(benchmark(CATALOG, CASES))
        for row in rows[:-1]:
            self.assertEqual("explicit_route", row["guarded_reason"])
            self.assertLess(row["guarded_total_with_retry_context"], row["full"])
            self.assertFalse(row["guarded_missing"])
        wrong = rows[-1]
        self.assertEqual("unscoped_or_ambiguous", wrong["guarded_reason"])
        self.assertEqual(wrong["initial_plus_full_retry"] + 120, wrong["legacy_total_with_retry_context"])
        self.assertEqual(wrong["full"], wrong["guarded_total_with_retry_context"])
        self.assertFalse(wrong["guarded_missing"])

    def test_guard_falls_back_for_unseen_ambiguous_or_missing_capabilities(self):
        for routes in [None, [], ["new_task"], [None], ["repository_source_read", "pull_request_read"]]:
            with self.subTest(routes=routes):
                self.assertEqual(CATALOG, guarded_scope(CATALOG, routes)[0])
        incomplete = [tool for tool in CATALOG if tool["name"] != "search_code"]
        self.assertEqual((incomplete, "catalog_mismatch"), guarded_scope(incomplete, ["repository_source_read"]))

    def test_known_but_incorrect_caller_route_still_has_a_real_retry_cost(self):
        case = dict(CASES[-1], request_routes=["repository_source_read"])
        row, = benchmark(CATALOG, [case])
        self.assertEqual("explicit_route", row["guarded_reason"])
        self.assertEqual(["get_pull_request"], row["guarded_missing"])
        self.assertEqual(row["guarded_catalog"] + row["full"] + 120, row["guarded_total_with_retry_context"])

    def test_guard_does_not_add_expansion_to_a_catalog_that_is_already_minimal(self):
        minimal = [tool for tool in CATALOG if tool["name"] in {"get_file_contents", "search_code"}]
        self.assertEqual((minimal, "no_size_gain"), guarded_scope(minimal, ["repository_source_read"]))
