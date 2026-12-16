#!/bin/sh
# Copyright (c) 2026 Ivan Tugay
# SPDX-License-Identifier: GPL-3.0-or-later
# Licensed under GPL-3.0 or later; see https://www.gnu.org/licenses/gpl-3.0.html

# rtok hook launcher for the Antigravity CLI and Desktop plugin (D21: fail open with the ketch hint).
# Desktop apps may start without a shell PATH, so resolve the binary by hand.
event="$1"
for bin in "$(command -v rtok-hook 2>/dev/null)" "$HOME/.ketch/bin/rtok-hook" \
  /usr/local/bin/rtok-hook /opt/homebrew/bin/rtok-hook; do
  if [ -n "$bin" ] && [ -x "$bin" ]; then
    exec "$bin" "$event" --host antigravity
  fi
done
for bin in "$(command -v rtok 2>/dev/null)" "$HOME/.ketch/bin/rtok" \
  /usr/local/bin/rtok /opt/homebrew/bin/rtok; do
  if [ -n "$bin" ] && [ -x "$bin" ]; then
    exec "$bin" hook "$event" --host antigravity
  fi
done
# Antigravity parses strict camelCase protojson on stdout: stay empty `{}` on every event
# except SessionStart, where a single systemMessage tells the user how to install rtok.
if [ "$event" = "SessionStart" ]; then
  printf '%s\n' '{"injectSteps":[{"systemMessage":{"systemMessage":"rtok is not installed; run ketch install pyrlyn/rtok to enable it."}}]}'
else
  printf '%s\n' '{}'
fi
exit 0
