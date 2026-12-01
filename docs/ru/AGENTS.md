# Правила для агентов в rtok

> Английский оригинал: [AGENTS.md](../../AGENTS.md). Українська: [docs/uk/AGENTS.md](../uk/AGENTS.md).

## Окружение
- Устанавливайте зафиксированный toolchain командой `mise install` (версии в `mise.toml`).
  Подробности: [toolchain.md](toolchain.md).
- Собирайте и тестируйте через mise: `mise run <task>` или `mise exec -- <команда>`. Не
  ставьте JDK, Kotlin, Gradle, Python и остальные инструменты вручную или через Homebrew.

## Сборка и тесты: умные задачи
- По умолчанию: `mise run test-smart` (тесты) и `mise run build-smart` (сборка). Скрипт
  `scripts/smart.py` сам выбирает режим и печатает решение и причину.
- Он запускает **FULL** (`./gradlew macosArm64Test cliTest e2eTest` / `assemble`), если выполняется
  любое из условий:
  - изменилась общая конфигурация сборки: `settings.gradle.kts`, корневой `build.gradle.kts`,
    `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/`, `build-logic/`,
    `buildSrc/`, `mise.toml`, `scripts/smart.py`;
  - изменилось много модулей: больше `SMART_MAX_MODULES` (по умолчанию 3) или больше
    `SMART_MAX_SHARE` процентов всех модулей (по умолчанию 40);
  - не удаётся определить базу diff.
- Иначе запускается **AFFECTED**: изменённые модули и все, кто от них зависит.
- База diff: `--base <ref>`, иначе `$SMART_BASE`, иначе `git merge-base HEAD origin/main`;
  незакоммиченные и неотслеживаемые файлы тоже учитываются. `mise run test-affected` /
  `build-affected` принудительно запускают затронутый прогон.
- **Перед релизом или мержем всегда делайте полный прогон**: `mise run test`
  (и `mise run release` для релизного бинарника).

## Тесты
- В пакетах и библиотеках только тесты самого пакета. Тесты, которые проверяют приложение
  (rtok) через пакет, живут в приложении рядом с остальными его тестами. Это касается всей
  кодовой базы, включая snapshot-тесты.
- Snapshot-тесты используют `pyrlyn.snapshot:snapshot` (`../../packages/pyrlyn-snapshot`); см.
  docs/testing.md, раздел «Snapshot tests».

## Нативный C
- Держите [docs/c-code.md](../c-code.md) актуальным: обновляйте его, когда добавляете или
  удаляете собственный C-код или C-библиотеку.

## Правила уровнем выше
- Если выше по дереву есть `AGENTS.md` или `CLAUDE.md`, следуйте и ему; при конфликте
  спросите автора.

## Git
- Коммитьте локально небольшими зелёными шагами. Не пушьте в `main` и никогда не делайте
  force-push; каждое изменение заканчивается PR.
