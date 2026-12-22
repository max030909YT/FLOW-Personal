# FLOW Personal — локальные навыки

Проверено 21 декабря 2026 года. Все пути ниже указаны относительно рабочей папки `new-chat`. Навыки находятся в `.agents/skills`, глобальная установка не выполнялась. В архиве исходников эта же папка расположена в корне проекта FLOW Personal.

## Установлено через Vercel Agent Skills CLI

Для каждого нового стороннего навыка использовалась команда `npx skills add <репозиторий> -a codex --skill <имя> -y --copy` в локальную папку. Ниже ссылки на зафиксированные версии исходных файлов. Дата в последнем столбце относится к последнему обновлению репозитория, а не обязательно к конкретному файлу.

| Навык | Источник | Назначение | Путь установки | Обновление репозитория |
|---|---|---|---|---|
| android-architecture-clean | [GitHub](https://github.com/krutikJain/android-agent-skills/blob/c5bf6731b8441019418784484cca1578413e6ad3/skills/android-architecture-clean/SKILL.md) | Границы слоёв и Android-архитектура | `.agents/skills/android-architecture-clean/` | 25.03.2026 |
| android-kotlin-core | [GitHub](https://github.com/krutikJain/android-agent-skills/blob/c5bf6731b8441019418784484cca1578413e6ad3/skills/android-kotlin-core/SKILL.md) | Kotlin, типы и идиомы | `.agents/skills/android-kotlin-core/` | 25.03.2026 |
| android-compose-foundations | [GitHub](https://github.com/krutikJain/android-agent-skills/blob/c5bf6731b8441019418784484cca1578413e6ad3/skills/android-compose-foundations/SKILL.md) | Jetpack Compose, компоновка и темы | `.agents/skills/android-compose-foundations/` | 25.03.2026 |
| android-compose-performance | [GitHub](https://github.com/krutikJain/android-agent-skills/blob/c5bf6731b8441019418784484cca1578413e6ad3/skills/android-compose-performance/SKILL.md) | Производительность Compose и профилирование | `.agents/skills/android-compose-performance/` | 25.03.2026 |
| shader-programming | [GitHub](https://github.com/gamedev-skills/awesome-gamedev-agent-skills/blob/2edd54a2af7234030770e862b155057df79988be/skills/disciplines/shader-programming/SKILL.md) | Математика GPU-эффектов, GLSL и HLSL | `.agents/skills/shader-programming/` | 20.12.2026 |
| motion-designer | [GitHub](https://github.com/dylantarre/animation-principles/blob/83597134ba8ff59838270f94d7ac7282ffa3b54d/skills/03-by-role-persona/motion-designer/SKILL.md) | Принципы движения и деформации | `.agents/skills/motion-designer/` | 30.12.2025 |
| android-emulator-qa | [OpenAI](https://github.com/openai/plugins/blob/84267b5457bcc380c35113b68caf6599099c31b5/plugins/test-android-apps/skills/android-emulator-qa/SKILL.md) | Проверка экранов и сценариев на эмуляторе | `.agents/skills/android-emulator-qa/` | 21.12.2026 |

GLSL-навык переносим между движками и не описывает Android AGSL полностью. Для AGSL, оптики и работы с фоном добавлены проектные инструкции ниже. Проверка актуальности основана на содержимом файлов и состоянии репозиториев на дату проверки. Дата обновления сама по себе не подтверждает качество.

## Создано для проекта

| Навык | Источник | Назначение | Путь установки |
|---|---|---|---|
| liquid-glass-engineering | Авторский | Совместная реализация стекла в FLOW Personal | `.agents/skills/liquid-glass-engineering/` |
| optical-physics | Авторский | Преломление, Fresnel, GGX и тонкая плёнка | `.agents/skills/optical-physics/` |
| fluid-geometry | Авторский | Контур, радиусы и нормали капли | `.agents/skills/fluid-geometry/` |
| spring-physics | Авторский | Пружины, затухание, волны и столкновения | `.agents/skills/spring-physics/` |
| backdrop-rendering | Авторский | Запись и выборка фона в Compose | `.agents/skills/backdrop-rendering/` |

## Уже находились в проекте

Эти навыки сохранены. Повторно они не устанавливались.

| Навык | Источник | Назначение | Путь установки | Обновление репозитория |
|---|---|---|---|---|
| apple-design | [GitHub](https://github.com/dickwu/apple-design-skill/blob/eb3fb3a0dccdd957c53a48a28c258cd9163d942b/SKILL.md) | Дизайн интерфейса в стиле Apple | `.agents/skills/apple-design/` | 15.12.2026 |
| apple-liquid-glass-for-all | [GitHub](https://github.com/Mori-17/apple-liquid-glass-for-all/blob/a3bdd5bc6e165a40e8bc602e79002e85825ab93d/skills/apple-liquid-glass-for-all/SKILL.md) | Принципы стеклянных поверхностей | `.agents/skills/apple-liquid-glass-for-all/` | 27.07.2026 |
| mex-statechart | [GitHub](https://github.com/mex-memory/mex/blob/774cb9189cd89d7aae841df404597de5268cfd87/skills/mex-statechart/SKILL.md) | Диаграммы состояний | `.agents/skills/mex-statechart/` | 21.12.2026 |

## Проверка и выбор

- `npx skills list` показал 15 локальных навыков. Для всех проверены наличие `SKILL.md`, YAML, совпадение имени с папкой и длина описания по [спецификации Agent Skills](https://agentskills.io/specification). Codex поддерживает этот формат и локальную папку [по документации](https://learn.chatgpt.com/docs/build-skills).
- В четырёх навыках Android дополнительные поля `metadata` содержали массивы и объекты. Они сохранены в виде строк JSON для соответствия формату. Исходные и локальные хеши записаны в `skills-local-changes.json`, локальные хеши обновлены в `skills-lock.json`. При переустановке из GitHub может вернуться исходная форма метаданных.
- Из просмотренных вариантов `aldefy/compose-skill` содержит указание о переносе в другой плагин, а путь найденного `fengjiehzi/skills` оказался недоступен. Общий `android-development` частично повторял выбранные навыки. Новые общие навыки UI-дизайна не добавлялись, поскольку в проекте уже есть рекомендации по дизайну.
- Содержимое навыков прочитано и сопоставлено с задачами проекта. Каталог [skills.sh](https://skills.sh/) использован для поиска, первичные файлы и даты сверены с GitHub.
