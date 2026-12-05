package ru.mirea.vrtraining.scoring;

import ru.mirea.vrtraining.model.Attempt;

/** Штраф за каждую начатую минуту сверх лимита времени сценария. */
public class TimeLimitRule implements ScoringRule {
    public static final int PENALTY_PER_MINUTE = 2;

    @Override
    public void apply(Attempt attempt, ScoreSheet sheet) {
        int over = attempt.getDurationSec() - attempt.getScenario().getTimeLimitSec();
        if (over > 0) {
            int minutes = (over + 59) / 60;          // округление вверх, как math.ceil в КТ2
            int penalty = minutes * PENALTY_PER_MINUTE;
            sheet.subtract(penalty);
            sheet.addTimePenalty(penalty);
        }
    }
}
