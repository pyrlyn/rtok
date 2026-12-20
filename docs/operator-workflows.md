---
title: Operator workflows
tags:
  - rtok
  - guide
---

# Operator workflows

[Home](Home.md) · [Usage](Usage.md) · [Architecture](Architecture.md)

Run these commands from the checkout you mean to inspect. Use
`rtok <command> --help` for installed-version flags. Start with read-only
views and inspect any plan before applying changes to host configurations,
Git worktrees, or a provider.

## Inspect and diagnose

```sh
rtok info
rtok doctor
rtok logs
rtok report --format md --since 7d
```

`doctor` checks hooks, installed MCP entries and the proxy chain. For a
preview of fixes, use `rtok doctor --fix --yes --dry-run`; without
`--dry-run`, `--yes` applies changes without asking. The [browser and
terminal views](web.md) share RTOK's operator model;
`report` renders that model as Markdown, HTML or PDF. See [logs](log.md)
and [OpenTelemetry tracing](tracing.md) if an issue needs more detail.

## Worktrees and tasks

```sh
rtok worktree list
rtok task list --all
rtok task ready
```

`worktree` works with the current Git repository. It records ownership
and can create, adopt or remove a worktree. `worktree finish` can commit,
push, open a pull request and request auto-merge; it is not a read-only
status command. Inspect its help and use `--no-auto-merge` if appropriate.

`task` reads the configured adapter (disk, GitHub or GitLab), assigns task IDs,
and tracks status, assignees and dependencies. Configure the project adapter
first; see [task board](design/task-board.md) before writing tasks to a
remote service.

## Other operational commands

| Command | What it does |
| --- | --- |
| `rtok demon status` | Inspect supervised RTOK services; the other subcommands change running services. |
| `rtok batch` | Submit, inspect or retrieve provider Batch jobs through the [proxy](proxy.md); submission is not a dry run. |
| `rtok bench --dry-run` | Preview a benchmark schedule once inputs are configured; a real run launches configured agents. |
| `rtok completions`, `rtok man` | Discover shell-completion and man-page generation options. |

The [module map](Modules.md) points to the command specs, operator model
and task/worktree implementations.
