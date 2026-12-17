"""Процедурная реализация бизнес-процесса
«Проведение VR-тренировки сотрудника с оценкой результата».

Учебная практика, КТ2. Стиль — процедурный: только функции и стандартные
структуры данных Python (dict, list, tuple). Собственных классов нет.

Запуск:  python vr_training.py data/sample_input.json [команда] [аргументы]
Команды: demo (по умолчанию), score, rating, protocol <id попытки>,
         history <id сотрудника>, assign <сотрудник> <сценарий> <инструктор> <дата>
"""

import json
import math
import os
import sys
from datetime import date, datetime

# Штраф за каждую начатую минуту сверх лимита времени сценария, баллов.
TIME_PENALTY_PER_MIN = 2
MAX_SCORE = 100

TABLES = (
    "departments", "positions", "employees", "instructors", "scenarios",
    "criteria", "assignments", "attempts", "attempt_errors",
)


# ---------------------------------------------------------------------------
# Загрузка и проверка данных
# ---------------------------------------------------------------------------

def load_data(path):
    """Читает JSON-файл с таблицами логической модели и возвращает dict."""
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    for name in TABLES:
        data.setdefault(name, [])
    return data


def index_by_id(rows):
    """Строит словарь id -> строка. Сложность O(n)."""
    result = {}
    for row in rows:
        result[row["id"]] = row
    return result


def validate_data(data):
    """Проверяет ссылочную целостность (внешние ключи). Возвращает список ошибок."""
    problems = []
    refs = (
        ("employees", "department_id", "departments"),
        ("employees", "position_id", "positions"),
        ("criteria", "scenario_id", "scenarios"),
        ("assignments", "employee_id", "employees"),
        ("assignments", "scenario_id", "scenarios"),
        ("assignments", "instructor_id", "instructors"),
        ("attempts", "assignment_id", "assignments"),
        ("attempt_errors", "attempt_id", "attempts"),
        ("attempt_errors", "criterion_id", "criteria"),
    )
    ids = {name: set(index_by_id(data[name])) for name in TABLES if name != "attempt_errors"}
    for table, column, target in refs:
        for row in data[table]:
            if row.get(column) not in ids[target]:
                problems.append(f"{table}: {column}={row.get(column)} не найден в {target}")
    return problems


# ---------------------------------------------------------------------------
# Операция 1. Назначение модуля обучения
# ---------------------------------------------------------------------------

def assign_module(data, employee_id, scenario_id, instructor_id, planned_date):
    """Создаёт назначение сценария сотруднику. Возвращает (назначение, ошибка)."""
    if employee_id not in index_by_id(data["employees"]):
        return None, f"сотрудник {employee_id} не найден"
    if scenario_id not in index_by_id(data["scenarios"]):
        return None, f"сценарий {scenario_id} не найден"
    if instructor_id not in index_by_id(data["instructors"]):
        return None, f"инструктор {instructor_id} не найден"
    try:
        date.fromisoformat(planned_date)
    except ValueError:
        return None, f"неверная дата {planned_date!r}, ожидается ГГГГ-ММ-ДД"
    for a in data["assignments"]:
        if a["employee_id"] == employee_id and a["scenario_id"] == scenario_id \
                and not is_assignment_closed(data, a["id"]):
            return None, "у сотрудника уже есть незавершённое назначение на этот сценарий"
    new_id = max([a["id"] for a in data["assignments"]], default=0) + 1
    assignment = {
        "id": new_id, "employee_id": employee_id, "scenario_id": scenario_id,
        "instructor_id": instructor_id, "planned_date": planned_date,
    }
    data["assignments"].append(assignment)
    return assignment, None


def attempts_of_assignment(data, assignment_id):
    """Попытки по назначению в порядке номера."""
    rows = [t for t in data["attempts"] if t["assignment_id"] == assignment_id]
    return merge_sort(rows, lambda t: t["attempt_no"])


def is_assignment_closed(data, assignment_id):
    """Назначение закрыто, если есть зачтённая попытка или исчерпан лимит попыток."""
    assignment = index_by_id(data["assignments"])[assignment_id]
    scenario = index_by_id(data["scenarios"])[assignment["scenario_id"]]
    attempts = attempts_of_assignment(data, assignment_id)
    for t in attempts:
        if evaluate_attempt(data, t["id"])["passed"]:
            return True
    return len(attempts) >= scenario["max_attempts"]


# ---------------------------------------------------------------------------
# Операция 2 / Алгоритм 1. Расчёт оценки попытки
# ---------------------------------------------------------------------------

def calculate_score(criteria, errors, duration_sec, time_limit_sec, pass_score):
    """Рассчитывает оценку попытки по критериям сценария.

    criteria — список критериев сценария (m штук),
    errors   — список зафиксированных ошибок попытки (k штук).
    Внешний цикл по критериям, вложенный — по ошибкам: O(m * k).
    Возвращает dict: score, passed, critical, time_penalty, details.
    """
    score = MAX_SCORE
    critical = False
    details = []
    for criterion in criteria:                       # внешний цикл, m итераций
        count = 0
        for error in errors:                         # вложенный цикл, k итераций
            if error["criterion_id"] == criterion["id"]:
                count += error["count"]
        if count > 0:
            penalty = criterion["penalty"] * count
            score -= penalty
            if criterion["is_critical"]:
                critical = True
            details.append((criterion["name"], count, penalty, criterion["is_critical"]))

    time_penalty = 0
    if duration_sec > time_limit_sec:
        over_min = math.ceil((duration_sec - time_limit_sec) / 60)
        time_penalty = over_min * TIME_PENALTY_PER_MIN
        score -= time_penalty

    if score < 0:
        score = 0
    passed = (score >= pass_score) and not critical
    return {
        "score": score, "passed": passed, "critical": critical,
        "time_penalty": time_penalty, "details": details,
    }


def evaluate_attempt(data, attempt_id):
    """Собирает данные попытки из таблиц и вызывает calculate_score."""
    attempt = index_by_id(data["attempts"])[attempt_id]
    assignment = index_by_id(data["assignments"])[attempt["assignment_id"]]
    scenario = index_by_id(data["scenarios"])[assignment["scenario_id"]]
    if not attempt.get("admitted", True):
        return {"score": 0, "passed": False, "critical": False,
                "time_penalty": 0, "details": [], "not_admitted": True}
    criteria = [c for c in data["criteria"] if c["scenario_id"] == scenario["id"]]
    errors = [e for e in data["attempt_errors"] if e["attempt_id"] == attempt_id]
    return calculate_score(criteria, errors, attempt["duration_sec"],
                           scenario["time_limit_sec"], scenario["pass_score"])


# ---------------------------------------------------------------------------
# Алгоритм 2. Рекурсивная сортировка слиянием (рейтинг)
# ---------------------------------------------------------------------------

def merge_sort(items, key):
    """Устойчивая сортировка слиянием по возрастанию key(x). O(n log n)."""
    if len(items) <= 1:
        return list(items)
    middle = len(items) // 2
    left = merge_sort(items[:middle], key)
    right = merge_sort(items[middle:], key)
    return merge(left, right, key)


def merge(left, right, key):
    """Слияние двух отсортированных списков за O(len(left) + len(right))."""
    result = []
    i = j = 0
    while i < len(left) and j < len(right):
        if key(left[i]) <= key(right[j]):
            result.append(left[i])
            i += 1
        else:
            result.append(right[j])
            j += 1
    result.extend(left[i:])
    result.extend(right[j:])
    return result


def build_rating(data, scenario_id):
    """Рейтинг сотрудников по лучшей попытке сценария:
    по убыванию балла, при равном балле зачтённые выше, затем по возрастанию времени."""
    assignments = index_by_id(data["assignments"])
    employees = index_by_id(data["employees"])
    best = {}                                         # employee_id -> строка рейтинга
    for attempt in data["attempts"]:                  # O(n) проход по попыткам
        a = assignments[attempt["assignment_id"]]
        if a["scenario_id"] != scenario_id:
            continue
        result = evaluate_attempt(data, attempt["id"])
        row = {
            "employee": employees[a["employee_id"]]["full_name"],
            "score": result["score"], "passed": result["passed"],
            "duration_sec": attempt["duration_sec"], "attempt_no": attempt["attempt_no"],
        }
        old = best.get(a["employee_id"])
        if old is None or rating_key(row) < rating_key(old):
            best[a["employee_id"]] = row
    return merge_sort(list(best.values()), rating_key)


def rating_key(row):
    """Ключ порядка рейтинга: больше балл, зачтённая попытка, меньше время."""
    return (-row["score"], not row["passed"], row["duration_sec"])


# ---------------------------------------------------------------------------
# Операция 3. Формирование протокола и история
# ---------------------------------------------------------------------------

def build_protocol(data, attempt_id):
    """Формирует протокол прохождения тренировки (dict)."""
    attempt = index_by_id(data["attempts"])[attempt_id]
    assignment = index_by_id(data["assignments"])[attempt["assignment_id"]]
    employee = index_by_id(data["employees"])[assignment["employee_id"]]
    scenario = index_by_id(data["scenarios"])[assignment["scenario_id"]]
    instructor = index_by_id(data["instructors"])[assignment["instructor_id"]]
    department = index_by_id(data["departments"])[employee["department_id"]]
    position = index_by_id(data["positions"])[employee["position_id"]]
    result = evaluate_attempt(data, attempt_id)
    return {
        "attempt_id": attempt_id,
        "employee": employee["full_name"],
        "department": department["name"],
        "position": position["title"],
        "scenario": scenario["title"],
        "instructor": instructor["full_name"],
        "started_at": attempt["started_at"],
        "attempt_no": attempt["attempt_no"],
        "duration_sec": attempt["duration_sec"],
        "errors": [
            {"criterion": name, "count": cnt, "penalty": pen, "critical": crit}
            for name, cnt, pen, crit in result["details"]
        ],
        "time_penalty": result["time_penalty"],
        "score": result["score"],
        "pass_score": scenario["pass_score"],
        "result": "зачтено" if result["passed"] else "не зачтено",
        "created_at": datetime.now().strftime("%Y-%m-%d %H:%M"),
    }


def format_protocol(p):
    """Текстовое представление протокола."""
    lines = [
        f"ПРОТОКОЛ ПРОХОЖДЕНИЯ VR-ТРЕНИРОВКИ (попытка №{p['attempt_no']}, id {p['attempt_id']})",
        f"  Сотрудник:   {p['employee']} ({p['position']}, {p['department']})",
        f"  Сценарий:    {p['scenario']}",
        f"  Инструктор:  {p['instructor']}",
        f"  Начало:      {p['started_at']}, длительность {p['duration_sec'] // 60} мин {p['duration_sec'] % 60} с",
    ]
    if p["errors"]:
        lines.append("  Ошибки:")
        for e in p["errors"]:
            mark = " [КРИТИЧЕСКАЯ]" if e["critical"] else ""
            lines.append(f"    - {e['criterion']} x{e['count']}: -{e['penalty']}{mark}")
    else:
        lines.append("  Ошибки:      нет")
    if p["time_penalty"]:
        lines.append(f"  Превышение времени: -{p['time_penalty']}")
    lines.append(f"  Оценка:      {p['score']} из {MAX_SCORE} (порог {p['pass_score']})")
    lines.append(f"  Решение:     {p['result'].upper()}")
    return "\n".join(lines)


def employee_history(data, employee_id):
    """История попыток сотрудника по всем назначениям в хронологическом порядке."""
    scenarios = index_by_id(data["scenarios"])
    my_assignments = {a["id"]: a for a in data["assignments"] if a["employee_id"] == employee_id}
    rows = []
    for attempt in data["attempts"]:
        a = my_assignments.get(attempt["assignment_id"])
        if a is None:
            continue
        r = evaluate_attempt(data, attempt["id"])
        rows.append({
            "started_at": attempt["started_at"],
            "scenario": scenarios[a["scenario_id"]]["title"],
            "attempt_no": attempt["attempt_no"],
            "score": r["score"], "passed": r["passed"],
        })
    return merge_sort(rows, lambda r: r["started_at"])


def export_protocols(data, out_dir):
    """Операция 4. Выгрузка протоколов в JSON для отдела кадров."""
    os.makedirs(out_dir, exist_ok=True)
    protocols = [build_protocol(data, t["id"]) for t in data["attempts"]]
    path = os.path.join(out_dir, "protocols_for_hr.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(protocols, f, ensure_ascii=False, indent=2)
    return path, len(protocols)


# ---------------------------------------------------------------------------
# Консольный интерфейс
# ---------------------------------------------------------------------------

def print_rating(data):
    for scenario in data["scenarios"]:
        print(f"\nРейтинг по сценарию «{scenario['title']}»:")
        rating = build_rating(data, scenario["id"])
        if not rating:
            print("  попыток нет")
        for place, r in enumerate(rating, start=1):
            mark = "зачтено" if r["passed"] else "не зачтено"
            print(f"  {place}. {r['employee']:<26} {r['score']:>3} б.  "
                  f"{r['duration_sec']:>5} с  (попытка {r['attempt_no']}, {mark})")


def print_scores(data):
    print("Оценки попыток:")
    for t in data["attempts"]:
        r = evaluate_attempt(data, t["id"])
        print(f"  попытка {t['id']}: {r['score']:>3} б., "
              f"{'зачтено' if r['passed'] else 'не зачтено'}"
              f"{' (критическая ошибка)' if r['critical'] else ''}")


def run_demo(data, base_dir):
    print("=== VR-тренировки: демонстрация процедурной реализации ===\n")
    print_scores(data)
    print()
    for t in data["attempts"]:
        print(format_protocol(build_protocol(data, t["id"])))
        print()
    print_rating(data)
    print("\nОткрытые назначения (нужна повторная попытка):")
    employees = index_by_id(data["employees"])
    for a in data["assignments"]:
        if not is_assignment_closed(data, a["id"]):
            print(f"  назначение {a['id']}: {employees[a['employee_id']]['full_name']}")
    path, n = export_protocols(data, os.path.join(base_dir, "output"))
    print(f"\nВыгружено протоколов для отдела кадров: {n} -> {path}")


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 1
    try:
        data = load_data(argv[1])
    except FileNotFoundError:
        print(f"Не удалось прочитать данные: файл не найден: {argv[1]}")
        return 2
    except (OSError, ValueError) as exc:          # ValueError — в том числе ошибка разбора JSON
        print(f"Не удалось прочитать данные: {argv[1]}: {exc}")
        return 2
    problems = validate_data(data)
    if problems:
        print("Ошибки во входных данных:")
        for p in problems:
            print("  " + p)
        return 2
    command = argv[2] if len(argv) > 2 else "demo"
    args = argv[3:]
    base_dir = os.path.dirname(os.path.abspath(__file__))
    if command == "demo":
        run_demo(data, base_dir)
    elif command == "score":
        print_scores(data)
    elif command == "rating":
        print_rating(data)
    elif command == "protocol" and len(args) == 1:
        attempt_id = int(args[0])
        if attempt_id not in index_by_id(data["attempts"]):
            print(f"попытка {attempt_id} не найдена")
            return 3
        print(format_protocol(build_protocol(data, attempt_id)))
    elif command == "history" and len(args) == 1:
        employee_id = int(args[0])
        if employee_id not in index_by_id(data["employees"]):
            print(f"сотрудник {employee_id} не найден")
            return 3
        history = employee_history(data, employee_id)
        if not history:
            print("  попыток нет")
        for r in history:
            print(f"  {r['started_at']}  {r['scenario']:<34} попытка {r['attempt_no']}: "
                  f"{r['score']:>3} б. {'зачтено' if r['passed'] else 'не зачтено'}")
    elif command == "assign" and len(args) == 4:
        assignment, error = assign_module(data, int(args[0]), int(args[1]), int(args[2]), args[3])
        if error:
            print("Ошибка: " + error)
            return 3
        print(f"Создано назначение: {assignment}")
        out_dir = os.path.join(base_dir, "output")
        os.makedirs(out_dir, exist_ok=True)
        out_path = os.path.join(out_dir, "data_after_assign.json")
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
        print(f"Обновлённые данные сохранены: {out_path}")
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main(sys.argv))
