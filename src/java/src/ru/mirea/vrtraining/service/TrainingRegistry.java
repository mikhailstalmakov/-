package ru.mirea.vrtraining.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.AttemptError;
import ru.mirea.vrtraining.model.Criterion;
import ru.mirea.vrtraining.model.Department;
import ru.mirea.vrtraining.model.Employee;
import ru.mirea.vrtraining.model.Instructor;
import ru.mirea.vrtraining.model.Position;
import ru.mirea.vrtraining.model.Scenario;
import ru.mirea.vrtraining.scoring.ScoreCalculator;

/** Хранилище сущностей в памяти: по одной карте id → объект на каждую таблицу логической модели. */
public class TrainingRegistry {
    private final Map<Integer, Department> departments = new LinkedHashMap<>();
    private final Map<Integer, Position> positions = new LinkedHashMap<>();
    private final Map<Integer, Employee> employees = new LinkedHashMap<>();
    private final Map<Integer, Instructor> instructors = new LinkedHashMap<>();
    private final Map<Integer, Scenario> scenarios = new LinkedHashMap<>();
    private final Map<Integer, Criterion> criteria = new LinkedHashMap<>();
    private final Map<Integer, Assignment> assignments = new LinkedHashMap<>();
    private final Map<Integer, Attempt> attempts = new LinkedHashMap<>();

    // Добавление: id должен быть положительным и уникальным в своей таблице, иначе IllegalArgumentException.
    public void addDepartment(Department d) { put(departments, d.getId(), d, "departments"); }
    public void addPosition(Position p) { put(positions, p.getId(), p, "positions"); }
    public void addEmployee(Employee e) { put(employees, e.getId(), e, "employees"); }
    public void addInstructor(Instructor i) { put(instructors, i.getId(), i, "instructors"); }
    public void addScenario(Scenario s) { put(scenarios, s.getId(), s, "scenarios"); }
    public void addAssignment(Assignment a) { put(assignments, a.getId(), a, "assignments"); }
    public void addAttempt(Attempt t) { put(attempts, t.getId(), t, "attempts"); }

    public void addCriterion(Criterion c, Scenario owner) {
        put(criteria, c.getId(), c, "criteria");
        owner.addCriterion(c);
    }

    private static <T> void put(Map<Integer, T> map, int id, T value, String table) {
        if (id <= 0) {
            throw new IllegalArgumentException(table + ": id должен быть положительным, получено " + id);
        }
        if (map.containsKey(id)) {
            throw new IllegalArgumentException(table + ": повтор id " + id);
        }
        map.put(id, value);
    }

    public Optional<Department> findDepartment(int id) { return Optional.ofNullable(departments.get(id)); }
    public Optional<Position> findPosition(int id) { return Optional.ofNullable(positions.get(id)); }
    public Optional<Employee> findEmployee(int id) { return Optional.ofNullable(employees.get(id)); }
    public Optional<Instructor> findInstructor(int id) { return Optional.ofNullable(instructors.get(id)); }
    public Optional<Scenario> findScenario(int id) { return Optional.ofNullable(scenarios.get(id)); }
    public Optional<Criterion> findCriterion(int id) { return Optional.ofNullable(criteria.get(id)); }
    public Optional<Assignment> findAssignment(int id) { return Optional.ofNullable(assignments.get(id)); }
    public Optional<Attempt> findAttempt(int id) { return Optional.ofNullable(attempts.get(id)); }

    public List<Department> getDepartments() { return new ArrayList<>(departments.values()); }
    public List<Position> getPositions() { return new ArrayList<>(positions.values()); }
    public List<Employee> getEmployees() { return new ArrayList<>(employees.values()); }
    public List<Instructor> getInstructors() { return new ArrayList<>(instructors.values()); }
    public List<Scenario> getScenarios() { return new ArrayList<>(scenarios.values()); }
    public List<Criterion> getCriteria() { return new ArrayList<>(criteria.values()); }
    public List<Assignment> getAssignments() { return new ArrayList<>(assignments.values()); }
    public List<Attempt> getAttempts() { return new ArrayList<>(attempts.values()); }

    /** Проверенные данные для нового назначения. */
    public record AssignmentRequest(Employee employee, Scenario scenario, Instructor instructor, LocalDate plannedDate) {
    }

    /** Операция 1 (КТ2: assign_module) в памяти: проверка и создание назначения с id = max + 1. */
    public Assignment assignModule(int employeeId, int scenarioId, int instructorId, String plannedDate,
                                   ScoreCalculator calculator) throws AssignmentException {
        AssignmentRequest r = checkAssignment(employeeId, scenarioId, instructorId, plannedDate, calculator);
        return addCreated(nextId(assignments), r);
    }

    /** Следующий свободный id для хранилища без собственного счётчика (JSON-файл). */
    public static int nextId(Map<Integer, ?> table) {
        return table.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
    }

    public int nextAssignmentId() { return nextId(assignments); }
    public int nextAttemptId() { return nextId(attempts); }

    /** Добавить проверенное назначение с id, который выдало хранилище. */
    public Assignment addCreated(int id, AssignmentRequest r) {
        Assignment assignment = new Assignment(id, r.employee(), r.scenario(), r.instructor(), r.plannedDate());
        addAssignment(assignment);
        return assignment;
    }

    /** Бизнес-правила операции 1 без изменения данных. Ошибки сообщаются исключением. */
    public AssignmentRequest checkAssignment(int employeeId, int scenarioId, int instructorId, String plannedDate,
                                             ScoreCalculator calculator) throws AssignmentException {
        Employee employee = findEmployee(employeeId)
                .orElseThrow(() -> new AssignmentException("сотрудник " + employeeId + " не найден"));
        Scenario scenario = findScenario(scenarioId)
                .orElseThrow(() -> new AssignmentException("сценарий " + scenarioId + " не найден"));
        Instructor instructor = findInstructor(instructorId)
                .orElseThrow(() -> new AssignmentException("инструктор " + instructorId + " не найден"));
        LocalDate date;
        try {
            date = LocalDate.parse(plannedDate);
        } catch (DateTimeParseException e) {
            throw new AssignmentException("неверная дата '" + plannedDate + "', ожидается ГГГГ-ММ-ДД");
        }
        for (Assignment a : assignments.values()) {
            if (a.getEmployee() == employee && a.getScenario() == scenario && !a.isClosed(calculator)) {
                throw new AssignmentException("у сотрудника уже есть незавершённое назначение на этот сценарий");
            }
        }
        return new AssignmentRequest(employee, scenario, instructor, date);
    }

    /** Проверенные данные новой попытки (операция 2). errors сохраняет порядок ввода. */
    public record AttemptRequest(Assignment assignment, int attemptNo, LocalDateTime startedAt, int durationSec,
                                 boolean admitted, Map<Criterion, Integer> errors) {
    }

    /**
     * Бизнес-правила операции 2 «Провести VR-тренировку и зафиксировать ошибки» без изменения данных:
     * назначение существует и не закрыто, время начала задано, длительность неотрицательна,
     * критерии относятся к сценарию назначения и не повторяются, число нарушений положительно.
     * Номер попытки — следующий по порядку.
     */
    public AttemptRequest checkAttempt(int assignmentId, String startedAt, int durationSec, boolean admitted,
                                       Map<Integer, Integer> errorsById, ScoreCalculator calculator)
            throws BusinessRuleException {
        Assignment assignment = findAssignment(assignmentId)
                .orElseThrow(() -> new BusinessRuleException("назначение " + assignmentId + " не найдено"));
        List<Attempt> done = assignment.getAttempts();
        for (Attempt attempt : done) {
            if (calculator.evaluate(attempt).isPassed()) {
                throw new BusinessRuleException("назначение " + assignmentId + " закрыто: попытка №"
                        + attempt.getAttemptNo() + " уже зачтена");
            }
        }
        if (done.size() >= assignment.getScenario().getMaxAttempts()) {
            throw new BusinessRuleException("назначение " + assignmentId + " закрыто: исчерпан лимит попыток ("
                    + assignment.getScenario().getMaxAttempts() + ")");
        }
        LocalDateTime start;
        try {
            start = LocalDateTime.parse(startedAt);
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException("неверное время начала '" + startedAt + "', ожидается ГГГГ-ММ-ДДTчч:мм[:сс]");
        }
        if (!done.isEmpty() && !start.isAfter(done.get(done.size() - 1).getStartedAt())) {
            throw new BusinessRuleException("попытка должна начинаться позже предыдущей ("
                    + done.get(done.size() - 1).getStartedAt() + ")");
        }
        if (durationSec < 0) {
            throw new BusinessRuleException("длительность не может быть отрицательной: " + durationSec);
        }
        Map<Criterion, Integer> errors = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> e : errorsById.entrySet()) {
            Criterion criterion = findCriterion(e.getKey())
                    .orElseThrow(() -> new BusinessRuleException("критерий " + e.getKey() + " не найден"));
            if (!assignment.getScenario().getCriteria().contains(criterion)) {
                throw new BusinessRuleException("критерий " + criterion.getId() + " не относится к сценарию «"
                        + assignment.getScenario().getTitle() + "»");
            }
            if (e.getValue() < 1 || e.getValue() > AttemptError.MAX_COUNT) {
                throw new BusinessRuleException("число нарушений по критерию " + criterion.getId()
                        + " должно быть от 1 до " + AttemptError.MAX_COUNT + ": " + e.getValue());
            }
            errors.put(criterion, e.getValue());
        }
        if (!admitted && !errors.isEmpty()) {
            throw new BusinessRuleException("у недопущенной попытки не может быть ошибок");
        }
        int attemptNo = done.isEmpty() ? 1 : done.get(done.size() - 1).getAttemptNo() + 1;
        return new AttemptRequest(assignment, attemptNo, start, durationSec, admitted, errors);
    }

    /** Добавить проверенную попытку с id, который выдало хранилище. */
    public Attempt addCreated(int id, AttemptRequest r) {
        Attempt attempt = r.assignment().addAttempt(id, r.attemptNo(), r.startedAt(), r.durationSec(), r.admitted());
        r.errors().forEach(attempt::recordError);
        addAttempt(attempt);
        return attempt;
    }
}
