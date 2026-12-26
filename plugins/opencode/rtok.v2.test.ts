// Copyright (c) 2026 Ivan Tugay
// SPDX-License-Identifier: GPL-3.0-or-later

import assert from "node:assert/strict";
import { test } from "node:test";
import rtok, { createV2Setup } from "./rtok.ts";

async function host(...args: Parameters<typeof createV2Setup>) {
  type Call = (event: Record<string, unknown>) => void | Promise<void>;
  const hooks = new Map<string, Call>();
  const domain = (name: string) => ({
    hook: async (key: string, cb: Call) => { hooks.set(`${name}.${key}`, cb); },
  });
  await createV2Setup(...args)({
    tool: domain("tool"), session: domain("session"),
  } as unknown as Parameters<ReturnType<typeof createV2Setup>>[0]);
  return async (name: string, event: Record<string, unknown>) => {
    const hook = hooks.get(name);
    assert.ok(hook, name);
    await hook(event);
  };
}

test("shared descriptor keeps the legacy server and V2 setup entrypoints", async () => {
  assert.equal(rtok.id, "rtok");
  assert.equal(typeof rtok.setup, "function");
  assert.equal(typeof (await rtok.server())["tool.execute.before"], "function");
});

test("V2 guard denies with its reason and never rewrites input", async () => {
  const input = { command: "git status", cwd: "/space here", timeout: 250 };
  const before = { tool: "shell", input, sessionID: "first" };
  const run = await host(undefined, undefined, (tool, args, sid) => {
    assert.equal(tool, "shell");
    assert.equal(sid, "first");
    assert.equal(args, input);
    return { allow: false, reason: "already known" };
  });
  await assert.rejects(() => run("tool.execute.before", before), /already known/);
  const allow = await host(undefined, undefined, () => ({ allow: true, missing: true }));
  await allow("tool.execute.before", before);
  assert.equal(before.input, input);
  assert.deepEqual(input, { command: "git status", cwd: "/space here", timeout: 250 });
});

test("V2 reduces plain completed shell/skill content, not structured output or metadata", async () => {
  const calls: string[] = [];
  const run = await host((command) => { calls.push(command); return "short"; }, undefined, undefined, () => {});
  for (const [tool, input, content] of [
    ["shell", { command: "git status" }, [{ type: "text", text: "long" }]],
    ["skill", { name: "demo" }, "long"],
  ] as const) {
    const output = { output: "long", exitCode: 0, truncated: false };
    const metadata = { witness: true };
    const event = { tool, input, sessionID: "s", status: "completed", result: { content, output, metadata } };
    await run("tool.execute.after", event);
    assert.deepEqual(event.result.content, typeof content === "string" ? "short" : [{ type: "text", text: "short" }]);
    assert.equal(event.result.output, output);
    assert.equal(event.result.metadata, metadata);
  }
  assert.deepEqual(calls, ["git status", "skill demo"]);
});

test("V2 keeps failed/background/truncated/already wrapped and multimodal results", async () => {
  const run = await host(() => { throw Error("unexpected filter"); }, undefined, undefined, () => {});
  for (const extra of [
    { status: "error", error: { message: "fail" } },
    { result: { content: "Error", output: { exitCode: 1, truncated: false } } },
    { result: { content: "Running", output: { exitCode: null, truncated: false, shellID: "s" } } },
    { result: { content: "Truncated", output: { exitCode: 0, truncated: true } } },
    { result: { content: [{ type: "text", text: "text" }, { type: "file", uri: "file:///report" }], output: { exitCode: 0, truncated: false } } },
    { codemode: true },
    { input: { command: "rtok run -- git status" } },
  ]) {
    const event = { tool: "shell", input: { command: "git status" }, sessionID: "s", status: "completed",
      result: { content: "body", output: { exitCode: 0, truncated: false } }, ...extra };
    const expected = structuredClone(event);
    await run("tool.execute.after", event);
    assert.deepEqual(event, expected);
  }
});

test("V2 compaction adds context and restores once per session", async () => {
  const hits: string[] = [];
  const run = await host(undefined, (event, raw) => {
    const sid = JSON.parse(raw).session_id;
    hits.push(`${event}:${sid}`);
    return event === "PreCompact" ? "" : `${event} ${sid}`;
  });
  for (const sid of ["a", "b"]) {
    const event = { sessionID: sid, system: [{ type: "text", text: "native" }] };
    await run("session.compaction", event);
    assert.deepEqual(event.system.map((x) => x.text), ["native", `SessionStart ${sid}`]);
    assert.equal("result" in event, false);
  }
  for (const [sid, expected] of [["other", []], ["b", ["PostCompact b"]], ["a", ["PostCompact a"]], ["a", []]] as const) {
    const event = { sessionID: sid, system: [] as { text: string }[] };
    await run("session.context", event);
    assert.deepEqual(event.system.map((x) => x.text), expected);
  }
  assert.deepEqual(hits, ["PreCompact:a", "SessionStart:a", "PreCompact:b", "SessionStart:b", "PostCompact:b", "PostCompact:a"]);
});
