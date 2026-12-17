# ООП-реализация на Java (КТ3)

Бизнес-процесс: «Проведение VR-тренировки сотрудника с оценкой результата».
Та же задача, что в процедурной версии КТ2 (Python 3.14, каталог `src/` репозитория):
те же операции, оба алгоритма, тот же входной JSON и тот же вывод.

## Версия и инструменты

- **JDK 21** (LTS), проверено на OpenJDK 21.0.12 (Microsoft Build). Используются `record`
  и сопоставление с образцом в `instanceof`, поэтому нужна Java 16+, рекомендуется 21.
- Сборка — **javac**, без Maven и Gradle; сторонних библиотек нет (JSON разбирается своим классом `JsonParser`).
- Перед запуском проверьте, что `java -version` и `javac -version` показывают 21 и выше:
  на Windows в `PATH` иногда первой стоит Java 8 — тогда вызывайте `java` из папки JDK 21.

## Сборка и запуск

Все команды — из каталога `src/java`.

PowerShell (Windows):

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse -Filter *.java src).FullName
java -cp out ru.mirea.vrtraining.App data/sample_input.json
```

bash (Linux, macOS, Git Bash):

```bash
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out ru.mirea.vrtraining.App data/sample_input.json
```

Программа печатает в UTF-8. Если в консоли Windows видны «кракозябры», сначала выполните `chcp 65001`.

Команды (те же, что в КТ2):

```
java -cp out ru.mirea.vrtraining.App data/sample_input.json                 # демонстрация всех операций
java -cp out ru.mirea.vrtraining.App data/sample_input.json score           # оценки попыток
java -cp out ru.mirea.vrtraining.App data/sample_input.json rating          # рейтинг по сценариям
java -cp out ru.mirea.vrtraining.App data/sample_input.json protocol 3      # протокол попытки 3
java -cp out ru.mirea.vrtraining.App data/sample_input.json history 3       # история сотрудника 3
java -cp out ru.mirea.vrtraining.App data/sample_input.json assign 4 1 1 2026-12-05
```

`demo` сохраняет `output/protocols_for_hr.json`, `assign` — `output/data_after_assign.json`
(папка `output` создаётся в текущем каталоге).

Коды возврата: 0 — успех, 1 — неверная команда, 2 — ошибки во входных данных,
3 — объект не найден или назначение невозможно (`protocol 99`, `history 99`, ошибки `assign`), 4 — ошибка записи.

## Входные данные

`data/sample_input.json` — копия файла `src/data/sample_input.json` процедурной версии: таблицы логической
модели КТ2 (`departments`, `positions`, `employees`, `instructors`, `scenarios`, `criteria`,
`assignments`, `attempts`, `attempt_errors`).

При загрузке проверяются: наличие всех таблиц, обязательные поля и их типы, уникальность `id`,
внешние ключи, диапазоны значений (`id > 0`, `penalty ≥ 0`, `0 ≤ pass_score ≤ 100`, `time_limit_sec > 0`,
`max_attempts > 0`, `duration_sec ≥ 0`), принадлежность критерия ошибки сценарию попытки, номер и лимит попыток,
отсутствие попыток после зачтённой. Все найденные проблемы печатаются списком, код возврата 2:

```
Ошибки во входных данных:
  employees[6]: повтор id 1
```

## Ожидаемый вывод

`java -cp out ru.mirea.vrtraining.App data/sample_input.json score`:

```
Оценки попыток:
  попытка 1:  90 б., зачтено
  попытка 2:  90 б., зачтено
  попытка 3:  14 б., не зачтено (критическая ошибка)
  попытка 4:  90 б., зачтено
  попытка 5:  58 б., не зачтено
```

`... rating`:

```
Рейтинг по сценарию «Работа на высоте»:
  1. Иванов Иван Иванович        90 б.    840 с  (попытка 1, зачтено)
  2. Смирнова Елена Павловна     58 б.    930 с  (попытка 1, не зачтено)

Рейтинг по сценарию «Электробезопасность (до 1000 В)»:
  1. Петров Пётр Петрович        90 б.   1100 с  (попытка 1, зачтено)
  2. Сидорова Анна Олеговна      90 б.   1150 с  (попытка 2, зачтено)
```

## Сверка с процедурной версией

Из корня репозитория (нужны Python 3.10+ и собранная Java-версия):

```bash
python src/vr_training.py src/data/sample_input.json rating > py.txt
java -cp src/java/out ru.mirea.vrtraining.App src/java/data/sample_input.json rating > java.txt
diff py.txt java.txt        # PowerShell: Compare-Object (gc py.txt) (gc java.txt)
```

Вывод совпадает для всех команд (`demo` отличается только заголовком и путём к файлу выгрузки),
`protocols_for_hr.json` — для всех полей, кроме времени создания `created_at`. Время берётся из `Clock`,
переданного в `ProtocolService`; в тестах используется фиксированное время, и выгрузка воспроизводима.

## Тесты

Из каталога `src/java`:

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse -Filter *.java src, test).FullName
java -cp out ru.mirea.vrtraining.AppTest
```

Из другого каталога укажите путь к данным: `java -Dvr.data=src/java/data/sample_input.json -cp src/java/out ru.mirea.vrtraining.AppTest`.

14 проверок без сторонних библиотек: оценки примера, устойчивость сортировки, рейтинг (в том числе выбор
зачтённой попытки при равных балле и времени), ошибки назначения, критическая ошибка, вывод команд `score`
и `history` для неизвестного сотрудника, проверка входных данных (поля, типы, повтор `id`, диапазоны, таблицы,
критерий чужого сценария), инварианты модели, воспроизводимость выгрузки. Ожидаемый итог:
`Всего: 14, провалено: 0`.

## Структура

```
src/ru/mirea/vrtraining/
  App.java                 консольный интерфейс
  model/                   сущности логической модели КТ2 (Person, Employee, Instructor, Department,
                           Position, Scenario, Criterion, RegularCriterion, CriticalCriterion,
                           Assignment, Attempt, AttemptError, Protocol)
  scoring/                 алгоритм 1: ScoringRule, CriteriaPenaltyRule, TimeLimitRule, ScoreCalculator, ...
  util/MergeSorter.java    алгоритм 2: сортировка слиянием
  service/                 TrainingRegistry, RatingService, ProtocolService
  format/                  ProtocolFormatter, TextProtocolFormatter, JsonProtocolFormatter
  io/                      JsonParser, JsonWriter, JsonDataStore
test/ru/mirea/vrtraining/AppTest.java
```
