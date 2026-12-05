package ru.mirea.vrtraining.scoring;

import ru.mirea.vrtraining.model.Criterion;

/** Строка протокола: какой критерий нарушен, сколько раз и на сколько снижен балл. */
public record PenaltyLine(Criterion criterion, int count, int penalty) {
}
