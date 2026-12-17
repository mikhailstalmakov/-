package ru.mirea.vrtraining.service;

/** Назначение нельзя создать: неверные данные или уже есть незавершённое назначение. */
public class AssignmentException extends BusinessRuleException {
    public AssignmentException(String message) {
        super(message);
    }
}
