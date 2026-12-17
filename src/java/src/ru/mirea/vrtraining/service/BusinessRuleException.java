package ru.mirea.vrtraining.service;

/** Операцию нельзя выполнить: неверные входные данные или нарушено правило бизнес-процесса. */
public class BusinessRuleException extends Exception {
    public BusinessRuleException(String message) {
        super(message);
    }
}
