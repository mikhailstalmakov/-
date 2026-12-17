"""Тесты процедурной реализации (тоже без классов: функции и assert).
Запуск из src/:  python test_vr_training.py
"""
import contextlib
import io
import os
import sys

import vr_training as vt

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "sample_input.json")


def crit(cid, penalty, critical=False):
    return {"id": cid, "name": f"критерий {cid}", "penalty": penalty, "is_critical": critical}


def test_no_errors():
    r = vt.calculate_score([crit(1, 10)], [], 100, 600, 70)
    assert r["score"] == 100 and r["passed"]


def test_repeated_errors_and_time():
    errors = [{"criterion_id": 1, "count": 2}]
    r = vt.calculate_score([crit(1, 15)], errors, 661, 600, 50)   # 2 начатые минуты сверх лимита
    assert r["score"] == 100 - 30 - 4, r


def test_critical_error_fails_even_with_high_score():
    errors = [{"criterion_id": 1, "count": 1}]
    r = vt.calculate_score([crit(1, 5, critical=True)], errors, 10, 600, 70)
    assert r["score"] == 95 and not r["passed"], r


def test_score_not_negative():
    errors = [{"criterion_id": 1, "count": 5}]
    r = vt.calculate_score([crit(1, 50)], errors, 10, 600, 70)
    assert r["score"] == 0, r


def test_merge_sort_is_stable():
    items = [("b", 2), ("a", 1), ("c", 2), ("d", 0)]
    assert vt.merge_sort(items, lambda x: x[1]) == [("d", 0), ("a", 1), ("b", 2), ("c", 2)]


def test_merge_sort_empty_and_single():
    assert vt.merge_sort([], lambda x: x) == []
    assert vt.merge_sort([5], lambda x: x) == [5]


def test_sample_data_is_consistent():
    assert vt.validate_data(vt.load_data(DATA)) == []


def test_scores_match_report_table():
    data = vt.load_data(DATA)
    expected = {1: (90, True), 2: (90, True), 3: (14, False), 4: (90, True), 5: (58, False)}
    for attempt_id, want in expected.items():
        r = vt.evaluate_attempt(data, attempt_id)
        assert (r["score"], r["passed"]) == want, (attempt_id, r)


def test_rating_order():
    rating = vt.build_rating(vt.load_data(DATA), 2)
    assert [r["employee"] for r in rating] == ["Петров Пётр Петрович", "Сидорова Анна Олеговна"]


def test_assign_rejects_duplicate_open_assignment():
    data = vt.load_data(DATA)
    _, error = vt.assign_module(data, 5, 1, 1, "2026-12-05")
    assert error is not None
    assignment, error = vt.assign_module(data, 4, 1, 1, "2026-12-05")
    assert error is None and assignment["id"] == 5


def test_rating_prefers_passed_attempt():
    """Ревью №1: при равных балле и времени в рейтинг идёт зачтённая попытка."""
    data = vt.load_data(DATA)
    data["criteria"].append({"id": 8, "scenario_id": 1, "name": "Тест: критический", "penalty": 10, "is_critical": True})
    data["attempts"][0]["attempt_no"] = 2
    data["attempts"].insert(0, {"id": 6, "assignment_id": 1, "attempt_no": 1, "started_at": "2026-11-10T09:00",
                                "duration_sec": 840, "admitted": True})
    data["attempt_errors"].append({"attempt_id": 6, "criterion_id": 8, "count": 1})
    first = vt.build_rating(data, 1)[0]
    assert first["attempt_no"] == 2 and first["passed"], first


def run_main(*args):
    buf = io.StringIO()
    with contextlib.redirect_stdout(buf):
        rc = vt.main(["vr_training.py", *args])
    return rc, buf.getvalue()


def test_missing_file_reported_without_traceback():
    rc, out = run_main("нет_такого_файла.json", "score")
    assert rc == 2 and out.strip() == "Не удалось прочитать данные: файл не найден: нет_такого_файла.json", (rc, out)


def test_history_without_attempts():
    rc, out = run_main(DATA, "history", "4")
    assert rc == 0 and out == "  попыток нет\n", (rc, out)


def run_all():
    tests = [(name, f) for name, f in sorted(globals().items()) if name.startswith("test_") and callable(f)]
    failed = 0
    for name, f in tests:
        try:
            f()
            print(f"OK    {name}")
        except AssertionError as exc:
            failed += 1
            print(f"FAIL  {name}: {exc}")
    print(f"\nВсего: {len(tests)}, провалено: {failed}")
    return 1 if failed else 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(run_all())
