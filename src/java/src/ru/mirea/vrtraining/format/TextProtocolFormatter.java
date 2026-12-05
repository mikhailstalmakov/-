package ru.mirea.vrtraining.format;

import java.util.ArrayList;
import java.util.List;

import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.PenaltyLine;
import ru.mirea.vrtraining.scoring.ScoreCalculator;

/** Текстовый протокол — тот же вид, что в процедурной версии (КТ2: format_protocol). */
public class TextProtocolFormatter implements ProtocolFormatter {

    @Override
    public String format(Protocol p) {
        Attempt a = p.getAttempt();
        EvaluationResult r = p.getResult();
        List<String> lines = new ArrayList<>();
        lines.add("ПРОТОКОЛ ПРОХОЖДЕНИЯ VR-ТРЕНИРОВКИ (попытка №" + a.getAttemptNo() + ", id " + a.getId() + ")");
        lines.add("  Сотрудник:   " + p.getEmployee().describe());
        lines.add("  Сценарий:    " + p.getScenario().getTitle());
        lines.add("  Инструктор:  " + p.getInstructor().describe());
        lines.add("  Начало:      " + a.getStartedAt() + ", длительность "
                + a.getDurationSec() / 60 + " мин " + a.getDurationSec() % 60 + " с");
        if (r.getLines().isEmpty()) {
            lines.add("  Ошибки:      нет");
        } else {
            lines.add("  Ошибки:");
            for (PenaltyLine line : r.getLines()) {
                lines.add("    - " + line.criterion().getName() + " x" + line.count() + ": -"
                        + line.penalty() + line.criterion().marker());
            }
        }
        if (r.getTimePenalty() > 0) {
            lines.add("  Превышение времени: -" + r.getTimePenalty());
        }
        lines.add("  Оценка:      " + r.getScore() + " из " + ScoreCalculator.MAX_SCORE
                + " (порог " + p.getScenario().getPassScore() + ")");
        lines.add("  Решение:     " + p.getResultText().toUpperCase());
        return String.join("\n", lines);
    }
}
