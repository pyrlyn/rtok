# Правила для агентів у rtok

> Англійський оригінал: [AGENTS.md](../../AGENTS.md). Русский: [docs/ru/AGENTS.md](../ru/AGENTS.md).

## Середовище
- Встановлюйте зафіксований toolchain командою `mise install` (версії в `mise.toml`).
  Подробиці: [toolchain.md](toolchain.md).
- Збирайте й тестуйте через mise: `mise run <task>` або `mise exec -- <команда>`. Не
  ставте JDK, Kotlin, Gradle, Python та інші інструменти вручну чи через Homebrew.

## Збірка і тести: розумні задачі
- За замовчуванням: `mise run test-smart` (тести) і `mise run build-smart` (збірка). Скрипт
  `scripts/smart.py` сам обирає режим і друкує рішення та причину.
- Він запускає **FULL** (`./gradlew macosArm64Test cliTest e2eTest` / `assemble`), якщо виконується
  будь-яка з умов:
  - змінилася спільна конфігурація збірки: `settings.gradle.kts`, кореневий `build.gradle.kts`,
    `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/`, `build-logic/`,
    `buildSrc/`, `mise.toml`, `scripts/smart.py`;
  - змінилося багато модулів: більше `SMART_MAX_MODULES` (за замовчуванням 3) або більше
    `SMART_MAX_SHARE` відсотків усіх модулів (за замовчуванням 40);
  - не вдається визначити базу diff.
- Інакше запускається **AFFECTED**: змінені модулі та всі, хто від них залежить.
- База diff: `--base <ref>`, інакше `$SMART_BASE`, інакше `git merge-base HEAD origin/main`;
  незакомічені й невідстежувані файли теж враховуються. `mise run test-affected` /
  `build-affected` примусово запускають змінений прогін.
- **Перед релізом або мерджем завжди робіть повний прогін**: `mise run test`
  (і `mise run release` для релізного бінарника).

## Тести
- У пакетах і бібліотеках лише тести самого пакета. Тести, які перевіряють застосунок
  (rtok) через пакет, живуть у застосунку поряд з іншими його тестами. Це стосується всієї
  кодової бази, включно зі snapshot-тестами.
- Snapshot-тести використовують `pyrlyn.snapshot:snapshot` (`../../packages/pyrlyn-snapshot`);
  див. docs/testing.md, розділ «Snapshot tests».

## Нативний C
- Тримайте [docs/c-code.md](../c-code.md) актуальним: оновлюйте його, коли додаєте або
  видаляєте власний C-код чи C-бібліотеку.

## Правила рівнем вище
- Якщо вище по дереву є `AGENTS.md` або `CLAUDE.md`, дотримуйтеся й його; у разі конфлікту
  запитайте автора.

## Git
- Комітьте локально невеликими зеленими кроками. Не пуште в `main` і ніколи не робіть
  force-push; кожна зміна закінчується PR.
