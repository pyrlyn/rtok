# rtok

> Английский оригинал: [README.md](../../README.md). Українська: [docs/uk/README.md](../uk/README.md).

CLI для уменьшения числа токенов у ИИ-агентов, на Kotlin Multiplatform / Kotlin/Native.

rtok стоит между агентами и их инструментами: ставит хуки хоста, может работать как MCP-сервер
и как прокси к API моделей, чтобы промпты и результаты инструментов занимали меньше токенов.
Есть TUI (`rtok tui`) и веб-интерфейс (`rtok web`, `rtok dashboard`); см. [docs/web.md](../web.md).

## Быстрый старт

Установите [mise](https://mise.jdx.dev) и из корня репозитория:

```bash
mise install                                              # версии в mise.toml: JDK, Kotlin, Gradle, Python, Rust, cmake, ninja, tree-sitter CLI, CUE
mise exec -- ./gradlew macosArm64Test                     # сборка и тесты (macOS arm64)
mise exec -- ./gradlew :rtok:linkReleaseExecutableMacosArm64
# -> rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe
```

В повседневной работе лучше mise-задачи: `mise run test-smart` и `mise run build-smart`
(они сами выбирают полный или затронутый прогон Gradle). `mise run test` — полный набор
тестов хоста. Другие цели: `-Prtok.allTargets=true`. Подробности toolchain:
[toolchain.md](toolchain.md) (английский оригинал: [toolchain.md](../../toolchain.md)).

## CI описан на CUE

CI в GitHub Actions написан на [CUE](https://cuelang.org), а не на YAML: исходник типизирован и
проверяется официальной схемой GitHub Actions (`cue.dev/x/githubactions`), а раннеры, таймауты и
закреплённые по SHA actions названы один раз и переиспользуются, так что опечатка или неверный тип
падают до запуска.

- Исходник: `ci/cue/` (`ci.cue` — workflow, `actions.cue` — закреплённые actions,
  `cue.mod/module.cue` — модуль). CLI CUE закреплён в `mise.toml`.
- Результат: `.github/workflows/ci.yml`. Он генерируется; вручную его не редактируют.
- После правки CUE: `mise run ci:gen` (запускает `cue vet` и `cue export . -e workflows.ci --out yaml`
  в `ci/cue`; см. `scripts/ci/cue-ci.sh`). Коммитьте оба файла.
- Job `check_yaml_consistency` запускает `mise run ci:check` и падает, если `ci.yml` не совпадает с
  исходником на CUE.

Подробнее: [toolchain.md](toolchain.md#ci).

## Документация

Все страницы, по группам, перечислены в [docs/README.md](../README.md). Основные:

- [Конфигурация](../config.md) и [корень проекта](../config-root.md)
- [Хуки](../hooks.md) и [установка в хосты (`rtok agents`)](../agents.md)
- [Среда плагинов](../plugin-runtime.md) и [WASM-плагины](../wasm-plugins.md)
- [Тесты](../testing.md) и [скорость сборки](../build-speed.md)
- [Отладка через OpenTelemetry (`RTOK_TRACE`)](../tracing.md)
