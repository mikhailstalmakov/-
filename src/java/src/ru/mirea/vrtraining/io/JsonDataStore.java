package ru.mirea.vrtraining.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
import ru.mirea.vrtraining.service.TrainingRegistry;

/** Загрузка и сохранение данных в том же JSON-формате, что в КТ2 (КТ2: load_data, validate_data). */
public class JsonDataStore {

    public TrainingRegistry load(Path path) throws IOException, DataValidationException {
        Map<String, Object> root = asMap(JsonParser.parse(Files.readString(path, StandardCharsets.UTF_8)));
        TrainingRegistry reg = new TrainingRegistry();
        List<String> problems = new ArrayList<>();

        for (Map<String, Object> r : rows(root, "departments")) {
            reg.addDepartment(new Department(i(r, "id"), s(r, "name")));
        }
        for (Map<String, Object> r : rows(root, "positions")) {
            reg.addPosition(new Position(i(r, "id"), s(r, "title")));
        }
        for (Map<String, Object> r : rows(root, "employees")) {
            Optional<Department> d = ref(reg.findDepartment(i(r, "department_id")), "employees", "department_id", r, "departments", problems);
            Optional<Position> p = ref(reg.findPosition(i(r, "position_id")), "employees", "position_id", r, "positions", problems);
            if (d.isPresent() && p.isPresent()) {
                reg.addEmployee(new Employee(i(r, "id"), s(r, "full_name"), d.get(), p.get(),
                        LocalDate.parse(s(r, "hire_date"))));
            }
        }
        for (Map<String, Object> r : rows(root, "instructors")) {
            reg.addInstructor(new Instructor(i(r, "id"), s(r, "full_name")));
        }
        for (Map<String, Object> r : rows(root, "scenarios")) {
            reg.addScenario(new Scenario(i(r, "id"), s(r, "title"), i(r, "pass_score"),
                    i(r, "time_limit_sec"), i(r, "max_attempts")));
        }
        for (Map<String, Object> r : rows(root, "criteria")) {
            Optional<Scenario> sc = ref(reg.findScenario(i(r, "scenario_id")), "criteria", "scenario_id", r, "scenarios", problems);
            if (sc.isPresent()) {
                Criterion c = Boolean.TRUE.equals(r.get("is_critical"))
                        ? new CriticalCriterion(i(r, "id"), s(r, "name"), i(r, "penalty"))
                        : new RegularCriterion(i(r, "id"), s(r, "name"), i(r, "penalty"));
                reg.addCriterion(c, sc.get());
            }
        }
        for (Map<String, Object> r : rows(root, "assignments")) {
            Optional<Employee> e = ref(reg.findEmployee(i(r, "employee_id")), "assignments", "employee_id", r, "employees", problems);
            Optional<Scenario> sc = ref(reg.findScenario(i(r, "scenario_id")), "assignments", "scenario_id", r, "scenarios", problems);
            Optional<Instructor> in = ref(reg.findInstructor(i(r, "instructor_id")), "assignments", "instructor_id", r, "instructors", problems);
            if (e.isPresent() && sc.isPresent() && in.isPresent()) {
                reg.addAssignment(new Assignment(i(r, "id"), e.get(), sc.get(), in.get(),
                        LocalDate.parse(s(r, "planned_date"))));
            }
        }
        for (Map<String, Object> r : rows(root, "attempts")) {
            Optional<Assignment> a = ref(reg.findAssignment(i(r, "assignment_id")), "attempts", "assignment_id", r, "assignments", problems);
            if (a.isPresent()) {
                boolean admitted = !Boolean.FALSE.equals(r.get("admitted"));
                reg.addAttempt(a.get().addAttempt(i(r, "id"), i(r, "attempt_no"),
                        LocalDateTime.parse(s(r, "started_at")), i(r, "duration_sec"), admitted));
            }
        }
        Set<String> errorKeys = new HashSet<>();            // составной первичный ключ attempt_errors
        for (Map<String, Object> r : rows(root, "attempt_errors")) {
            Optional<Attempt> t = ref(reg.findAttempt(i(r, "attempt_id")), "attempt_errors", "attempt_id", r, "attempts", problems);
            Optional<Criterion> c = ref(reg.findCriterion(i(r, "criterion_id")), "attempt_errors", "criterion_id", r, "criteria", problems);
            if (!errorKeys.add(r.get("attempt_id") + "/" + r.get("criterion_id"))) {
                problems.add("attempt_errors: повтор ключа (" + r.get("attempt_id") + ", " + r.get("criterion_id") + ")");
            } else if (t.isPresent() && c.isPresent()) {
                t.get().recordError(c.get(), i(r, "count"));
            }
        }
        if (!problems.isEmpty()) {
            throw new DataValidationException(problems);
        }
        return reg;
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

    private static <T> Optional<T> ref(Optional<T> found, String table, String column, Map<String, Object> row,
                                       String target, List<String> problems) {
        if (found.isEmpty()) {
            problems.add(table + ": " + column + "=" + row.get(column) + " не найден в " + target);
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

    private static List<Map<String, Object>> rows(Map<String, Object> root, String table) {
        List<Map<String, Object>> result = new ArrayList<>();
        Object value = root.get(table);
        if (value instanceof List<?> list) {
            for (Object o : list) {
                result.add(asMap(o));
            }
        }
        return result;
    }

    private static int i(Map<String, Object> r, String key) {
        Object v = r.get(key);
        return v instanceof Number n ? n.intValue() : -1;
    }

    private static String s(Map<String, Object> r, String key) {
        return String.valueOf(r.get(key));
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
