# rtok

> Англійський оригінал: [README.md](../../README.md). Русский: [docs/ru/README.md](../ru/README.md).

CLI для зменшення кількості токенів у ШІ-агентів, написаний на Kotlin Multiplatform / Kotlin/Native.

rtok стоїть між агентами та їхніми інструментами: ставить хуки хоста, може працювати як MCP-сервер
і як проксі до API моделей, щоб промпти й результати інструментів займали менше токенів.
Є TUI (`rtok tui`) і веб-інтерфейс (`rtok web`, `rtok dashboard`); див. [docs/web.md](../web.md).

## Швидкий старт

Встановіть [mise](https://mise.jdx.dev) і з кореня репозиторію:

```bash
mise install                                              # версії в mise.toml: JDK, Kotlin, Gradle, Python, Rust, cmake, ninja, tree-sitter CLI
mise exec -- ./gradlew macosArm64Test                     # збірка і тести (macOS arm64)
mise exec -- ./gradlew :rtok:linkReleaseExecutableMacosArm64
# -> rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe
```

У щоденній роботі краще mise-задачі: `mise run test-smart` і `mise run build-smart`
(вони самі обирають повний або змінений прогін Gradle). `mise run test` — повний набір
тестів хоста. Інші цілі: `-Prtok.allTargets=true`. Подробиці toolchain:
[toolchain.md](toolchain.md) (англійський оригінал: [toolchain.md](../../toolchain.md)).

## Документація

Усі сторінки, за групами, перелічені в [docs/README.md](../README.md). Основні:

- [Конфігурація](../config.md) і [корінь проєкту](../config-root.md)
- [Хуки](../hooks.md) і [встановлення в хости (`rtok agents`)](../agents.md)
- [Середовище плагінів](../plugin-runtime.md) і [WASM-плагіни](../wasm-plugins.md)
- [Тести](../testing.md) і [швидкість збірки](../build-speed.md)
- [Налагодження через OpenTelemetry (`RTOK_TRACE`)](../tracing.md)
