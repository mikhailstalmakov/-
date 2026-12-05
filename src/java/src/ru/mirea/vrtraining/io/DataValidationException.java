package ru.mirea.vrtraining.io;

import java.util.List;

/** Входные данные нарушают ссылочную целостность или ключи логической модели. */
public class DataValidationException extends Exception {
    private final List<String> problems;

    public DataValidationException(List<String> problems) {
        super("Ошибки во входных данных: " + problems.size());
        this.problems = List.copyOf(problems);
    }

    public List<String> getProblems() {
        return problems;
    }
}
