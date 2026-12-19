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

def benchmark(catalog, cases):
    for case in cases:
        shortlist = scoped(catalog, case["allow"])
        compact = scoped(catalog, case["allow"], case.get("descriptions"))
        required = set(case["required"])
        if not required.issubset(t["name"] for t in catalog):
            raise ValueError("Fixture requires tool absent from full catalog")
        missing = required - {t["name"] for t in compact}
        cold = estimate(catalog)
        yield {"case": case["id"], "full": cold, "scoped": estimate(shortlist),
               "scoped_compact": estimate(compact), "missing": sorted(missing),
               "initial_plus_full_retry": estimate(compact) + cold if missing else None}

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    here = Path(__file__).resolve().parent
    p.add_argument("catalog", type=Path, nargs="?",
                   default=here.parent / "rtok/src/commonTest/fixtures/mcp_catalog_github.json")
    p.add_argument("cases", type=Path, nargs="?", default=here / "tool_budget_cases.json")
    args = p.parse_args()
    print(json.dumps(list(benchmark(json.loads(args.catalog.read_text())["tools"],
                                    json.loads(args.cases.read_text()))), indent=2))
