package ru.mirea.vrtraining.model;

import java.time.LocalDateTime;

import ru.mirea.vrtraining.scoring.EvaluationResult;

/** Протокол прохождения тренировки. Сущность protocols из КТ2. */
public class Protocol {
    private final Attempt attempt;
    private final EvaluationResult result;
    private final LocalDateTime createdAt;

    public Protocol(Attempt attempt, EvaluationResult result, LocalDateTime createdAt) {
        this.attempt = attempt;
        this.result = result;
        this.createdAt = createdAt;
    }

    public Attempt getAttempt() {
        return attempt;
    }

    public EvaluationResult getResult() {
        return result;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Employee getEmployee() {
        return attempt.getAssignment().getEmployee();
    }

    public Scenario getScenario() {
        return attempt.getScenario();
    }

    public Instructor getInstructor() {
        return attempt.getAssignment().getInstructor();
    }

    public String getResultText() {
        return result.isPassed() ? "зачтено" : "не зачтено";
    }
}
