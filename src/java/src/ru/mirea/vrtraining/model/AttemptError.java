package ru.mirea.vrtraining.model;

/** Нарушение критерия в попытке (ассоциация «многие ко многим» attempt_errors из КТ2). */
public class AttemptError {
    /** Верхняя граница числа нарушений одного критерия за попытку (CHECK в attempt_errors.count). */
    public static final int MAX_COUNT = 100;

    private final Criterion criterion;
    private final int count;

    public AttemptError(Criterion criterion, int count) {
        if (criterion == null) {
            throw new IllegalArgumentException("критерий не задан");
        }
        if (count < 1 || count > MAX_COUNT) {
            throw new IllegalArgumentException("число нарушений должно быть от 1 до " + MAX_COUNT + ": " + count);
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
