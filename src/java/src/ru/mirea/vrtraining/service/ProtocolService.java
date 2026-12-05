package ru.mirea.vrtraining.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import ru.mirea.vrtraining.format.ProtocolFormatter;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Employee;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.util.MergeSorter;

/** Протоколы и история попыток (операции 5–6). */
public class ProtocolService {

    /** Строка истории попыток сотрудника. */
    public record HistoryRow(LocalDateTime startedAt, String scenario, int attemptNo, int score, boolean passed) {
    }

    private final TrainingRegistry registry;
    private final ScoreCalculator calculator;

    public ProtocolService(TrainingRegistry registry, ScoreCalculator calculator) {
        this.registry = registry;
        this.calculator = calculator;
    }

    /** КТ2: build_protocol. */
    public Protocol buildProtocol(Attempt attempt) {
        return new Protocol(attempt, calculator.evaluate(attempt), LocalDateTime.now());
    }

    /** КТ2: employee_history — попытки сотрудника в хронологическом порядке. */
    public List<HistoryRow> employeeHistory(Employee employee) {
        List<HistoryRow> rows = new ArrayList<>();
        for (Attempt attempt : registry.getAttempts()) {
            if (attempt.getAssignment().getEmployee() != employee) {
                continue;
            }
            EvaluationResult r = calculator.evaluate(attempt);
            rows.add(new HistoryRow(attempt.getStartedAt(), attempt.getScenario().getTitle(),
                    attempt.getAttemptNo(), r.getScore(), r.isPassed()));
        }
        return new MergeSorter<HistoryRow>().sort(rows, Comparator.comparing(HistoryRow::startedAt));
    }

    /** КТ2: export_protocols — выгрузка всех протоколов в выбранном формате. */
    public Path exportProtocols(Path outDir, String fileName, ProtocolFormatter formatter) throws IOException {
        List<Protocol> protocols = new ArrayList<>();
        for (Attempt attempt : registry.getAttempts()) {
            protocols.add(buildProtocol(attempt));
        }
        Files.createDirectories(outDir);
        Path path = outDir.resolve(fileName);
        Files.writeString(path, formatter.formatAll(protocols), StandardCharsets.UTF_8);
        return path;
    }
}
