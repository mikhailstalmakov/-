package ru.mirea.vrtraining.scoring;

import java.util.ArrayList;
import java.util.List;

/** Изменяемый лист оценки, который заполняют правила. */
public class ScoreSheet {
    private int score;
    private boolean critical;
    private int timePenalty;
    private final List<PenaltyLine> lines = new ArrayList<>();

    public ScoreSheet(int startScore) {
        this.score = startScore;
    }

    public void subtract(int points) {
        score -= points;
    }

    public void markCritical() {
        critical = true;
    }

    public void addTimePenalty(int points) {
        timePenalty += points;
    }

    public void addLine(PenaltyLine line) {
        lines.add(line);
    }

    /** Итог: отрицательный балл заменяется нулём, зачёт — порог и отсутствие критических ошибок. */
    public EvaluationResult toResult(int passScore) {
        int finalScore = Math.max(score, 0);
        boolean passed = finalScore >= passScore && !critical;
        return new EvaluationResult(finalScore, passed, critical, timePenalty, lines);
    }
}
