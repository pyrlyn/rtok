#!/usr/bin/env node
"use strict";

// Launcher for the native rtok binary. npm installs the platform package that matches
// the current os/cpu as an optional dependency; this script finds its binary and runs it
// with the same arguments, stdio and exit status. Nothing is downloaded at install time.

const { spawnSync } = require("node:child_process");

// "<platform>-<arch>" -> [platform package, binary path inside it]
const PLATFORMS = {
  "darwin-arm64": ["rtok-darwin-arm64", "bin/rtok"],
  "linux-x64": ["rtok-linux-x64", "bin/rtok"],
  "win32-x64": ["rtok-win32-x64", "bin/rtok.exe"],
};

function fail(message) {
  process.stderr.write(`rtok: ${message}\n`);
  process.exit(1);
}

const key = `${process.platform}-${process.arch}`;
const target = PLATFORMS[key];
if (!target) {
  fail(`unsupported platform ${key}; supported: ${Object.keys(PLATFORMS).join(", ")}`);
}

let binary;
try {
  binary = require.resolve(`${target[0]}/${target[1]}`);
} catch {
  fail(
    `the platform package ${target[0]} is not installed. ` +
      "Reinstall without --omit=optional / --no-optional, or use another install method: " +
      "https://github.com/pyrlyn/rtok#install-rtok",
  );
}

const result = spawnSync(binary, process.argv.slice(2), { stdio: "inherit", windowsHide: false });
if (result.error) {
  fail(`cannot run ${binary}: ${result.error.message}`);
}
if (result.signal) {
  // Report a signal death the way a shell does.
  const signals = require("node:os").constants.signals;
  process.exit(128 + (signals[result.signal] || 0));
}
process.exit(result.status === null ? 1 : result.status);
