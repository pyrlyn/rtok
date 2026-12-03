# Token estimator (`rtok.estimate`)

**How it works.** `ceil(chars / charsPerToken)` per class (Code 3.5, Prose 4.2, Json 3.0, Cjk 1.0
from `[estimator]`); chars are Unicode code points. Not a billed count.
**Enable / disable.** Always on; rates configurable via `[estimator]`.
**Test.** `./gradlew :rtok:macosArm64Test` (TokensTest; TokenSavingsTest holds the `cmd` saving to its floor,
see [cmd.md](cmd.md)).
**Limitations.** `stats --calibrate` is a stub returning `skipped`. A real calibration through
Anthropic `count_tokens` is proposed in #324; see [token-savings.md](token-savings.md#15-stats-calibrate).
