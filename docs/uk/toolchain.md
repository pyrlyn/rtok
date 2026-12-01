# Toolchain (mise)

> Англійський оригінал: [toolchain.md](../../toolchain.md). Русский: [docs/ru/toolchain.md](../ru/toolchain.md).

Усі інструменти, які потрібні rtok і які вміє ставити [mise](https://mise.jdx.dev),
зафіксовані в локальному `mise.toml`. Kotlin-бібліотеки та klib (Ktor, ktoml, Room KMP, Chasm,
Kotest, ...) залишаються в Gradle і приходять із Maven Central. Система збірки — Gradle.

| Пакет | Де | Джерело | Навіщо тут |
|---|---|---|---|
| IBM Plex Mono 2.5.0 (Regular, SemiBold; SIL OFL 1.1) | локально (`rtok-web-compose/src/wasmJsMain/resources/fonts`) | https://github.com/IBM/plex | Шрифт вебнабору Pyrlyn UI kit |
| `pyrlyn.kit:semver`, `toml`, `toml-aot`, `yaml-aot`, `db`, `db-room`, `db-sqldelight` | локально (included build, `KOTLIN_KIT_DIR` або `packages/pyrlyn-kit` вище checkout) | https://github.com/pyrlyn/packages (`pyrlyn-kit/`) | Порівняння версій, читання й редагування TOML і YAML, драйвер сховища SQLite і адаптер SQLDelight, спільні з ketch і backend |
| `pyrlyn.taskboard:core`, `files` | локально (included build, `KOTLIN_TASKBOARD_DIR` або `packages/pyrlyn-taskboard` вище checkout) | https://github.com/pyrlyn/packages (`pyrlyn-taskboard/`) | Рушій дошки задач і файлове сховище за `rtok task`: ревізії, оренди, пакети й розкладка за папками колонок |
| SQLDelight 2.4.1 | плагін Gradle, діалект SQLite 3.38 і runtime через `db-sqldelight` | https://github.com/sqldelight/sqldelight | Генерує й перевіряє типізовані запити до нотаток і файлів; використовує вже наявне з'єднання SQLite |

## Увімкнення
```sh
mise install          # ставить усі інструменти, зафіксовані в mise.toml
mise exec -- ./gradlew build
# або, якщо mise вже активовано в оболонці: ./gradlew build
mise run test-smart   # щоденні тести; `mise run test` — повний набір тестів хоста
```

| Інструмент | Навіщо |
|---|---|
| java (Temurin LTS) | запускає Gradle і демон Kotlin |
| kotlin | CLI `kotlin` для `release.main.kts` (workflow релізу); та сама версія, що в плагіна Gradle |
| gradle | збігається з `gradle/wrapper/gradle-wrapper.properties` (точка входу, як і раніше, wrapper) |
| python | `scripts/smart.py`, `coverage.py`, `size_check.py` і `mise run test-scripts` |
| rust | збирає Rust wasm-демо, яким користуються тести WASM-плагінів |
| cmake, ninja | нативні збірки C (граматики tree-sitter, zstd) |
| tree-sitter | CLI, щоб наново згенерувати `parser.c` граматики, коли це потрібно |
| cue | CLI CUE: генерує `.github/workflows/ci.yml` з `ci/cue/` (`mise run ci:gen`) |

Не в mise: у zstd немає пакета mise; його джерела на C збирає Gradle cinterop.
mold і rust-lld до цього toolchain не входять.

## CI

`.github/workflows/ci.yml` генерується з пакета CUE в `ci/cue/` командою `mise run ci:gen`
(`cue vet`, потім `cue export`; YAML вручну не редагують). Пакет перевіряє workflow
офіційною схемою `cue.dev/x/githubactions`; actions закріплено за SHA комітів у
`ci/cue/actions.cue`. Кожен job ставить зафіксовані інструменти через `jdx/mise-action`
(`mise install`) і запускає всі команди через mise (задачі `mise run ci:*` або `mise exec -- ...`). Сам Gradle береться з
wrapper в оточенні mise; `gradle/actions/setup-gradle` не використовується.

Порядок job:

1. `check_yaml_consistency` (`mise run ci:check`: перевірка CUE, перегенерація, падіння при diff), потім `check_release_yaml_consistency` (Linux).
2. `linux` (`ubuntu-latest`): готує toolchain Kotlin/Native, потім
   `linuxX64Test cliTest e2eTest` з `-Prtok.allTargets=true`. Цей job — платформений шлюз.
3. `macos` (`macos-15`) і `windows` (`windows-latest`) стартують лише після зеленого `linux`
   і йдуть паралельно. macOS запускає `macosArm64Test cliTest e2eTest` (це також lint-job).
   Windows запускає `mise run test-scripts` (`python3 -m unittest discover -s scripts`).
   У продукту ще немає цілі `mingwX64`, тому набір Kotlin/Native на Windows не запускається.
4. `pipeline / gate` успішний, лише якщо `linux`, `macos` і `windows` усі успішні.

Релізний workflow не змінювався і як і раніше запускається вручну.

## Оновлення
Підніміть версію в `mise.toml`; для Gradle додатково виконайте
`./gradlew wrapper --gradle-version <v>`. Глобальний `~/.config/mise/config.toml` не чіпають.

## Вимкнення
Без mise поставте ті самі інструменти вручну; Gradle підхопить `JAVA_HOME`.

## Покриття (`mise run coverage`, лише для розробки)
`mise run coverage` запускає `scripts/coverage.py --c`. Продукт він не змінює: прапорці, які
він вмикає (`-Prtok.coverage=true`, `RTOK_TS_COVERAGE=1`), вимкнені в звичайній, тестовій і
релізній збірці.

- **Kotlin**: у Kotlin/Native 2.4 немає інструментування покриття (старі прапорці `-Xcoverage`
  прибрано), тому Kover 0.9.11 вимірює JVM-ціль, яку додає лише `-Prtok.coverage=true`,
  і лише для модулів, у яких усі джерела common (`jvmCoverable` у кореневому
  `build.gradle.kts`). Модулі лише для Native (`rtok`, `rtok-sys`, `rtok-store`, …) в звіті
  як n/a.
- **C**: runtime tree-sitter (`lib.c`) збирається з `-fprofile-instr-generate -fcoverage-mapping`,
  тестовий бінарник `:treesitter-native` лінкується з profile runtime clang, звіт будує
  `llvm-cov` (Xcode).
- Результат: таблиця за модулями й підсумки в терміналі; HTML у `build/reports/coverage/jvm-html/`
  і `build/reports/coverage/c-html/`. Без `--c` (`python3 scripts/coverage.py`) працює лише
  Kover.

Приклад (2026-10-26):
```
module               lines  covered  line %
humantime               33       30   90.9%
toml-ktoml              72       63   87.5%
wasm-chasm              36       22   61.1%
rtok-plugin-sdk        243       54   22.2%
TOTAL (Kotlin/JVM)     530      176   33.2%
tree-sitter C         9288     5311   57.2%
```

## Змінені прогони: чому scripts/smart.py, а не Dropbox affectedmoduledetector
Перевірено 2026-10-26 на 0.6.2 (остання): репозиторій архівовано 2026-06-16; серед відкритих
issues — підтримка Gradle 9.2 і KMP; на нашій збірці Gradle 9.8.2 задача `runAffectedUnitTests`
скидає configuration cache («incompatible task») і підключає лише Android-імена тестових
задач (`testDebugUnitTest`), тому для `macosArm64Test` нічого не запустила.
`scripts/smart.py` залишається.

## Релізні збірки: повна і швидка

| Команда | Gradle | Що збирає |
|---|---|---|
| `mise run release` | `./gradlew :rtok:linkReleaseExecutableMacosArm64` | За замовчуванням, для постачання: міжмодульна оптимізація (LTO), без релізного кешу. ~105 с лінкування, 18.0 МБ. |
| `mise run release-fast` | те саме + `-Prtok.release.fast=true` | Лише для розробки і CI, не для постачання: лінкує кешовані `.a` бібліотек (експериментальний `enableReleaseBinaryCache` K/N). ~15 с теплого лінкування, 21.8 МБ, CPU-важкі команди на 8–14% повільніші. |

Прапорець читається в одному місці, у кореневому `build.gradle.kts` (`releaseFast`); `gradle.properties`
фіксує `rtok.release.fast=false`, тому релізний кеш за замовчуванням ніколи не ввімкнений.
Будь-який із бінарників перевіряйте наскрізним прогоном
`./gradlew :rtok-e2e:e2eTest -Prtok.e2e.bin=<path-to-rtok.kexe>`. Подробиці:
docs/experiments/binary-split.md.
