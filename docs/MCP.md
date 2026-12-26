---
title: MCP server
aliases:
  - MCP transport
tags:
  - rtok
  - guide
---

# MCP server

[Home](Home.md) · [Usage](Usage.md) · [Host setup](agents.md) · [Architecture](Architecture.md)

RTOK's MCP server exposes local tools over JSON-RPC. It is separate from the
[API proxy](proxy.md), which handles model requests rather than tool calls.

| Entry point | Use it for |
| --- | --- |
| `rtok mcp --host <host>` | A host starts its own local server over stdin/stdout. |
| `rtok mcp --call <tool> --json '<object>'` | Try one tool in the current project without starting an MCP client. |
| `rtok mcp --http` | Authenticated Streamable HTTP at `http://127.0.0.1:8791/mcp` by default. |
| `rtok mcp -- <server> [args...]` | Wrap an existing local stdio MCP server rather than serve RTOK's tools. |
| `rtok mcp ping [host]` | Check an installed host's RTOK MCP entry. |

From a checkout with a README:

```sh
rtok mcp --call read --json '{"path":"README.md"}'
```

[Read and search](read.md), [memory](memory.md), the [graph](graph.md),
[cached Rust docs](docs-plugin.md), expansion and session/project tools come
from the enabled plugins and MCP tool groups. Use the client's `tools/list`
rather than assuming every client sees the same list. `agents_list` and
`agent_show` retain their full JSON by default; set `"compact": true` to
request omitted fields and, in the list, shortened IDs and suppressed idle
bookkeeping sessions (unless `"all": true`).

## Streamable HTTP

Start from the intended project directory, not the filesystem root or home.
Give the server a bearer token of at least 16 visible ASCII characters via
`RTOK_MCP_TOKEN` or `[mcp] token`; do not put the secret in a committed vault
note. Authorize the client with that same token. Keep the service on loopback
unless you deliberately operate a TLS front end and set `[mcp] public_url`.
The implementation validates the HTTP host and origin. A configured
`[mcp] http_tools` allow-list controls HTTP separately from stdio; the
default is `read`, `search` and `tree`, with `expand` always available.
Tools requiring the identity of a particular live agent are never offered by
HTTP. It does not reproduce a local host's session binding.

## Implementation and limits

- [Server](../rtok/src/nativeMain/kotlin/rtok/mcp/Server.kt) handles JSON-RPC,
  tool dispatch and measurement. [HTTP transport](../rtok/src/nativeMain/kotlin/rtok/mcp/Http.kt)
  wraps that server without a per-client agent identity.
- [MCP config core](mcp-config.md) edits a host's config during
  `rtok agents install`; it is not the server implementation.
- A shared desktop server needs the host hook's per-call identity for
  relative project paths and agent-bound tools. See the [shared desktop
  case](agents.md#enable--disable). A direct `--call` uses its own working
  directory.
- The [shortlist guard](token-savings.md#offline-pilot-avoid-the-wrong-tool-shortlist-retry)
  is an offline experiment, not an enabled runtime path or provider billing result.
