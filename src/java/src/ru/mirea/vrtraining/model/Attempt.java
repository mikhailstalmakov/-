package ru.mirea.vrtraining.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Одно прохождение сценария. Сущность attempts; ошибки — её части (композиция). */
public class Attempt {
    private final int id;
    private final Assignment assignment;
    private final int attemptNo;
    private final LocalDateTime startedAt;
    private final int durationSec;
    private final boolean admitted;
    private final List<AttemptError> errors = new ArrayList<>();

    Attempt(int id, Assignment assignment, int attemptNo, LocalDateTime startedAt, int durationSec, boolean admitted) {
        if (attemptNo <= 0 || durationSec < 0 || startedAt == null) {
            throw new IllegalArgumentException("попытка " + id + ": номер должен быть положительным, "
                    + "длительность — неотрицательной, время начала — заданным");
        }
        this.id = id;
        this.assignment = assignment;
        this.attemptNo = attemptNo;
        this.startedAt = startedAt;
        this.durationSec = durationSec;
        this.admitted = admitted;
    }

    /**
     * Зафиксировать нарушение критерия (операция 2 из таблицы 3).
     * Критерий должен принадлежать сценарию попытки и встречаться в попытке один раз.
     */
    public void recordError(Criterion criterion, int count) {
        if (criterion == null) {
            throw new IllegalArgumentException("попытка " + id + ": критерий не задан");
        }
        if (!getScenario().getCriteria().contains(criterion)) {
            throw new IllegalArgumentException("попытка " + id + ": критерий " + criterion.getId()
                    + " не относится к сценарию " + getScenario().getId());
        }
        for (AttemptError e : errors) {
            if (e.getCriterion() == criterion) {
                throw new IllegalArgumentException("попытка " + id + ": критерий " + criterion.getId()
                        + " уже записан");
            }
        }
        errors.add(new AttemptError(criterion, count));
    }

    public List<AttemptError> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public int getId() {
        return id;
    }

    public Assignment getAssignment() {
        return assignment;
    }

    public Scenario getScenario() {
        return assignment.getScenario();
    }

    public int getAttemptNo() {
        return attemptNo;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public int getDurationSec() {
        return durationSec;
    }

    public boolean isAdmitted() {
        return admitted;
    }
}
