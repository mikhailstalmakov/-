-- Демонстрационные данные (КТ4). Таблицы 1–9 — тот же пример, что src/data/sample_input.json (КТ2, КТ3),
-- плюс сценарий 3 без назначений и попыток — граничный случай для рейтинга.
-- Повторный запуск возвращает базу в исходное состояние для тестов:
--   psql -h localhost -p 5433 -U vr -d vr_training -v ON_ERROR_STOP=1 -f db/seed.sql

SET client_encoding = 'UTF8';   -- файл в UTF-8; без этого psql в консоли Windows читает его как WIN1251
BEGIN;
TRUNCATE protocols, attempt_errors, attempts, assignments, criteria, scenarios,
         instructors, employees, positions, departments RESTART IDENTITY CASCADE;

INSERT INTO departments (id, name) VALUES
    (1, 'Цех сборки'),
    (2, 'Электромонтажный участок'),
    (3, 'Склад');

INSERT INTO positions (id, title) VALUES
    (1, 'Монтажник'),
    (2, 'Электромонтёр'),
    (3, 'Кладовщик');

INSERT INTO employees (id, full_name, department_id, position_id, hire_date) VALUES
    (1, 'Иванов Иван Иванович', 1, 1, '2026-09-01'),
    (2, 'Петров Пётр Петрович', 2, 2, '2025-03-15'),
    (3, 'Сидорова Анна Олеговна', 2, 2, '2026-10-20'),
    (4, 'Кузнецов Олег Юрьевич', 3, 3, '2024-11-11'),
    (5, 'Смирнова Елена Павловна', 1, 1, '2026-08-05');

INSERT INTO instructors (id, full_name) VALUES
    (1, 'Орлова Мария Сергеевна'),
    (2, 'Волков Денис Андреевич');

INSERT INTO scenarios (id, title, pass_score, time_limit_sec, max_attempts) VALUES
    (1, 'Работа на высоте', 70, 900, 3),
    (2, 'Электробезопасность (до 1000 В)', 80, 1200, 3),
    (3, 'Пожарная безопасность: эвакуация', 75, 600, 2);

INSERT INTO criteria (id, scenario_id, name, penalty, is_critical) VALUES
    (1, 1, 'Не проверена страховочная привязь', 40, true),
    (2, 1, 'Нарушен порядок подъёма', 15, false),
    (3, 1, 'Не огорожена опасная зона', 10, false),
    (4, 2, 'Не снято напряжение', 50, true),
    (5, 2, 'Не вывешен запрещающий плакат', 10, false),
    (6, 2, 'Не проверено отсутствие напряжения', 25, false),
    (7, 2, 'Не использованы диэлектрические перчатки', 15, false),
    (8, 3, 'Не подан сигнал пожарной тревоги', 40, true),
    (9, 3, 'Выбран неверный маршрут эвакуации', 20, false);

INSERT INTO assignments (id, employee_id, scenario_id, instructor_id, planned_date) VALUES
    (1, 1, 1, 1, '2026-11-10'),
    (2, 2, 2, 2, '2026-11-11'),
    (3, 3, 2, 2, '2026-11-11'),
    (4, 5, 1, 1, '2026-11-12');

INSERT INTO attempts (id, assignment_id, attempt_no, started_at, duration_sec, admitted) VALUES
    (1, 1, 1, '2026-11-10T10:00', 840, true),
    (2, 2, 1, '2026-11-11T09:30', 1100, true),
    (3, 3, 1, '2026-11-11T11:00', 1380, true),
    (4, 3, 2, '2026-11-13T11:00', 1150, true),
    (5, 4, 1, '2026-11-12T14:00', 930, true);

INSERT INTO attempt_errors (attempt_id, criterion_id, count) VALUES
    (1, 3, 1),
    (2, 5, 1),
    (3, 4, 1),
    (3, 7, 2),
    (4, 5, 1),
    (5, 2, 2),
    (5, 3, 1);

-- Идентификаторы заданы явно, поэтому счётчики продолжаются с максимального id.
SELECT setval(pg_get_serial_sequence('departments', 'id'), (SELECT max(id) FROM departments)) AS departments,
       setval(pg_get_serial_sequence('positions', 'id'), (SELECT max(id) FROM positions)) AS positions,
       setval(pg_get_serial_sequence('employees', 'id'), (SELECT max(id) FROM employees)) AS employees,
       setval(pg_get_serial_sequence('instructors', 'id'), (SELECT max(id) FROM instructors)) AS instructors,
       setval(pg_get_serial_sequence('scenarios', 'id'), (SELECT max(id) FROM scenarios)) AS scenarios,
       setval(pg_get_serial_sequence('criteria', 'id'), (SELECT max(id) FROM criteria)) AS criteria,
       setval(pg_get_serial_sequence('assignments', 'id'), (SELECT max(id) FROM assignments)) AS assignments,
       setval(pg_get_serial_sequence('attempts', 'id'), (SELECT max(id) FROM attempts)) AS attempts;

-- Протоколы не загружаются: их создаёт программа (команды protocol и demo).
COMMIT;
