-- Проверочные запросы (КТ4): состояние БД и результаты операций программы.
--   psql -h localhost -p 5433 -U vr -d vr_training -f db/queries.sql
-- Отдельный запрос можно выполнить, скопировав его в psql или DBeaver.

SET client_encoding = 'UTF8';   -- файл в UTF-8; без этого psql в консоли Windows читает его как WIN1251

-- Q1. Число записей в таблицах (после seed.sql: 3, 3, 5, 2, 3, 9, 4, 5, 7, 0)
SELECT 'departments' AS tbl, count(*) FROM departments
UNION ALL SELECT 'positions', count(*) FROM positions
UNION ALL SELECT 'employees', count(*) FROM employees
UNION ALL SELECT 'instructors', count(*) FROM instructors
UNION ALL SELECT 'scenarios', count(*) FROM scenarios
UNION ALL SELECT 'criteria', count(*) FROM criteria
UNION ALL SELECT 'assignments', count(*) FROM assignments
UNION ALL SELECT 'attempts', count(*) FROM attempts
UNION ALL SELECT 'attempt_errors', count(*) FROM attempt_errors
UNION ALL SELECT 'protocols', count(*) FROM protocols;

-- Q2. Оценка попыток средствами SQL — независимая проверка алгоритма 1:
-- 100 − Σ(штраф × количество) − 2 × (начатые минуты сверх лимита), не ниже 0;
-- зачёт: допущена, балл ≥ порога, нет критических ошибок.
-- Ожидается для примера: 1 — 90 зачтено, 2 — 90 зачтено, 3 — 14 не зачтено (критическая),
-- 4 — 90 зачтено, 5 — 58 не зачтено.
WITH penalties AS (
    SELECT e.attempt_id,
           sum(c.penalty * e.count) AS penalty,
           bool_or(c.is_critical)   AS critical
      FROM attempt_errors e JOIN criteria c ON c.id = e.criterion_id
     GROUP BY e.attempt_id
), scores AS (
    SELECT t.id AS attempt_id, t.admitted, s.pass_score,
           coalesce(p.critical, false) AS critical,
           CASE WHEN NOT t.admitted THEN 0
                ELSE greatest(0, 100 - coalesce(p.penalty, 0)
                                 - 2 * ceil(greatest(0, t.duration_sec - s.time_limit_sec) / 60.0)::int)
           END AS score
      FROM attempts t
      JOIN assignments a ON a.id = t.assignment_id
      JOIN scenarios s   ON s.id = a.scenario_id
      LEFT JOIN penalties p ON p.attempt_id = t.id
)
SELECT attempt_id, score,
       CASE WHEN admitted AND score >= pass_score AND NOT critical THEN 'зачтено' ELSE 'не зачтено' END AS result,
       critical
  FROM scores
 ORDER BY attempt_id;

-- Q3. Рейтинг по сценарию — независимая проверка алгоритма 2 (порядок):
-- лучшая попытка сотрудника; балл ↓, зачтённая выше, длительность ↑.
-- Сценарий 3 — граничный случай: строк нет.
WITH penalties AS (
    SELECT e.attempt_id, sum(c.penalty * e.count) AS penalty, bool_or(c.is_critical) AS critical
      FROM attempt_errors e JOIN criteria c ON c.id = e.criterion_id
     GROUP BY e.attempt_id
), scored AS (
    SELECT s.id AS scenario_id, s.title, emp.full_name, t.attempt_no, t.duration_sec,
           greatest(0, 100 - coalesce(p.penalty, 0)
                       - 2 * ceil(greatest(0, t.duration_sec - s.time_limit_sec) / 60.0)::int) AS score,
           t.admitted AND NOT coalesce(p.critical, false) AS no_block,
           s.pass_score
      FROM attempts t
      JOIN assignments a ON a.id = t.assignment_id
      JOIN scenarios s   ON s.id = a.scenario_id
      JOIN employees emp ON emp.id = a.employee_id
      LEFT JOIN penalties p ON p.attempt_id = t.id
), ranked AS (
    SELECT *, (no_block AND score >= pass_score) AS passed,
           row_number() OVER (PARTITION BY scenario_id, full_name
                              ORDER BY score DESC, (no_block AND score >= pass_score) DESC, duration_sec) AS best
      FROM scored
)
SELECT scenario_id, title,
       row_number() OVER (PARTITION BY scenario_id ORDER BY score DESC, passed DESC, duration_sec) AS place,
       full_name, score, duration_sec, attempt_no, passed
  FROM ranked
 WHERE best = 1
 ORDER BY scenario_id, place;

-- Q4. Открытые назначения (нет зачтённой попытки и лимит не исчерпан).
-- После seed.sql: назначение 4 (Смирнова Е. П.).
WITH penalties AS (
    SELECT e.attempt_id, sum(c.penalty * e.count) AS penalty, bool_or(c.is_critical) AS critical
      FROM attempt_errors e JOIN criteria c ON c.id = e.criterion_id
     GROUP BY e.attempt_id
), passed AS (
    SELECT t.assignment_id
      FROM attempts t
      JOIN assignments a ON a.id = t.assignment_id
      JOIN scenarios s   ON s.id = a.scenario_id
      LEFT JOIN penalties p ON p.attempt_id = t.id
     WHERE t.admitted AND NOT coalesce(p.critical, false)
       AND greatest(0, 100 - coalesce(p.penalty, 0)
                       - 2 * ceil(greatest(0, t.duration_sec - s.time_limit_sec) / 60.0)::int) >= s.pass_score
)
SELECT a.id AS assignment_id, e.full_name, s.title,
       (SELECT count(*) FROM attempts t WHERE t.assignment_id = a.id) AS attempts_used, s.max_attempts
  FROM assignments a
  JOIN employees e ON e.id = a.employee_id
  JOIN scenarios s ON s.id = a.scenario_id
 WHERE a.id NOT IN (SELECT assignment_id FROM passed)
   AND (SELECT count(*) FROM attempts t WHERE t.assignment_id = a.id) < s.max_attempts
 ORDER BY a.id;

-- Q5. Последние назначения и попытки — проверка операций assign и attempt
SELECT a.id, e.full_name, s.title, i.full_name AS instructor, a.planned_date
  FROM assignments a
  JOIN employees e   ON e.id = a.employee_id
  JOIN scenarios s   ON s.id = a.scenario_id
  JOIN instructors i ON i.id = a.instructor_id
 ORDER BY a.id DESC
 LIMIT 3;

SELECT t.id, t.assignment_id, t.attempt_no, t.started_at, t.duration_sec, t.admitted,
       coalesce(string_agg(e.criterion_id || '×' || e.count, ', ' ORDER BY e.criterion_id), '—') AS errors
  FROM attempts t
  LEFT JOIN attempt_errors e ON e.attempt_id = t.id
 GROUP BY t.id
 ORDER BY t.id DESC
 LIMIT 3;

-- Q6. Сохранённые протоколы (операция 5)
SELECT p.id, p.attempt_id, p.created_at, p.score, p.result
  FROM protocols p
 ORDER BY p.attempt_id;

-- Q7. Контроль целостности: все запросы должны вернуть 0 строк
-- 7a. Попыток больше, чем разрешено сценарием
SELECT a.id AS assignment_id, count(t.id) AS attempts, s.max_attempts
  FROM assignments a
  JOIN scenarios s ON s.id = a.scenario_id
  JOIN attempts t  ON t.assignment_id = a.id
 GROUP BY a.id, s.max_attempts
HAVING count(t.id) > s.max_attempts;

-- 7b. Ошибка по критерию другого сценария (триггер не должен такого допустить)
SELECT e.attempt_id, e.criterion_id
  FROM attempt_errors e
  JOIN attempts t    ON t.id = e.attempt_id
  JOIN assignments a ON a.id = t.assignment_id
  JOIN criteria c    ON c.id = e.criterion_id
 WHERE c.scenario_id <> a.scenario_id;

-- 7c. Попытка без ошибок с протоколом «не зачтено» при балле ≥ порога (расхождение протокола и данных)
SELECT p.attempt_id, p.score, p.result
  FROM protocols p
  JOIN attempts t    ON t.id = p.attempt_id
  JOIN assignments a ON a.id = t.assignment_id
  JOIN scenarios s   ON s.id = a.scenario_id
 WHERE p.result = 'не зачтено' AND p.score >= s.pass_score
   AND NOT EXISTS (SELECT 1 FROM attempt_errors e JOIN criteria c ON c.id = e.criterion_id
                    WHERE e.attempt_id = t.id AND c.is_critical)
   AND t.admitted;
