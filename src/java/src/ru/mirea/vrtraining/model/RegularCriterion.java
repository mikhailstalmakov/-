package ru.mirea.vrtraining.model;

/** Обычный критерий: нарушение только снижает балл. */
public class RegularCriterion extends Criterion {

    public RegularCriterion(int id, String name, int penalty) {
        super(id, name, penalty);
    }

    @Override
    public boolean failsAttempt(int count) {
        return false;
    }

    @Override
    public String marker() {
        return "";
    }
}
