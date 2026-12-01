# Toolchain (mise)

> Английский оригинал: [toolchain.md](../../toolchain.md). Українська: [docs/uk/toolchain.md](../uk/toolchain.md).

Все инструменты, которые нужны rtok и которые умеет ставить [mise](https://mise.jdx.dev),
зафиксированы в локальном `mise.toml`. Kotlin-библиотеки и klib (Ktor, ktoml, Room KMP, Chasm,
Kotest, ...) остаются в Gradle и приходят из Maven Central. Система сборки — Gradle.

| Пакет | Где | Источник | Зачем здесь |
|---|---|---|---|
| IBM Plex Mono 2.5.0 (Regular, SemiBold; SIL OFL 1.1) | локально (`rtok-web-compose/src/wasmJsMain/resources/fonts`) | https://github.com/IBM/plex | Шрифт веб-набора Pyrlyn UI kit |
| `pyrlyn.kit:semver`, `toml`, `toml-aot`, `yaml-aot`, `db`, `db-room`, `db-sqldelight` | локально (included build, `KOTLIN_KIT_DIR` или `packages/pyrlyn-kit` выше checkout) | https://github.com/pyrlyn/packages (`pyrlyn-kit/`) | Сравнение версий, чтение и правка TOML и YAML, драйвер SQLite-хранилища и адаптер SQLDelight, общие с ketch и backend |
| `pyrlyn.taskboard:core`, `files` | локально (included build, `KOTLIN_TASKBOARD_DIR` или `packages/pyrlyn-taskboard` выше checkout) | https://github.com/pyrlyn/packages (`pyrlyn-taskboard/`) | Движок доски задач и файловое хранилище за `rtok task`: ревизии, аренды, пакеты и раскладка по папкам колонок |
| SQLDelight 2.4.1 | плагин Gradle, диалект SQLite 3.38 и runtime через `db-sqldelight` | https://github.com/sqldelight/sqldelight | Генерирует и проверяет типизированные запросы к заметкам и файлам; использует уже существующее соединение SQLite |

## Включение
```sh
mise install          # ставит все инструменты, зафиксированные в mise.toml
mise exec -- ./gradlew build
# или, если mise уже активирован в оболочке: ./gradlew build
mise run test-smart   # повседневные тесты; `mise run test` — полный набор тестов хоста
```

| Инструмент | Зачем |
|---|---|
| java (Temurin LTS) | запускает Gradle и демон Kotlin |
| kotlin | CLI `kotlin` для `release.main.kts` (workflow релиза); та же версия, что у плагина Gradle |
| gradle | совпадает с `gradle/wrapper/gradle-wrapper.properties` (точка входа по-прежнему wrapper) |
| python | `scripts/smart.py`, `coverage.py`, `size_check.py` и `mise run test-scripts` |
| rust | собирает Rust wasm-демо, которым пользуются тесты WASM-плагинов |
| cmake, ninja | нативные сборки C (грамматики tree-sitter, zstd) |
| tree-sitter | CLI, чтобы заново сгенерировать `parser.c` грамматики, когда это нужно |
| cue | CLI CUE: генерирует `.github/workflows/ci.yml` из `ci/cue/` (`mise run ci:gen`) |

Не в mise: у zstd нет пакета mise; его исходники на C собирает Gradle cinterop.
mold и rust-lld в этот toolchain не входят.

## CI

`.github/workflows/ci.yml` генерируется из пакета CUE в `ci/cue/` командой `mise run ci:gen`
(`cue vet`, затем `cue export`; YAML вручную не редактируют). Пакет проверяет workflow
официальной схемой `cue.dev/x/githubactions`; actions закреплены по SHA коммитов в
`ci/cue/actions.cue`. Каждый job ставит зафиксированные инструменты через `jdx/mise-action`
(`mise install`) и запускает все команды через mise (задачи `mise run ci:*` или `mise exec -- ...`). Сам Gradle берётся из
wrapper в окружении mise; `gradle/actions/setup-gradle` не используется.

Порядок job:

1. `check_yaml_consistency` (`mise run ci:check`: проверка CUE, перегенерация, падение при diff), затем `check_release_yaml_consistency` (Linux).
2. `linux` (`ubuntu-latest`): готовит toolchain Kotlin/Native, затем
   `linuxX64Test cliTest e2eTest` с `-Prtok.allTargets=true`. Этот job — платформенный шлюз.
3. `macos` (`macos-15`) и `windows` (`windows-latest`) стартуют только после зелёного `linux`
   и идут параллельно. macOS запускает `macosArm64Test cliTest e2eTest` (это же lint-job).
   Windows запускает `mise run test-scripts` (`python3 -m unittest discover -s scripts`).
   У продукта ещё нет цели `mingwX64`, поэтому набор Kotlin/Native на Windows не запускается.
4. `pipeline / gate` успешен, только если `linux`, `macos` и `windows` все успешны.

Релизный workflow не менялся и по-прежнему запускается вручную.

## Обновление
Поднимите версию в `mise.toml`; для Gradle дополнительно выполните
`./gradlew wrapper --gradle-version <v>`. Глобальный `~/.config/mise/config.toml` не трогают.

## Отключение
Без mise поставьте те же инструменты вручную; Gradle подхватит `JAVA_HOME`.

## Покрытие (`mise run coverage`, только для разработки)
`mise run coverage` запускает `scripts/coverage.py --c`. Продукт он не меняет: флаги, которые
он включает (`-Prtok.coverage=true`, `RTOK_TS_COVERAGE=1`), выключены в обычной, тестовой и
релизной сборке.

- **Kotlin**: в Kotlin/Native 2.4 нет инструментирования покрытия (старые флаги `-Xcoverage`
  убраны), поэтому Kover 0.9.11 измеряет JVM-цель, которую добавляет только `-Prtok.coverage=true`,
  и только для модулей, у которых все исходники common (`jvmCoverable` в корневом
  `build.gradle.kts`). Модули только для Native (`rtok`, `rtok-sys`, `rtok-store`, …) в отчёте
  как n/a.
- **C**: runtime tree-sitter (`lib.c`) собирается с `-fprofile-instr-generate -fcoverage-mapping`,
  тестовый бинарник `:treesitter-native` линкуется с profile runtime clang, отчёт строит
  `llvm-cov` (Xcode).
- Результат: таблица по модулям и итоги в терминале; HTML в `build/reports/coverage/jvm-html/`
  и `build/reports/coverage/c-html/`. Без `--c` (`python3 scripts/coverage.py`) работает только
  Kover.

Пример (2026-10-26):
```
module               lines  covered  line %
humantime               33       30   90.9%
toml-ktoml              72       63   87.5%
wasm-chasm              36       22   61.1%
rtok-plugin-sdk        243       54   22.2%
TOTAL (Kotlin/JVM)     530      176   33.2%
tree-sitter C         9288     5311   57.2%
```

## Затронутые прогоны: почему scripts/smart.py, а не Dropbox affectedmoduledetector
Проверено 2026-10-26 на 0.6.2 (последняя): репозиторий архивирован 2026-06-16; среди открытых
issues — поддержка Gradle 9.2 и KMP; на нашей сборке Gradle 9.8.2 задача `runAffectedUnitTests`
сбрасывает configuration cache («incompatible task») и подключает только Android-имена тестовых
задач (`testDebugUnitTest`), поэтому для `macosArm64Test` не запустила ничего.
`scripts/smart.py` остаётся.

## Релизные сборки: полная и быстрая

| Команда | Gradle | Что собирает |
|---|---|---|
| `mise run release` | `./gradlew :rtok:linkReleaseExecutableMacosArm64` | По умолчанию, для поставки: межмодульная оптимизация (LTO), без релизного кэша. ~105 с линковки, 18.0 МБ. |
| `mise run release-fast` | то же + `-Prtok.release.fast=true` | Только для разработки и CI, не для поставки: линкует кэшированные `.a` библиотек (экспериментальный `enableReleaseBinaryCache` K/N). ~15 с тёплой линковки, 21.8 МБ, CPU-тяжёлые команды на 8–14% медленнее. |

Флаг читается в одном месте, в корневом `build.gradle.kts` (`releaseFast`); `gradle.properties`
фиксирует `rtok.release.fast=false`, поэтому релизный кэш по умолчанию никогда не включён.
Любой из бинарников проверяйте сквозным прогоном
`./gradlew :rtok-e2e:e2eTest -Prtok.e2e.bin=<path-to-rtok.kexe>`. Подробности:
docs/experiments/binary-split.md.
