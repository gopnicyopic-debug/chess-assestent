# Импорт v23 и исправления движка

- Полный исходный проект v23 импортирован в ветку `v23-assets-import` отдельными файлами.
- Основная ветка `main` не изменялась.
- Сборка закреплена на официальном Stockfish 19 (релиз `sf_19`), Android ARM64.
- Анализ в панели использует локальный нативный движок; CDN-загрузка Stockfish 16 удалена.
- Очередь анализа сериализована: прерванный запрос завершается без выдачи устаревших вариантов.
- Режимы анализа увеличены до 0,35 / 1,2 / 3 секунд; это стартовые значения для проверки на устройстве.
- Архива PGN с 30 реальными партиями в исходном проекте нет. Никакие партии или результаты тестов не выдумывались.

## Что ещё требуется проверить

- Успешность GitHub Actions сборки APK.
- Запуск нативного Stockfish 19 на реальном ARM64 устройстве.
- Корректность ELO и MultiPV на позициях с разной сложностью.
- Набор из 30 реальных PGN-партий для регрессионного тестирования.

## Startup splash

- Added `Splash.kt` and `assets/splash.html` from the supplied `splash.zip`.
- `MainActivity.onCreate` now displays the animated splash once per process launch; it closes on touch or after 3.4 seconds.
- The older `panel.html` and `vision.js` copies inside `splash.zip` were not imported because the branch already contains newer versions; replacing them would risk reverting existing scanning diagnostics and engine changes.
