package ru.mirea.vrtraining.model;

/** Критический критерий: любое нарушение означает «не зачтено», даже при высоком балле. */
public class CriticalCriterion extends Criterion {

    public CriticalCriterion(int id, String name, int penalty) {
        super(id, name, penalty);
    }

    @Override
    public boolean failsAttempt(int count) {
        return count > 0;
    }

    @Override
    public String marker() {
        return " [КРИТИЧЕСКАЯ]";
    }
}
