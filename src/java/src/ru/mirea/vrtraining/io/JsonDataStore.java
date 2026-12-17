package ru.mirea.vrtraining.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.AttemptError;
import ru.mirea.vrtraining.model.Criterion;
import ru.mirea.vrtraining.model.CriticalCriterion;
import ru.mirea.vrtraining.model.Department;
import ru.mirea.vrtraining.model.Employee;
import ru.mirea.vrtraining.model.Instructor;
import ru.mirea.vrtraining.model.Position;
import ru.mirea.vrtraining.model.RegularCriterion;
import ru.mirea.vrtraining.model.Scenario;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.service.TrainingRegistry;

/** Загрузка и сохранение данных в том же JSON-формате, что в КТ2 (КТ2: load_data, validate_data); построение модели из таблиц. */
public class JsonDataStore {

    private static final String[] TABLES = {"departments", "positions", "employees", "instructors", "scenarios",
            "criteria", "assignments", "attempts", "attempt_errors"};

    /**
     * Загрузка с проверкой: наличие таблиц, обязательные поля и их типы, уникальность id,
     * внешние ключи, диапазоны значений (в конструкторах модели), принадлежность критерия
     * сценарию попытки. Все найденные проблемы собираются в DataValidationException.
     */
    public TrainingRegistry load(Path path) throws IOException, DataValidationException {
        return build(asMap(JsonParser.parse(Files.readString(path, StandardCharsets.UTF_8))));
    }

    /**
     * Построение объектной модели из таблиц «имя таблицы → список строк». Используется и для JSON-файла,
     * и для строк, прочитанных из PostgreSQL (JdbcTrainingStore), поэтому проверки одинаковы.
     */
    public TrainingRegistry build(Map<String, Object> root) throws DataValidationException {
        TrainingRegistry reg = new TrainingRegistry();
        List<String> problems = new ArrayList<>();
        for (String table : TABLES) {
            if (!(root.get(table) instanceof List)) {
                problems.add("нет таблицы " + table);
            }
        }

        for (Row r : rows(root, "departments", problems, "id", "#name")) {
            add(problems, r, () -> reg.addDepartment(new Department(r.i("id"), r.s("name"))));
        }
        for (Row r : rows(root, "positions", problems, "id", "#title")) {
            add(problems, r, () -> reg.addPosition(new Position(r.i("id"), r.s("title"))));
        }
        for (Row r : rows(root, "employees", problems, "id", "department_id", "position_id", "#full_name", "#hire_date")) {
            Optional<Department> d = ref(reg.findDepartment(r.i("department_id")), r, "department_id", "departments", problems);
            Optional<Position> p = ref(reg.findPosition(r.i("position_id")), r, "position_id", "positions", problems);
            if (d.isPresent() && p.isPresent()) {
                add(problems, r, () -> reg.addEmployee(new Employee(r.i("id"), r.s("full_name"), d.get(), p.get(),
                        LocalDate.parse(r.s("hire_date")))));
            }
        }
        for (Row r : rows(root, "instructors", problems, "id", "#full_name")) {
            add(problems, r, () -> reg.addInstructor(new Instructor(r.i("id"), r.s("full_name"))));
        }
        for (Row r : rows(root, "scenarios", problems, "id", "pass_score", "time_limit_sec", "max_attempts", "#title")) {
            add(problems, r, () -> reg.addScenario(new Scenario(r.i("id"), r.s("title"), r.i("pass_score"),
                    r.i("time_limit_sec"), r.i("max_attempts"))));
        }
        for (Row r : rows(root, "criteria", problems, "id", "scenario_id", "penalty", "#name", "?is_critical")) {
            Optional<Scenario> sc = ref(reg.findScenario(r.i("scenario_id")), r, "scenario_id", "scenarios", problems);
            if (sc.isPresent()) {
                add(problems, r, () -> {
                    Criterion c = Boolean.TRUE.equals(r.get("is_critical"))
                            ? new CriticalCriterion(r.i("id"), r.s("name"), r.i("penalty"))
                            : new RegularCriterion(r.i("id"), r.s("name"), r.i("penalty"));
                    reg.addCriterion(c, sc.get());
                });
            }
        }
        for (Row r : rows(root, "assignments", problems, "id", "employee_id", "scenario_id", "instructor_id", "#planned_date")) {
            Optional<Employee> e = ref(reg.findEmployee(r.i("employee_id")), r, "employee_id", "employees", problems);
            Optional<Scenario> sc = ref(reg.findScenario(r.i("scenario_id")), r, "scenario_id", "scenarios", problems);
            Optional<Instructor> in = ref(reg.findInstructor(r.i("instructor_id")), r, "instructor_id", "instructors", problems);
            if (e.isPresent() && sc.isPresent() && in.isPresent()) {
                add(problems, r, () -> reg.addAssignment(new Assignment(r.i("id"), e.get(), sc.get(), in.get(),
                        LocalDate.parse(r.s("planned_date")))));
            }
        }
        for (Row r : rows(root, "attempts", problems, "id", "assignment_id", "attempt_no", "duration_sec", "#started_at")) {
            Optional<Assignment> a = ref(reg.findAssignment(r.i("assignment_id")), r, "assignment_id", "assignments", problems);
            if (a.isPresent()) {
                boolean admitted = !Boolean.FALSE.equals(r.get("admitted"));
                add(problems, r, () -> {
                    if (reg.findAttempt(r.i("id")).isPresent()) {
                        throw new IllegalArgumentException("attempts: повтор id " + r.i("id"));
                    }
                    reg.addAttempt(a.get().addAttempt(r.i("id"), r.i("attempt_no"),
                            LocalDateTime.parse(r.s("started_at")), r.i("duration_sec"), admitted));
                });
            }
        }
        Set<String> errorKeys = new HashSet<>();            // составной первичный ключ attempt_errors
        for (Row r : rows(root, "attempt_errors", problems, "attempt_id", "criterion_id", "count")) {
            Optional<Attempt> t = ref(reg.findAttempt(r.i("attempt_id")), r, "attempt_id", "attempts", problems);
            Optional<Criterion> c = ref(reg.findCriterion(r.i("criterion_id")), r, "criterion_id", "criteria", problems);
            if (!errorKeys.add(r.i("attempt_id") + "/" + r.i("criterion_id"))) {
                problems.add("attempt_errors: повтор ключа (" + r.i("attempt_id") + ", " + r.i("criterion_id") + ")");
            } else if (t.isPresent() && c.isPresent()) {
                add(problems, r, () -> t.get().recordError(c.get(), r.i("count")));
            }
        }
        if (problems.isEmpty()) {
            checkNoAttemptsAfterPass(reg, problems);
        }
        if (!problems.isEmpty()) {
            throw new DataValidationException(problems);
        }
        return reg;
    }

    /** Назначение закрывается зачётом: попыток после зачтённой быть не должно. */
    private static void checkNoAttemptsAfterPass(TrainingRegistry reg, List<String> problems) {
        ScoreCalculator calculator = ScoreCalculator.standard();
        for (Assignment a : reg.getAssignments()) {
            boolean passed = false;
            for (Attempt t : a.getAttempts()) {
                if (passed) {
                    problems.add("attempts: попытка " + t.getId() + " добавлена после зачтённой попытки назначения "
                            + a.getId());
                }
                passed = passed || calculator.evaluate(t).isPassed();
            }
        }
    }

    /** Сохранение в формате входного файла (используется командой assign). */
    public void save(TrainingRegistry reg, Path path) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("departments", list(reg.getDepartments(), d -> obj("id", d.getId(), "name", d.getName())));
        root.put("positions", list(reg.getPositions(), p -> obj("id", p.getId(), "title", p.getTitle())));
        root.put("employees", list(reg.getEmployees(), e -> obj("id", e.getId(), "full_name", e.getFullName(),
                "department_id", e.getDepartment().getId(), "position_id", e.getPosition().getId(),
                "hire_date", e.getHireDate().toString())));
        root.put("instructors", list(reg.getInstructors(), in -> obj("id", in.getId(), "full_name", in.getFullName())));
        root.put("scenarios", list(reg.getScenarios(), s -> obj("id", s.getId(), "title", s.getTitle(),
                "pass_score", s.getPassScore(), "time_limit_sec", s.getTimeLimitSec(), "max_attempts", s.getMaxAttempts())));
        List<Object> criteria = new ArrayList<>();
        for (Scenario s : reg.getScenarios()) {
            for (Criterion c : s.getCriteria()) {
                criteria.add(obj("id", c.getId(), "scenario_id", s.getId(), "name", c.getName(),
                        "penalty", c.getPenalty(), "is_critical", c.isCritical()));
            }
        }
        root.put("criteria", criteria);
        root.put("assignments", list(reg.getAssignments(), a -> obj("id", a.getId(),
                "employee_id", a.getEmployee().getId(), "scenario_id", a.getScenario().getId(),
                "instructor_id", a.getInstructor().getId(), "planned_date", a.getPlannedDate().toString())));
        root.put("attempts", list(reg.getAttempts(), t -> obj("id", t.getId(), "assignment_id", t.getAssignment().getId(),
                "attempt_no", t.getAttemptNo(), "started_at", t.getStartedAt().toString(),
                "duration_sec", t.getDurationSec(), "admitted", t.isAdmitted())));
        List<Object> errors = new ArrayList<>();
        for (Attempt t : reg.getAttempts()) {
            for (AttemptError e : t.getErrors()) {
                errors.add(obj("attempt_id", t.getId(), "criterion_id", e.getCriterion().getId(), "count", e.getCount()));
            }
        }
        root.put("attempt_errors", errors);
        Files.createDirectories(path.toAbsolutePath().getParent());
        Files.writeString(path, JsonWriter.write(root), StandardCharsets.UTF_8);
    }

    // --- вспомогательные методы ---

    /** Строка таблицы с её номером (для сообщений об ошибках). */
    private record Row(String table, int no, Map<String, Object> values) {
        int i(String key) {
            return ((Number) values.get(key)).intValue();
        }

        String s(String key) {
            return (String) values.get(key);
        }

        Object get(String key) {
            return values.get(key);
        }

        String where() {
            return table + "[" + no + "]";
        }
    }

    /**
     * Строки таблицы, у которых есть все обязательные поля нужного типа.
     * Поле "x" — целое число, "#x" — непустая строка, "?x" — необязательное логическое.
     */
    private static List<Row> rows(Map<String, Object> root, String table, List<String> problems, String... fields) {
        List<Row> result = new ArrayList<>();
        if (!(root.get(table) instanceof List<?> list)) {
            return result;
        }
        int no = 0;
        for (Object o : list) {
            no++;
            if (!(o instanceof Map)) {
                problems.add(table + "[" + no + "]: ожидался JSON-объект");
                continue;
            }
            Row row = new Row(table, no, asMap(o));
            boolean ok = true;
            for (String f : fields) {
                String key = f.replaceFirst("^[#?]", "");
                Object v = row.get(key);
                boolean valid = f.startsWith("#") ? v instanceof String str && !str.isBlank()
                        : f.startsWith("?") ? v == null || v instanceof Boolean
                        : v instanceof Long;
                if (!valid) {
                    String type = f.startsWith("#") ? "непустая строка" : f.startsWith("?") ? "true/false" : "целое число";
                    problems.add(row.where() + ": поле " + key + " отсутствует или не " + type);
                    ok = false;
                }
            }
            if (ok) {
                result.add(row);
            }
        }
        return result;
    }

    /** Выполнить добавление строки; нарушение правил модели становится проблемой входных данных. */
    private static void add(List<String> problems, Row r, Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | DateTimeException e) {
            String message = e.getMessage().replaceFirst("^" + r.table() + ": ", "");
            problems.add(r.where() + ": " + message);
        }
    }

    private static <T> Optional<T> ref(Optional<T> found, Row r, String column, String target, List<String> problems) {
        if (found.isEmpty()) {
            problems.add(r.table() + ": " + column + "=" + r.get(column) + " не найден в " + target);
        }
        return found;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        if (!(o instanceof Map)) {
            throw new IllegalArgumentException("ожидался JSON-объект");
        }
        return (Map<String, Object>) o;
    }

    private static Map<String, Object> obj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int k = 0; k < kv.length; k += 2) {
            m.put((String) kv[k], kv[k + 1]);
        }
        return m;
    }

    private static <T> List<Object> list(List<T> items, java.util.function.Function<T, Object> mapper) {
        List<Object> out = new ArrayList<>();
        for (T item : items) {
            out.add(mapper.apply(item));
        }
        return out;
    }
}
