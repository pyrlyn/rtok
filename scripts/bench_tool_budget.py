"""Offline catalog sizing only, not a provider tool or model evaluation."""
import argparse
import copy
import json
from pathlib import Path

FULL = {"name": "request_full_catalog", "description": "Ask for the full tool catalog if this shortlist is insufficient.",
        "input_schema": {"type": "object", "properties": {}, "additionalProperties": False}}
def estimate(tools):
    # Approximate JSON tokens, same 3 code points per token baseline as rtok's docs.
    payload = json.dumps(tools, ensure_ascii=False, separators=(",", ":"))
    return (len(payload) + 2) // 3

def scoped(catalog, allow, descriptions=None):
    names = [tool["name"] for tool in catalog]
    if len(set(names)) != len(names) or FULL["name"] in names:
        raise ValueError("Ambiguous catalog")
    if not allow or not set(allow).issubset(names):
        return copy.deepcopy(catalog)
    tools = [copy.deepcopy(t) for t in catalog if t["name"] in allow]
    for tool in tools:
        desc = (descriptions or {}).get(tool["name"])
        if desc and len(desc) < len(tool.get("description", "")):
            tool["description"] = desc
    return tools + [copy.deepcopy(FULL)]

def resolve(catalog, shortlist, requested):
    """Local mock of an explicit expansion; unknown names fail closed."""
    if requested == FULL["name"]:
        return copy.deepcopy(catalog)
    if requested not in {t["name"] for t in shortlist}:
        raise ValueError("Tool is not in the advertised catalog; request_full_catalog first")
    return shortlist

# Candidate explicit caller-provided route capabilities, not inferred from prompt words.
# Required-tool labels are confined to benchmark() and never passed to this policy.
ROUTE_TOOLS = {
    "repository_source_read": ("get_file_contents", "search_code"),
    "pull_request_read": ("list_pull_requests", "get_pull_request", "get_file_contents"),
}


def guarded_scope(catalog, routes):
    """Only a single, explicit, known route may select a shortlist."""
    names = [tool["name"] for tool in catalog]
    if not isinstance(routes, list) or len(routes) != 1 or not isinstance(routes[0], str):
        return copy.deepcopy(catalog), "unscoped_or_ambiguous"
    allow = ROUTE_TOOLS.get(routes[0])
    if allow is None:
        return copy.deepcopy(catalog), "unknown_route"
    if len(set(names)) != len(names) or FULL["name"] in names or not set(allow).issubset(names):
        return copy.deepcopy(catalog), "catalog_mismatch"
    candidate = scoped(catalog, allow)
    if estimate(candidate) >= estimate(catalog):
        return copy.deepcopy(catalog), "no_size_gain"
    return candidate, "explicit_route"


def benchmark(catalog, cases):
    for case in cases:
        shortlist = scoped(catalog, case["allow"])
        compact = scoped(catalog, case["allow"], case.get("descriptions"))
        required = set(case["required"])
        if not required.issubset(t["name"] for t in catalog):
            raise ValueError("Fixture requires tool absent from full catalog")
        missing = required - {t["name"] for t in compact}
        cold = estimate(catalog)
        # Optional extra retained exchange, above the ordinary first-request context.
        # The prior catalog is charged as the first request, never added again to this field.
        extra = case.get("retry_extra_context_tokens", 0)
        if type(extra) is not int or extra < 0:
            raise ValueError("retry_extra_context_tokens must be a non-negative integer")
        guarded, reason = guarded_scope(catalog, case.get("request_routes"))
        guarded_missing = required - {t["name"] for t in guarded}
        guarded_size = estimate(guarded)
        yield {"case": case["id"], "full": cold, "scoped": estimate(shortlist),
               "scoped_compact": estimate(compact), "missing": sorted(missing),
               "initial_plus_full_retry": estimate(compact) + cold if missing else None,
               "legacy_total_with_retry_context": estimate(compact) + (cold + extra if missing else 0),
               "guarded_catalog": guarded_size, "guarded_reason": reason,
               "guarded_missing": sorted(guarded_missing),
               "guarded_total_with_retry_context": guarded_size + (cold + extra if guarded_missing else 0)}

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    here = Path(__file__).resolve().parent
    p.add_argument("catalog", type=Path, nargs="?",
                   default=here.parent / "rtok/src/commonTest/fixtures/mcp_catalog_github.json")
    p.add_argument("cases", type=Path, nargs="?", default=here / "tool_budget_cases.json")
    args = p.parse_args()
    print(json.dumps(list(benchmark(json.loads(args.catalog.read_text())["tools"],
                                    json.loads(args.cases.read_text()))), indent=2))
