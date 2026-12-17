package ru.mirea.vrtraining.model;

/** Критерий оценки сценария. Сущность criteria из КТ2 (признак is_critical стал подклассом). */
public abstract class Criterion {
    private final int id;
    private final String name;
    private final int penalty;

    protected Criterion(int id, String name, int penalty) {
        if (penalty < 0) {
            throw new IllegalArgumentException("штраф критерия " + id + " не может быть отрицательным: " + penalty);
        }
        this.id = id;
        this.name = name;
        this.penalty = penalty;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getPenalty() {
        return penalty;
    }

    /** Штраф за count нарушений. */
    public int penaltyFor(int count) {
        return penalty * count;
    }

    /** Проваливает ли нарушение попытку независимо от балла. */
    public abstract boolean failsAttempt(int count);

    /** Пометка в протоколе. */
    public abstract String marker();

    public boolean isCritical() {
        return failsAttempt(1);
    }
}
