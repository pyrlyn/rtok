# rtok

> Английский оригинал: [README.md](../../README.md). Українська: [docs/uk/README.md](../uk/README.md).

CLI для уменьшения числа токенов у ИИ-агентов, на Kotlin Multiplatform / Kotlin/Native.

rtok стоит между агентами и их инструментами: ставит хуки хоста, может работать как MCP-сервер
и как прокси к API моделей, чтобы промпты и результаты инструментов занимали меньше токенов.
Есть TUI (`rtok tui`) и веб-интерфейс (`rtok web`, `rtok dashboard`); см. [docs/web.md](../web.md).

## Быстрый старт

Установите [mise](https://mise.jdx.dev) и из корня репозитория:

```bash
mise install                                              # версии в mise.toml: JDK, Kotlin, Gradle, Python, Rust, cmake, ninja, tree-sitter CLI
mise exec -- ./gradlew macosArm64Test                     # сборка и тесты (macOS arm64)
mise exec -- ./gradlew :rtok:linkReleaseExecutableMacosArm64
# -> rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe
```

В повседневной работе лучше mise-задачи: `mise run test-smart` и `mise run build-smart`
(они сами выбирают полный или затронутый прогон Gradle). `mise run test` — полный набор
тестов хоста. Другие цели: `-Prtok.allTargets=true`. Подробности toolchain:
[toolchain.md](toolchain.md) (английский оригинал: [toolchain.md](../../toolchain.md)).

## Эксперимент: CI на CUE

[`ci/cue/`](../../ci/cue/) — учебное описание текущего CI в GitHub Actions на CUE, поверх уже принятой схемы с mise. Это не замена боевого воркфлоу в [`.github/workflows/ci.main.kts`](../../.github/workflows/ci.main.kts).

CUE даёт типизированную схему `#Workflow` ([`cue.dev/x/githubactions`](https://cue.dev/docs/getting-started-with-github-actions-cue/)), одну таблицу ОС и целей, из которой считаются задания Linux, macOS и Windows (сначала Linux как гейт, затем macOS и Windows параллельно), и проверку `cue vet` до пуша. Входы экшенов (`with`) и выражения `${{ }}` остаются нетипизированными строками, а для CUE нужна ещё одна утилита (`cue`) рядом с mise.

YAML в [`.github/workflows/ci-cue.yml`](../../.github/workflows/ci-cue.yml) написан вручную так, чтобы совпадать с `cue export`, и запускается только по `workflow_dispatch`. Локально его не генерировали: `cue` на машине, где готовили пример, не установлен. Проверочное задание в этом воркфлоу ставит CUE через mise на раннере и сверяет экспорт. Дорогие задания по платформам не стартуют, пока не включён вход `run_qa`.

## Документация

Все страницы, по группам, перечислены в [docs/README.md](../README.md). Основные:

- [Конфигурация](../config.md) и [корень проекта](../config-root.md)
- [Хуки](../hooks.md) и [установка в хосты (`rtok agents`)](../agents.md)
- [Среда плагинов](../plugin-runtime.md) и [WASM-плагины](../wasm-plugins.md)
- [Тесты](../testing.md) и [скорость сборки](../build-speed.md)
- [Отладка через OpenTelemetry (`RTOK_TRACE`)](../tracing.md)
