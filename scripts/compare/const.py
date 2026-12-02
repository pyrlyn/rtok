"""Shared constants for the rtok compare pipeline. English only."""

from __future__ import annotations

# Corpus pin: rust rtok at the c14 fixture commit, now hosted in the archived
# research repo (read-only). Official product is pyrlyn/rtok (Kotlin).
ARCHIVE_REPO = "https://github.com/pyrlyn-archive/rtok-experimental"
ARCHIVE_CORPUS_SHA = "12ebeb972e2bea88bec939a9ca9b436db884de13"
ARCHIVE_RESEARCH_SHA = "33bcb6f2996b862afeb1abc1c86c9ea723030266"
ARCHIVE_C14_SHA = "a03161182d66d448bd56927c5a550625d36f86c8"
RTOK_PRODUCT = "https://github.com/pyrlyn/rtok"
RTOK_RELEASE = "https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1"
RTOK_VERSION_DEFAULT = "0.19.0-pre.1"
SEED_DEFAULT = 1414
TOKENIZER_DEFAULT = "tiktoken o200k_base"
DATE_DEFAULT = "2026-12-02"

RESEARCH_MD = f"{ARCHIVE_REPO}/blob/{ARCHIVE_RESEARCH_SHA}/research.md"
COMPARISON_DIR = f"{ARCHIVE_REPO}/tree/{ARCHIVE_C14_SHA}/docs/comparison"
C14_DIR = f"{ARCHIVE_REPO}/tree/{ARCHIVE_C14_SHA}/bench/c14"
CORPUS_TREE = f"{ARCHIVE_REPO}/tree/{ARCHIVE_CORPUS_SHA}"

SKIPPED_BY_OWNER = [
    {
        "id": "memos",
        "name": "MemOS",
        "url": "https://github.com/MemTensor/MemOS",
        "reason": "Skipped by owner (2026-12-02). No page and no measurement in this campaign.",
    },
    {
        "id": "tokeneconomizer",
        "name": "TokenEconomizer",
        "url": "https://github.com/microsoft/TokenEconomizer",
        "reason": "Skipped by owner (2026-12-02). No page and no measurement in this campaign.",
    },
    {
        "id": "ponytail",
        "name": "ponytail",
        "url": "https://github.com/dietrichgebert/ponytail",
        "reason": "Skipped by owner (2026-12-02). No page and no measurement in this campaign (including no carry-over of earlier probes).",
    },
]


def archive(*parts: str, sha: str = ARCHIVE_C14_SHA) -> str:
    path = "/".join(parts).lstrip("/")
    return f"{ARCHIVE_REPO}/blob/{sha}/{path}"
