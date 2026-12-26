---
title: Obsidian vault guide
aliases:
  - Documentation conventions
tags:
  - rtok
  - guide
---

# Obsidian vault guide

In Obsidian, open the **repository root** as the vault, then open
[docs/Home.md](Home.md). Do not open only `docs/`: notes also link to source,
the changelog, the roadmap, host manifests and skills outside that directory.

[Home](Home.md) is the map of content; [README](README.md) is a compact
GitHub index. Start with [Usage](Usage.md) to run RTOK, then go to a
surface guide or to [Architecture](Architecture.md) for implementation details.

## Keep notes portable

- Use YAML properties for `title` and `tags`; add `aliases` if they help search.
  Use normal headings, relative Markdown links and fenced examples so links
  also work on GitHub. New notes should be reachable from Home or a linked note.
- Prefer one maintained explanation per feature. Link to source and related
  notes instead of repeating commands across several pages.
- Separate implemented behavior, tested targets, and future plans. Put
  supporting test names or a reproducible command next to claims.
- Keep repository-wide settings in [app.json](../.obsidian/app.json). Local
  workspace layouts, caches and community plugins are not part of the vault
  in Git. No community plugin is required to use these notes.

Run `mise run test-scripts` before submitting a docs change. The test
checks local links and walks the note graph from Home. See
[contributor rules](../AGENTS.md).
