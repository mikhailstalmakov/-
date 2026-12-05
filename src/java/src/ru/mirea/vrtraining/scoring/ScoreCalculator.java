package ru.mirea.vrtraining.scoring;

import java.util.ArrayList;
import java.util.List;

import ru.mirea.vrtraining.model.Attempt;

/** Расчёт оценки попытки (операция 3): применяет набор правил через тип интерфейса ScoringRule. */
public class ScoreCalculator {
    public static final int MAX_SCORE = 100;

    private final List<ScoringRule> rules;

    public ScoreCalculator(List<ScoringRule> rules) {
        this.rules = new ArrayList<>(rules);
    }

    /** Правила, как в КТ2: штрафы по критериям, затем штраф за время. */
    public static ScoreCalculator standard() {
        return new ScoreCalculator(List.of(new CriteriaPenaltyRule(), new TimeLimitRule()));
    }

    public EvaluationResult evaluate(Attempt attempt) {
        if (!attempt.isAdmitted()) {
            return EvaluationResult.notAdmitted();
        }
        ScoreSheet sheet = new ScoreSheet(MAX_SCORE);
        for (ScoringRule rule : rules) {
            rule.apply(attempt, sheet);
        }
        return sheet.toResult(attempt.getScenario().getPassScore());
    }
}
