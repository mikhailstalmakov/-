package ru.mirea.vrtraining.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.util.MergeSorter;

/** Назначение сценария сотруднику (ассоциация «многие ко многим» из КТ2). Попытки — его части. */
public class Assignment {
    private final int id;
    private final Employee employee;
    private final Scenario scenario;
    private final Instructor instructor;
    private final LocalDate plannedDate;
    private final List<Attempt> attempts = new ArrayList<>();

    public Assignment(int id, Employee employee, Scenario scenario, Instructor instructor, LocalDate plannedDate) {
        this.id = id;
        this.employee = employee;
        this.scenario = scenario;
        this.instructor = instructor;
        this.plannedDate = plannedDate;
    }

    /** Новая попытка: номер не повторяется, число попыток не превышает лимит сценария. */
    public Attempt addAttempt(int attemptId, int attemptNo, java.time.LocalDateTime startedAt,
                              int durationSec, boolean admitted) {
        for (Attempt a : attempts) {
            if (a.getAttemptNo() == attemptNo) {
                throw new IllegalArgumentException("назначение " + id + ": попытка №" + attemptNo + " уже есть");
            }
        }
        if (attempts.size() >= scenario.getMaxAttempts()) {
            throw new IllegalArgumentException("назначение " + id + ": исчерпан лимит попыток сценария ("
                    + scenario.getMaxAttempts() + ")");
        }
        Attempt attempt = new Attempt(attemptId, this, attemptNo, startedAt, durationSec, admitted);
        attempts.add(attempt);
        return attempt;
    }

    /** Попытки в порядке номера (КТ2: attempts_of_assignment). */
    public List<Attempt> getAttempts() {
        return new MergeSorter<Attempt>().sort(attempts, Comparator.comparingInt(Attempt::getAttemptNo));
    }

    /** Закрыто, если есть зачтённая попытка или исчерпан лимит (КТ2: is_assignment_closed). */
    public boolean isClosed(ScoreCalculator calculator) {
        for (Attempt attempt : attempts) {
            if (calculator.evaluate(attempt).isPassed()) {
                return true;
            }
        }
        return attempts.size() >= scenario.getMaxAttempts();
    }

    public int getId() {
        return id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public Scenario getScenario() {
        return scenario;
    }

    public Instructor getInstructor() {
        return instructor;
    }

    public LocalDate getPlannedDate() {
        return plannedDate;
    }
}
