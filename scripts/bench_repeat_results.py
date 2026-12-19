"""Offline replay of opt-in deltas for repeated command results (no provider or runtime wiring)."""
import difflib
import json
from dataclasses import dataclass, replace


@dataclass(frozen=True)
class Result:
    session: str
    cwd: str
    argv: tuple
    status: int
    body: str
    stderr: str = ""


def wire(result):
    return json.dumps(result.__dict__, ensure_ascii=False, separators=(",", ":"))


def estimate(text):
    """Match rtok's documented rough JSON estimator, not a provider tokenizer."""
    return (len(text) + 2) // 3


def eligible(result):
    return (result.status == 0 and not result.stderr and "\0" not in result.body
            and len(result.body) <= 24_000 and result.body.count("\n") <= 350)


def substitute(previous, current, pointer):
    """Return untouched result unless an exact delta is cheaper in serialized context."""
    if (not eligible(previous) or not eligible(current)
            or (previous.session, previous.cwd, previous.argv)
            != (current.session, current.cwd, current.argv)):
        return current
    a, b = (r.body.splitlines(keepends=True) for r in (previous, current))
    changes = [(i, j, b[k:l]) for op, i, j, k, l in
               difflib.SequenceMatcher(None, a, b).get_opcodes() if op != "equal"]
    note = "# Same command; replace original line ranges [start,end) with these lines. "
    candidate = replace(current, body=note + json.dumps(
        {"base": pointer - 1, "expand": pointer, "changes": changes}, ensure_ascii=False))
    return candidate if estimate(wire(candidate)) < estimate(wire(current)) else current


def replay(results):
    # Synthetic ordinals refer only to exact originals retained by this offline replay.
    # Use deltas only against the previous visible full result; never produce pointer chains.
    previous_full = None
    for index, current in enumerate(results, 1):
        output = substitute(previous_full, current, index) if previous_full else current
        yield output
        previous_full = current if output is current else None


def fixture():
    common = "".join(f"PASS suite/test_case_{i:03} (expected output and status verified)\n"
                     for i in range(100))
    row = Result("session-a", "/sample/project", ("pytest", "-v"), 0, common + "100 passed\n")
    return [
        row,
        replace(row, body=common + "PASS suite/new_test\n101 passed\n"),
        replace(row, status=1, body=common + "FAIL suite/test_settings.py:42\n",
                stderr="AssertionError: expected enabled\n"),
        row,
        row,
        replace(row, cwd="/sample/other"),
        replace(row, cwd="/sample/other", body="ok\n"),
    ]


def main():
    results = fixture()
    output = list(replay(results))
    baseline = sum(estimate(wire(row)) for row in results)
    pilot = sum(estimate(wire(row)) for row in output)
    print(json.dumps({"fixture": "synthetic pytest replay", "results": len(results),
                      "rewritten": sum(a is not b for a, b in zip(results, output)),
                      "estimated_baseline": baseline, "estimated_pilot": pilot,
                      "estimated_saved": baseline - pilot,
                      "provider_billed": None}, indent=2))


if __name__ == "__main__":
    main()
