package ru.mirea.vrtraining.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Employee;
import ru.mirea.vrtraining.model.Scenario;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.util.MergeSorter;

/** Рейтинг сотрудников по сценарию (КТ2: build_rating). */
public class RatingService {

    /** Строка рейтинга — лучшая попытка сотрудника. */
    public record RatingRow(String employee, int score, boolean passed, int durationSec, int attemptNo) {
    }

    /** Чем «меньше» строка, тем выше она в рейтинге. */
    static final Comparator<RatingRow> ORDER = Comparator.comparingInt((RatingRow r) -> -r.score())
            .thenComparing(RatingRow::passed, Comparator.reverseOrder())
            .thenComparingInt(RatingRow::durationSec);

    private final TrainingRegistry registry;
    private final ScoreCalculator calculator;
    private final MergeSorter<RatingRow> sorter = new MergeSorter<>();

    public RatingService(TrainingRegistry registry, ScoreCalculator calculator) {
        this.registry = registry;
        this.calculator = calculator;
    }

    /**
     * Лучшая попытка: больший балл, при равном балле — зачтённая, затем меньшее время.
     * Порядок рейтинга: по убыванию балла, зачтённые выше незачтённых, затем по возрастанию времени.
     */
    public List<RatingRow> buildRating(Scenario scenario) {
        Map<Employee, RatingRow> best = new LinkedHashMap<>();
        for (Attempt attempt : registry.getAttempts()) {
            if (attempt.getScenario() != scenario) {
                continue;
            }
            EvaluationResult r = calculator.evaluate(attempt);
            Employee employee = attempt.getAssignment().getEmployee();
            RatingRow row = new RatingRow(employee.getFullName(), r.getScore(), r.isPassed(),
                    attempt.getDurationSec(), attempt.getAttemptNo());
            RatingRow old = best.get(employee);
            if (old == null || ORDER.compare(row, old) < 0) {
                best.put(employee, row);
            }
        }
        return sorter.sort(new ArrayList<>(best.values()), ORDER);
    }
}
