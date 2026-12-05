package ru.mirea.vrtraining.service;

/** Назначение нельзя создать: неверные данные или уже есть незавершённое назначение. */
public class AssignmentException extends Exception {
    public AssignmentException(String message) {
        super(message);
    }
}
