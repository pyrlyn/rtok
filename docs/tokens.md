# Token estimator (`rtok.estimate`)

**How it works.** `ceil(chars / charsPerToken)` per class (Code 3.5, Prose 4.2, Json 3.0, Cjk 1.0
from `[estimator]`); chars are Unicode code points. Not a billed count.

`rtok stats --calibrate` fits those four rates from Anthropic `POST /v1/messages/count_tokens`
(`CalibrateClient`, model `claude-3-5-haiku-latest`). It sends `calibrate_samples` (default 30) probes
split across the four classes (`calibrateProbe`: a repeated function, a prose sentence, a JSON object,
and `東京`). The fit is `sum(codepoints) / sum(input_tokens)` per class. It then restates
`plugins.archive.min_tokens` so the same character floor (current min times the previous JSON rate)
still trips under the fitted JSON rate, and prints both tables. It does not write the config file.

**Enable / disable.** The estimator is always on; rates are `[estimator]`. Calibration runs only when
`ANTHROPIC_API_KEY` is set. Unset, empty, or any failed count prints `skipped` and leaves the defaults.

**Test.** `./gradlew :rtok:linuxX64Test --tests rtok.TokensTest --tests rtok.cli.CalibrateClientTest`
(macOS: `macosArm64Test`). TokensTest fits a known chars-per-token and checks the restated
`min_tokens`. CalibrateClientTest uses an in-process client, not the network.

**Limitations.** One provider (Anthropic messages). A key that cannot call `count_tokens` skips
instead of guessing. The printed `min_tokens` is a character-floor restatement, not a new measurement
of which tool results are worth archiving. Paste the snippet into `config.toml` to apply it.
