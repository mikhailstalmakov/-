package ru.mirea.vrtraining.scoring;

import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.AttemptError;
import ru.mirea.vrtraining.model.Criterion;

/**
 * Алгоритм 1 из КТ2 (calculate_score, часть со штрафами): внешний цикл по критериям
 * сценария (m), вложенный — по ошибкам попытки (k). Сложность O(m·k).
 */
public class CriteriaPenaltyRule implements ScoringRule {

    @Override
    public void apply(Attempt attempt, ScoreSheet sheet) {
        for (Criterion criterion : attempt.getScenario().getCriteria()) {     // m итераций
            int count = 0;
            for (AttemptError error : attempt.getErrors()) {                   // k итераций
                if (error.getCriterion().getId() == criterion.getId()) {
                    count += error.getCount();
                }
            }
            if (count > 0) {
                int penalty = criterion.penaltyFor(count);
                sheet.subtract(penalty);
                if (criterion.failsAttempt(count)) {
                    sheet.markCritical();
                }
                sheet.addLine(new PenaltyLine(criterion, count, penalty));
            }
        }
    }
}
