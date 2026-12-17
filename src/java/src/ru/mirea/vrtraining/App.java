package ru.mirea.vrtraining;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import ru.mirea.vrtraining.format.JsonProtocolFormatter;
import ru.mirea.vrtraining.format.ProtocolFormatter;
import ru.mirea.vrtraining.format.TextProtocolFormatter;
import ru.mirea.vrtraining.io.DataValidationException;
import ru.mirea.vrtraining.io.JsonDataStore;
import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Employee;
import ru.mirea.vrtraining.model.Scenario;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.service.AssignmentException;
import ru.mirea.vrtraining.service.ProtocolService;
import ru.mirea.vrtraining.service.RatingService;
import ru.mirea.vrtraining.service.TrainingRegistry;

/** Консольный интерфейс: те же команды и тот же вывод, что у процедурной версии КТ2. */
public class App {
    private static final String USAGE = String.join("\n",
            "ООП-реализация процесса «Проведение VR-тренировки сотрудника с оценкой результата» (КТ3).",
            "",
            "Запуск:  java -cp out ru.mirea.vrtraining.App data/sample_input.json [команда] [аргументы]",
            "Команды: demo (по умолчанию), score, rating, protocol <id попытки>,",
            "         history <id сотрудника>, assign <сотрудник> <сценарий> <инструктор> <дата>");

    private final TrainingRegistry registry;
    private final ScoreCalculator calculator = ScoreCalculator.standard();
    private final RatingService ratingService;
    private final ProtocolService protocolService;
    private final ProtocolFormatter textFormatter = new TextProtocolFormatter();
    private final ProtocolFormatter jsonFormatter = new JsonProtocolFormatter();
    private final PrintStream out;

    public App(TrainingRegistry registry, PrintStream out) {
        this.registry = registry;
        this.out = out;
        this.ratingService = new RatingService(registry, calculator);
        this.protocolService = new ProtocolService(registry, calculator);
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        System.exit(run(args, out));
    }

    static int run(String[] args, PrintStream out) {
        if (args.length < 1) {
            out.println(USAGE);
            return 1;
        }
        TrainingRegistry registry;
        try {
            registry = new JsonDataStore().load(Path.of(args[0]));
        } catch (DataValidationException e) {
            out.println("Ошибки во входных данных:");
            e.getProblems().forEach(p -> out.println("  " + p));
            return 2;
        } catch (IOException | RuntimeException e) {
            out.println("Не удалось прочитать данные: " + e.getMessage());
            return 2;
        }
        App app = new App(registry, out);
        String command = args.length > 1 ? args[1] : "demo";
        try {
            return app.execute(command, java.util.Arrays.copyOfRange(args, Math.min(2, args.length), args.length));
        } catch (NumberFormatException e) {
            out.println(USAGE);
            return 1;
        } catch (IOException e) {
            out.println("Ошибка записи файла: " + e.getMessage());
            return 4;
        }
    }

    int execute(String command, String[] a) throws IOException {
        switch (command) {
            case "demo":
                runDemo();
                return 0;
            case "score":
                printScores();
                return 0;
            case "rating":
                printRating();
                return 0;
            case "protocol":
                if (a.length != 1) break;
                Optional<Attempt> attempt = registry.findAttempt(Integer.parseInt(a[0]));
                if (attempt.isEmpty()) {
                    out.println("попытка " + a[0] + " не найдена");
                    return 3;
                }
                out.println(textFormatter.format(protocolService.buildProtocol(attempt.get())));
                return 0;
            case "history":
                if (a.length != 1) break;
                return printHistory(Integer.parseInt(a[0]));
            case "assign":
                if (a.length != 4) break;
                return assign(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), a[3]);
            default:
                break;
        }
        out.println(USAGE);
        return 1;
    }

    private void printScores() {
        out.println("Оценки попыток:");
        for (Attempt t : registry.getAttempts()) {
            EvaluationResult r = calculator.evaluate(t);
            out.println(String.format("  попытка %d: %3d б., %s%s", t.getId(), r.getScore(),
                    r.isPassed() ? "зачтено" : "не зачтено", r.isCritical() ? " (критическая ошибка)" : ""));
        }
    }

    private void printRating() {
        for (Scenario scenario : registry.getScenarios()) {
            out.println("\nРейтинг по сценарию «" + scenario.getTitle() + "»:");
            List<RatingService.RatingRow> rating = ratingService.buildRating(scenario);
            if (rating.isEmpty()) {
                out.println("  попыток нет");
            }
            int place = 1;
            for (RatingService.RatingRow r : rating) {
                out.println(String.format("  %d. %-26s %3d б.  %5d с  (попытка %d, %s)", place++, r.employee(),
                        r.score(), r.durationSec(), r.attemptNo(), r.passed() ? "зачтено" : "не зачтено"));
            }
        }
    }

    private int printHistory(int employeeId) {
        Optional<Employee> employee = registry.findEmployee(employeeId);
        if (employee.isEmpty()) {
            out.println("сотрудник " + employeeId + " не найден");
            return 3;
        }
        for (ProtocolService.HistoryRow r : protocolService.employeeHistory(employee.get())) {
            out.println(String.format("  %s  %-34s попытка %d: %3d б. %s", r.startedAt(), r.scenario(),
                    r.attemptNo(), r.score(), r.passed() ? "зачтено" : "не зачтено"));
        }
        return 0;
    }

    private int assign(int employeeId, int scenarioId, int instructorId, String date) throws IOException {
        try {
            Assignment a = registry.assignModule(employeeId, scenarioId, instructorId, date, calculator);
            out.println("Создано назначение: {'id': " + a.getId() + ", 'employee_id': " + employeeId
                    + ", 'scenario_id': " + scenarioId + ", 'instructor_id': " + instructorId
                    + ", 'planned_date': '" + a.getPlannedDate() + "'}");
            Path path = Path.of("output", "data_after_assign.json").toAbsolutePath();
            new JsonDataStore().save(registry, path);
            out.println("Обновлённые данные сохранены: " + path);
            return 0;
        } catch (AssignmentException e) {
            out.println("Ошибка: " + e.getMessage());
            return 3;
        }
    }

    private void runDemo() throws IOException {
        out.println("=== VR-тренировки: демонстрация ООП-реализации ===\n");
        printScores();
        out.println();
        for (Attempt t : registry.getAttempts()) {
            out.println(textFormatter.format(protocolService.buildProtocol(t)));
            out.println();
        }
        printRating();
        out.println("\nОткрытые назначения (нужна повторная попытка):");
        for (Assignment a : registry.getAssignments()) {
            if (!a.isClosed(calculator)) {
                out.println("  назначение " + a.getId() + ": " + a.getEmployee().getFullName());
            }
        }
        Path path = protocolService.exportProtocols(Path.of("output").toAbsolutePath(), "protocols_for_hr.json", jsonFormatter);
        out.println("\nВыгружено протоколов для отдела кадров: " + registry.getAttempts().size() + " -> " + path);
    }
}
