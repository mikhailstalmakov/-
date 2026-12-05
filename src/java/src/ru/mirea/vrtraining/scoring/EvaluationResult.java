package ru.mirea.vrtraining.scoring;

import java.util.List;

/** Неизменяемый результат оценки попытки. */
public class EvaluationResult {
    private final int score;
    private final boolean passed;
    private final boolean critical;
    private final int timePenalty;
    private final List<PenaltyLine> lines;

    public EvaluationResult(int score, boolean passed, boolean critical, int timePenalty, List<PenaltyLine> lines) {
        this.score = score;
        this.passed = passed;
        this.critical = critical;
        this.timePenalty = timePenalty;
        this.lines = List.copyOf(lines);
    }

    /** Результат для недопущенной попытки. */
    public static EvaluationResult notAdmitted() {
        return new EvaluationResult(0, false, false, 0, List.of());
    }

    public int getScore() {
        return score;
    }

    public boolean isPassed() {
        return passed;
    }

    public boolean isCritical() {
        return critical;
    }

    public int getTimePenalty() {
        return timePenalty;
    }

    public List<PenaltyLine> getLines() {
        return lines;
    }
}
