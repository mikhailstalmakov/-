package ru.mirea.vrtraining.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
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

    /** Операция 1 (КТ2: assign_module). Ошибки сообщаются исключением. */
    public Assignment assignModule(int employeeId, int scenarioId, int instructorId, String plannedDate,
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
        int newId = assignments.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        Assignment assignment = new Assignment(newId, employee, scenario, instructor, date);
        addAssignment(assignment);
        return assignment;
    }
}
