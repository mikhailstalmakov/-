package ru.mirea.vrtraining.scoring;

import ru.mirea.vrtraining.model.Attempt;

/** Правило расчёта оценки: применяется к попытке и изменяет лист оценки. */
public interface ScoringRule {
    void apply(Attempt attempt, ScoreSheet sheet);
}
