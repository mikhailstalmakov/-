# VR-тренировки персонала: Java + PostgreSQL (КТ3–КТ4)

Бизнес-процесс: «Проведение VR-тренировки сотрудника с оценкой результата».
ООП-реализация КТ3 (те же операции и оба алгоритма, что в процедурной версии КТ2 на Python, каталог `src/`)
в КТ4 подключена к реляционной БД: данные читаются из PostgreSQL, назначения, попытки с ошибками и протоколы
сохраняются в БД и доступны после перезапуска. Режим работы с JSON-файлом КТ3 сохранён для сверки с Python.

## Версии и зависимости

| Компонент | Версия | Примечание |
|---|---|---|
| JDK | 21 (LTS), проверено на OpenJDK 21.0.12 (Microsoft Build) | нужны `record`, текстовые блоки, `switch` со стрелками — Java 17+ |
| СУБД | PostgreSQL 18.4 | схема использует только возможности PostgreSQL 12+ (`GENERATED ... AS IDENTITY`, PL/pgSQL) |
| JDBC-драйвер | `org.postgresql:postgresql:42.7.11` | единственная зависимость, только для режима `--db` |
| Сборка | `javac` из JDK, без Maven и Gradle | одна команда, см. ниже |
| Клиент БД | `psql` из поставки PostgreSQL | для создания схемы и проверочных запросов |

Проверьте, что `java -version` и `javac -version` показывают 21: на Windows в `PATH` иногда первой стоит Java 8.

Драйвер в репозиторий не кладётся (каталог `lib/` в `.gitignore`). Скачайте его в `src/java/lib/`:

```powershell
New-Item -ItemType Directory -Force lib
Invoke-WebRequest https://repo1.maven.org/maven2/org/postgresql/postgresql/42.7.11/postgresql-42.7.11.jar -OutFile lib/postgresql-42.7.11.jar
Get-FileHash lib/postgresql-42.7.11.jar      # SHA256 1981B31D3993C58702783C1CDDF10A34E48C1F413D70FF1CB6DEF0A143484647
```

bash: `mkdir -p lib && curl -fL -o lib/postgresql-42.7.11.jar https://repo1.maven.org/maven2/org/postgresql/postgresql/42.7.11/postgresql-42.7.11.jar`

## Создание базы данных

Скрипты лежат в каталоге `db/` корня репозитория:

| Файл | Назначение |
|---|---|
| `db/schema.sql` | создаёт на пустой базе 10 таблиц, ключи, ограничения, индексы и триггер; повторный запуск пересоздаёт схему |
| `db/seed.sql` | загружает демонстрационные данные (пример КТ2 и сценарий 3 без попыток); повторный запуск возвращает базу в исходное состояние |
| `db/queries.sql` | проверочные запросы: число строк, независимый расчёт оценок и рейтинга на SQL, открытые назначения, протоколы, контроль целостности |

Нужны две базы: рабочая `vr_training` и `vr_training_test` для автотестов (тесты её очищают).

**Вариант А — уже установленный сервер PostgreSQL.** Создайте пользователя со своим паролем
(пароль никуда не записывается, `psql` спросит пароль администратора):

```powershell
psql -U postgres -c "CREATE ROLE vr LOGIN PASSWORD 'придумайте-свой-пароль'"
psql -U postgres -c "CREATE DATABASE vr_training OWNER vr ENCODING 'UTF8' TEMPLATE template0"
psql -U postgres -c "CREATE DATABASE vr_training_test OWNER vr ENCODING 'UTF8' TEMPLATE template0"
```

**Вариант Б — отдельный учебный кластер (так сделано у автора).** Сервер слушает только `localhost:5433`,
вход локальный без пароля, основной сервер PostgreSQL на 5432 не затрагивается:

```powershell
$bin = "C:\Program Files\PostgreSQL\18\bin"
& "$bin\initdb.exe" -D C:\vr-pgdata -U vr --auth=trust -E UTF8 --locale=C
& "$bin\pg_ctl.exe" -D C:\vr-pgdata -o "-p 5433" -l C:\vr-pgdata\server.log start
& "$bin\createdb.exe" -h localhost -p 5433 -U vr vr_training
& "$bin\createdb.exe" -h localhost -p 5433 -U vr vr_training_test
```

Затем из корня репозитория создайте схему и загрузите данные (для варианта А укажите свой порт, обычно 5432).
Скрипты сами устанавливают `client_encoding = 'UTF8'`; чтобы русский текст результатов `psql` читался
в консоли Windows, перед запуском выполните `chcp 65001`:

```powershell
chcp 65001
psql -h localhost -p 5433 -U vr -d vr_training -v ON_ERROR_STOP=1 -f db/schema.sql
psql -h localhost -p 5433 -U vr -d vr_training -v ON_ERROR_STOP=1 -f db/seed.sql
psql -h localhost -p 5433 -U vr -d vr_training_test -v ON_ERROR_STOP=1 -f db/schema.sql
```

## Настройка подключения (без секретов в коде)

Программа берёт параметры из переменных окружения; паролей нет ни в коде, ни в репозитории.

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `VR_DB_URL` | `jdbc:postgresql://localhost:5433/vr_training` | адрес рабочей базы |
| `VR_DB_USER` | `vr` | пользователь |
| `VR_DB_PASSWORD` | пусто | пароль (для варианта Б не нужен) |
| `VR_TEST_DB_URL` | `jdbc:postgresql://localhost:5433/vr_training_test` | база автотестов, имя обязано содержать `test` |

Для варианта А задайте их только в текущем окне терминала:

```powershell
$env:VR_DB_URL = "jdbc:postgresql://localhost:5432/vr_training"
$env:VR_TEST_DB_URL = "jdbc:postgresql://localhost:5432/vr_training_test"
$env:VR_DB_PASSWORD = Read-Host "Пароль vr"     # не попадает в историю команд и в файлы
```

Те же параметры можно передать свойствами `-Dvr.db.url=... -Dvr.db.user=... -Dvr.db.password=...`.
В сообщения об ошибках пароль не попадает (`DbConfig.toString`, тест T25).

## Сборка и запуск

Все команды — из каталога `src/java`. Программа печатает в UTF-8; если в консоли Windows видны
«кракозябры», выполните `chcp 65001`.

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse -Filter *.java src, test).FullName
java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db score
```

bash (Linux, macOS — разделитель classpath `:`, в Git Bash на Windows — `;`):

```bash
javac -encoding UTF-8 -d out $(find src test -name "*.java")
java -cp "out:lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db score
```

Первый аргумент — источник данных: `--db` (PostgreSQL) или путь к JSON-файлу, например `data/sample_input.json`
(режим КТ3, драйвер не нужен: `java -cp out ru.mirea.vrtraining.App data/sample_input.json score`).

| Команда | Операция процесса | Что меняет в БД |
|---|---|---|
| `demo` (по умолчанию) | все операции по порядку | сохраняет протоколы всех попыток в `protocols` |
| `score` | 3. Рассчитать оценку (алгоритм 1) | — |
| `rating` | 4. Рейтинг по сценарию (алгоритм 2) | — |
| `protocol <id попытки>` | 5. Сформировать протокол | добавляет протокол, если его ещё нет |
| `history <id сотрудника>` | 6. История обучения | — |
| `assign <сотрудник> <сценарий> <инструктор> <ГГГГ-ММ-ДД>` | 1. Назначить VR-модуль | добавляет строку в `assignments` |
| `attempt <назначение> <ГГГГ-ММ-ДДTчч:мм> <длительность, с> [критерий=число ...] [--not-admitted]` | 2. Провести тренировку и зафиксировать ошибки | добавляет попытку и её ошибки одной транзакцией |

Коды возврата: 0 — успех, 1 — неверная команда или аргументы, 2 — нет соединения с БД или ошибки во входных данных,
3 — объект не найден или нарушено правило процесса (БД не меняется), 4 — ошибка сохранения (транзакция отменена).

### Пример: полный цикл на демонстрационных данных

После `db/seed.sql`. Сотруднику 4 (Кузнецов О. Ю.) назначается сценарий 1 «Работа на высоте»,
он проходит тренировку с одной ошибкой по критерию 2, затем печатается и сохраняется протокол.

```
> java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db assign 4 1 1 2026-12-18
Создано назначение: {'id': 5, 'employee_id': 4, 'scenario_id': 1, 'instructor_id': 1, 'planned_date': '2026-12-18'}
Обновлённые данные сохранены: БД PostgreSQL jdbc:postgresql://localhost:5433/vr_training (пользователь vr)

> java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db attempt 5 2026-12-18T10:00 870 2=1
Записана попытка №1 по назначению 5 (ошибок: 1)
  попытка 6:  85 б., зачтено
Обновлённые данные сохранены: БД PostgreSQL jdbc:postgresql://localhost:5433/vr_training (пользователь vr)

> java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db attempt 5 2026-12-18T11:00 870
Ошибка: назначение 5 закрыто: попытка №1 уже зачтена

> java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db protocol 6
ПРОТОКОЛ ПРОХОЖДЕНИЯ VR-ТРЕНИРОВКИ (попытка №1, id 6)
  Сотрудник:   Кузнецов Олег Юрьевич (Кладовщик, Склад)
  Сценарий:    Работа на высоте
  Инструктор:  Орлова Мария Сергеевна
  Начало:      2026-12-18T10:00, длительность 14 мин 30 с
  Ошибки:
    - Нарушен порядок подъёма x1: -15
  Оценка:      85 из 100 (порог 70)
  Решение:     ЗАЧТЕНО
Протокол сохранён: БД PostgreSQL jdbc:postgresql://localhost:5433/vr_training (пользователь vr)

> java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.App --db history 4
  2026-12-18T10:00  Работа на высоте                   попытка 1:  85 б. зачтено
```

`--db score` на исходных данных:

```
Оценки попыток:
  попытка 1:  90 б., зачтено
  попытка 2:  90 б., зачтено
  попытка 3:  14 б., не зачтено (критическая ошибка)
  попытка 4:  90 б., зачтено
  попытка 5:  58 б., не зачтено
```

`--db rating` (сценарий 3 — граничный случай без попыток):

```
Рейтинг по сценарию «Работа на высоте»:
  1. Иванов Иван Иванович        90 б.    840 с  (попытка 1, зачтено)
  2. Смирнова Елена Павловна     58 б.    930 с  (попытка 1, не зачтено)

Рейтинг по сценарию «Электробезопасность (до 1000 В)»:
  1. Петров Пётр Петрович        90 б.   1100 с  (попытка 1, зачтено)
  2. Сидорова Анна Олеговна      90 б.   1150 с  (попытка 2, зачтено)

Рейтинг по сценарию «Пожарная безопасность: эвакуация»:
  попыток нет
```

Проверить результат в БД (запросы Q5 и Q6 из `db/queries.sql`):

```powershell
psql -h localhost -p 5433 -U vr -d vr_training -c "SELECT * FROM assignments ORDER BY id DESC LIMIT 1"
psql -h localhost -p 5433 -U vr -d vr_training -c "SELECT * FROM attempt_errors WHERE attempt_id = 6"
psql -h localhost -p 5433 -U vr -d vr_training -c "SELECT attempt_id, score, result FROM protocols"
psql -h localhost -p 5433 -U vr -d vr_training -f ../../db/queries.sql
```

Вернуть базу в исходное состояние: `psql -h localhost -p 5433 -U vr -d vr_training -f ../../db/seed.sql`.

## Тесты

Из каталога `src/java` после сборки:

```powershell
java -cp out ru.mirea.vrtraining.AppTest                                              # 14 модульных проверок, БД не нужна
java -cp "out;lib/postgresql-42.7.11.jar" ru.mirea.vrtraining.DbIntegrationTest      # 27 интеграционных тестов с PostgreSQL
```

Ожидаемый итог: `Всего: 14, провалено: 0` и `Всего: 27, провалено: 0`.

`DbIntegrationTest` работает только с базой из `VR_TEST_DB_URL` (имя должно содержать `test`) и перед каждым
тестом восстанавливает её скриптом `../../db/seed.sql` (другой путь — `-Dvr.seed=...`), поэтому тесты
независимы и повторяемы. Сценарии T01–T27 (позитивные, негативные, граничные, интеграционные) с исходным состоянием,
ожиданием и фактическим результатом описаны в `tests/test_cases.md` корня репозитория, журналы прогонов —
в `tests/runs/`. Рабочая база `vr_training` тестами не затрагивается.

Сверка с процедурной версией (JSON-режим, из корня репозитория):

```bash
py src/vr_training.py src/data/sample_input.json rating > py.txt
java -cp src/java/out ru.mirea.vrtraining.App src/java/data/sample_input.json rating > java.txt
diff py.txt java.txt        # PowerShell: Compare-Object (gc py.txt) (gc java.txt)
```

## Структура

```
src/ru/mirea/vrtraining/
  App.java                 ввод: разбор команды, вывод результата, коды возврата
  service/                 бизнес-логика: TrainingRegistry (правила операций 1 и 2), RatingService,
                           ProtocolService, BusinessRuleException
  store/                   доступ к данным: TrainingStore, JdbcTrainingStore (PostgreSQL), JsonFileStore,
                           DbConfig (параметры из окружения), StoreException
  model/                   сущности логической модели КТ2 (Employee, Scenario, Criterion, Assignment,
                           Attempt, AttemptError, Protocol, ...)
  scoring/                 алгоритм 1: ScoringRule, CriteriaPenaltyRule, TimeLimitRule, ScoreCalculator
  util/MergeSorter.java    алгоритм 2: устойчивая сортировка слиянием
  format/                  TextProtocolFormatter, JsonProtocolFormatter
  io/                      JsonParser, JsonWriter, JsonDataStore (JSON-режим и построение модели из строк таблиц)
test/ru/mirea/vrtraining/
  AppTest.java             модульные проверки (КТ3)
  DbIntegrationTest.java   интеграционные тесты с БД (КТ4)
data/sample_input.json     пример данных КТ2 (те же строки, что в db/seed.sql, кроме сценария 3)
lib/                       JDBC-драйвер (скачивается, не хранится в Git)
```
