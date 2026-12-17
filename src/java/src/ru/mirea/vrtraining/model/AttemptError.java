package ru.mirea.vrtraining.model;

/** Нарушение критерия в попытке (ассоциация «многие ко многим» attempt_errors из КТ2). */
public class AttemptError {
    private final Criterion criterion;
    private final int count;

    public AttemptError(Criterion criterion, int count) {
        if (criterion == null) {
            throw new IllegalArgumentException("критерий не задан");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("число нарушений должно быть положительным: " + count);
        }
        this.criterion = criterion;
        this.count = count;
    }

    public Criterion getCriterion() {
        return criterion;
    }

    public int getCount() {
        return count;
    }
}
