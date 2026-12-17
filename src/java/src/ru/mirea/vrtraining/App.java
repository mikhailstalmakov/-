package ru.mirea.vrtraining;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import ru.mirea.vrtraining.format.JsonProtocolFormatter;
import ru.mirea.vrtraining.format.ProtocolFormatter;
import ru.mirea.vrtraining.format.TextProtocolFormatter;
import ru.mirea.vrtraining.io.DataValidationException;
import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Employee;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.model.Scenario;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.service.BusinessRuleException;
import ru.mirea.vrtraining.service.ProtocolService;
import ru.mirea.vrtraining.service.RatingService;
import ru.mirea.vrtraining.service.TrainingRegistry;
import ru.mirea.vrtraining.store.DbConfig;
import ru.mirea.vrtraining.store.JdbcTrainingStore;
import ru.mirea.vrtraining.store.JsonFileStore;
import ru.mirea.vrtraining.store.StoreException;
import ru.mirea.vrtraining.store.TrainingStore;

/**
 * Консольный интерфейс (слой ввода-вывода): разбирает команду, вызывает бизнес-логику (service)
 * и хранилище (store). С JSON-файлом команды и вывод — как у процедурной версии КТ2;
 * с ключом --db данные читаются из PostgreSQL и изменения сохраняются в БД (КТ4).
 */
public class App {
    private static final String USAGE = String.join("\n",
            "VR-тренировки персонала: «Проведение VR-тренировки сотрудника с оценкой результата» (КТ4).",
            "",
            "Запуск:  java -cp out ru.mirea.vrtraining.App <данные> [команда] [аргументы]",
            "  <данные>: --db (PostgreSQL, параметры в VR_DB_URL, VR_DB_USER, VR_DB_PASSWORD)",
            "            или путь к JSON-файлу, например data/sample_input.json",
            "Команды: demo (по умолчанию), score, rating, protocol <id попытки>,",
            "         history <id сотрудника>, assign <сотрудник> <сценарий> <инструктор> <ГГГГ-ММ-ДД>,",
            "         attempt <назначение> <ГГГГ-ММ-ДДTчч:мм> <длительность, с> [критерий=число ...] [--not-admitted]");

    private final TrainingRegistry registry;
    private final TrainingStore store;
    private final ScoreCalculator calculator = ScoreCalculator.standard();
    private final RatingService ratingService;
    private final ProtocolService protocolService;
    private final ProtocolFormatter textFormatter = new TextProtocolFormatter();
    private final ProtocolFormatter jsonFormatter = new JsonProtocolFormatter();
    private final PrintStream out;

    public App(TrainingStore store, TrainingRegistry registry, PrintStream out) {
        this.store = store;
        this.registry = registry;
        this.out = out;
        this.ratingService = new RatingService(registry, calculator);
        this.protocolService = new ProtocolService(registry, calculator);
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        System.exit(run(args, out));
    }

    /** Хранилище по первому аргументу: --db — PostgreSQL, иначе JSON-файл. */
    static TrainingStore openStore(String source) {
        if ("--db".equals(source)) {
            return new JdbcTrainingStore(DbConfig.fromEnvironment());
        }
        return new JsonFileStore(Path.of(source), Path.of("output"));
    }

    static int run(String[] args, PrintStream out) {
        if (args.length < 1) {
            out.println(USAGE);
            return 1;
        }
        TrainingStore store = openStore(args[0]);
        TrainingRegistry registry;
        try {
            registry = store.load();
        } catch (DataValidationException e) {
            out.println("Ошибки во входных данных:");
            e.getProblems().forEach(p -> out.println("  " + p));
            return 2;
        } catch (StoreException e) {
            out.println("Не удалось прочитать данные: " + e.getMessage());
            return 2;
        }
        App app = new App(store, registry, out);
        String command = args.length > 1 ? args[1] : "demo";
        try {
            return app.execute(command, Arrays.copyOfRange(args, Math.min(2, args.length), args.length));
        } catch (NumberFormatException e) {
            out.println(USAGE);
            return 1;
        } catch (IOException | StoreException e) {
            out.println("Ошибка сохранения: " + e.getMessage());
            return 4;
        }
    }

    int execute(String command, String[] a) throws IOException, StoreException {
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
                return printProtocol(Integer.parseInt(a[0]));
            case "history":
                if (a.length != 1) break;
                return printHistory(Integer.parseInt(a[0]));
            case "assign":
                if (a.length != 4) break;
                return assign(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), a[3]);
            case "attempt":
                if (a.length < 3) break;
                return attempt(a);
            default:
                break;
        }
        out.println(USAGE);
        return 1;
    }

    private void printScores() {
        out.println("Оценки попыток:");
        for (Attempt t : registry.getAttempts()) {
            out.println("  " + scoreLine(t));
        }
    }

    private String scoreLine(Attempt t) {
        EvaluationResult r = calculator.evaluate(t);
        return String.format("попытка %d: %3d б., %s%s", t.getId(), r.getScore(),
                r.isPassed() ? "зачтено" : "не зачтено", r.isCritical() ? " (критическая ошибка)" : "");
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

    /** Операция 5 для одной попытки: печать протокола; в БД протокол фиксируется один раз. */
    private int printProtocol(int attemptId) throws StoreException {
        Optional<Attempt> attempt = registry.findAttempt(attemptId);
        if (attempt.isEmpty()) {
            out.println("попытка " + attemptId + " не найдена");
            return 3;
        }
        Protocol protocol = protocolService.buildProtocol(attempt.get());
        out.println(textFormatter.format(protocol));
        int saved = store.saveProtocols(List.of(protocol));
        if (saved >= 0) {
            out.println(saved == 1 ? "Протокол сохранён: " + store.describe()
                    : "Протокол попытки " + attemptId + " уже был сохранён ранее и не изменён");
        }
        return 0;
    }

    private int printHistory(int employeeId) {
        Optional<Employee> employee = registry.findEmployee(employeeId);
        if (employee.isEmpty()) {
            out.println("сотрудник " + employeeId + " не найден");
            return 3;
        }
        List<ProtocolService.HistoryRow> history = protocolService.employeeHistory(employee.get());
        if (history.isEmpty()) {
            out.println("  попыток нет");
        }
        for (ProtocolService.HistoryRow r : history) {
            out.println(String.format("  %s  %-34s попытка %d: %3d б. %s", r.startedAt(), r.scenario(),
                    r.attemptNo(), r.score(), r.passed() ? "зачтено" : "не зачтено"));
        }
        return 0;
    }

    /** Операция 1: правила проверяет TrainingRegistry, запись выполняет хранилище. */
    private int assign(int employeeId, int scenarioId, int instructorId, String date) throws StoreException {
        TrainingRegistry.AssignmentRequest request;
        try {
            request = registry.checkAssignment(employeeId, scenarioId, instructorId, date, calculator);
        } catch (BusinessRuleException e) {
            out.println("Ошибка: " + e.getMessage());
            return 3;
        }
        Assignment a = store.saveAssignment(registry, request);
        out.println("Создано назначение: {'id': " + a.getId() + ", 'employee_id': " + employeeId
                + ", 'scenario_id': " + scenarioId + ", 'instructor_id': " + instructorId
                + ", 'planned_date': '" + a.getPlannedDate() + "'}");
        out.println("Обновлённые данные сохранены: " + store.describe());
        return 0;
    }

    /**
     * Операция 2: запись попытки и ошибок по критериям (аргументы «критерий=число»).
     * Сразу печатается оценка (операция 3), чтобы инструктор видел результат.
     */
    private int attempt(String[] a) throws StoreException {
        int assignmentId = Integer.parseInt(a[0]);
        int duration = Integer.parseInt(a[2]);
        boolean admitted = true;
        Map<Integer, Integer> errors = new LinkedHashMap<>();
        List<String> wrong = new ArrayList<>();
        for (String arg : Arrays.copyOfRange(a, 3, a.length)) {
            if ("--not-admitted".equals(arg)) {
                admitted = false;
                continue;
            }
            String[] kv = arg.split("=", -1);
            if (kv.length != 2) {
                wrong.add(arg);
                continue;
            }
            Integer previous = errors.put(Integer.parseInt(kv[0]), Integer.parseInt(kv[1]));
            if (previous != null) {
                out.println("Ошибка: критерий " + kv[0] + " указан дважды");
                return 3;
            }
        }
        if (!wrong.isEmpty()) {
            out.println("Ошибка: ожидается «критерий=число», получено: " + String.join(" ", wrong));
            return 1;
        }
        TrainingRegistry.AttemptRequest request;
        try {
            request = registry.checkAttempt(assignmentId, a[1], duration, admitted, errors, calculator);
        } catch (BusinessRuleException e) {
            out.println("Ошибка: " + e.getMessage());
            return 3;
        }
        Attempt t = store.saveAttempt(registry, request);
        out.println("Записана попытка №" + t.getAttemptNo() + " по назначению " + assignmentId
                + " (ошибок: " + t.getErrors().size() + ")");
        out.println("  " + scoreLine(t));
        out.println("Обновлённые данные сохранены: " + store.describe());
        return 0;
    }

    private void runDemo() throws IOException, StoreException {
        out.println("=== VR-тренировки: демонстрация ООП-реализации ===\n");
        printScores();
        out.println();
        List<Protocol> protocols = new ArrayList<>();
        for (Attempt t : registry.getAttempts()) {
            Protocol protocol = protocolService.buildProtocol(t);
            protocols.add(protocol);
            out.println(textFormatter.format(protocol));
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
        int saved = store.saveProtocols(protocols);
        if (saved >= 0) {
            out.println("Новых протоколов сохранено в БД: " + saved + " из " + protocols.size());
        }
    }
}
