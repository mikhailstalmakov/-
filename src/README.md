# Процедурная реализация (КТ2)

Бизнес-процесс: «Проведение VR-тренировки сотрудника с оценкой результата».
Реализованы автоматизируемые операции процесса: назначение модуля, расчёт оценки
попытки, формирование протокола, история попыток сотрудника, рейтинг и выгрузка
протоколов для отдела кадров.

## Язык и версия

- **Python 3.14** (проверено на 3.14.7; работает на Python 3.10 и новее).
- Только стандартная библиотека (`json`, `math`, `os`, `sys`, `datetime`), сторонние пакеты не нужны.
- Стиль процедурный: только функции и стандартные структуры данных (`dict`, `list`, `tuple`), собственных классов нет.

## Сборка

Сборка не требуется — Python интерпретируемый. Проверка синтаксиса (необязательно):

```
python -m py_compile vr_training.py
```

## Запуск

Из каталога `src/` (в Windows вместо `python` можно `py`):

```
python vr_training.py data/sample_input.json                 # демонстрация всех операций
python vr_training.py data/sample_input.json score           # оценки всех попыток
python vr_training.py data/sample_input.json rating          # рейтинг по сценариям
python vr_training.py data/sample_input.json protocol 3      # протокол попытки 3
python vr_training.py data/sample_input.json history 3       # история сотрудника 3
python vr_training.py data/sample_input.json assign 4 1 1 2026-12-05   # назначить сценарий 1 сотруднику 4
```

Режим `demo` сохраняет протоколы в `output/protocols_for_hr.json`,
`assign` — обновлённые данные в `output/data_after_assign.json`.

## Входные данные

Файл `data/sample_input.json` — таблицы логической модели (см. `models/er_diagram.png`):
`departments`, `positions`, `employees`, `instructors`, `scenarios`, `criteria`,
`assignments`, `attempts`, `attempt_errors`. Фрагмент:

```json
"criteria": [
  {"id": 4, "scenario_id": 2, "name": "Не снято напряжение", "penalty": 50, "is_critical": true},
  {"id": 5, "scenario_id": 2, "name": "Не вывешен запрещающий плакат", "penalty": 10, "is_critical": false}
],
"attempts": [
  {"id": 3, "assignment_id": 3, "attempt_no": 1, "started_at": "2026-11-11T11:00", "duration_sec": 1380, "admitted": true}
],
"attempt_errors": [
  {"attempt_id": 3, "criterion_id": 4, "count": 1},
  {"attempt_id": 3, "criterion_id": 7, "count": 2}
]
```

## Пример вывода

```
ПРОТОКОЛ ПРОХОЖДЕНИЯ VR-ТРЕНИРОВКИ (попытка №1, id 3)
  Сотрудник:   Сидорова Анна Олеговна (Электромонтёр, Электромонтажный участок)
  Сценарий:    Электробезопасность (до 1000 В)
  Ошибки:
    - Не снято напряжение x1: -50 [КРИТИЧЕСКАЯ]
    - Не использованы диэлектрические перчатки x2: -30
  Превышение времени: -6
  Оценка:      14 из 100 (порог 80)
  Решение:     НЕ ЗАЧТЕНО
```

## Алгоритмы

| Функция | Назначение | Сложность |
|---|---|---|
| `calculate_score` | оценка попытки: цикл по критериям с вложенным циклом по ошибкам, ветвление по критичности и времени | O(m·k) |
| `merge_sort` / `merge` | рекурсивная сортировка слиянием для рейтинга и истории | O(n log n) |
| `index_by_id` | построение словаря id → запись | O(n) |

## Тесты

```
python test_vr_training.py
```

Тесты написаны тоже в процедурном стиле (функции и `assert`, без `unittest.TestCase`):
проверяются расчёт оценки, устойчивость сортировки слиянием, согласованность данных,
оценки примера (таблица 6 отчёта), рейтинг и запрет повторного открытого назначения.
