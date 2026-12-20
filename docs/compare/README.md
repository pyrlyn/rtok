---
title: RTOK comparisons
tags:
  - rtok
  - comparison
---

# rtok comparison pages

Pairwise pages for official Kotlin rtok 0.19.0-pre.1 versus analog tools,
generated from `scripts/compare`. Start at [index.md](index.md).

To reproduce measurements and regenerate every page from the repository root:

```bash
python3 scripts/compare/run_all.py
```

See [scripts/compare/README.md](../../scripts/compare/README.md) for
dependencies, pins (corpus `12ebeb97`, seed 1414, tiktoken `o200k_base`),
and how to edit better/worse prose without losing it on regen.
