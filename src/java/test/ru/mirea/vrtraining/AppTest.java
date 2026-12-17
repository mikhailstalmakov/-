package ru.mirea.vrtraining;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import ru.mirea.vrtraining.io.DataValidationException;
import ru.mirea.vrtraining.io.JsonDataStore;
import ru.mirea.vrtraining.io.JsonParser;
import ru.mirea.vrtraining.io.JsonWriter;
import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Scenario;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.service.AssignmentException;
import ru.mirea.vrtraining.service.RatingService;
import ru.mirea.vrtraining.service.TrainingRegistry;
import ru.mirea.vrtraining.util.MergeSorter;

/**
 * Тесты без сторонних библиотек (JUnit не подключён, чтобы сборка шла одной командой javac).
 * Те же проверки, что в src/test_vr_training.py процедурной версии.
 */
public class AppTest {
    /** Путь к примеру: по умолчанию относительно src/java, можно задать -Dvr.data=путь. */
    private static final Path DATA = Path.of(System.getProperty("vr.data", "data/sample_input.json"));
    private static int failed;
    private static int total;

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        if (!Files.isRegularFile(DATA)) {
            System.out.println("Не найден " + DATA.toAbsolutePath() + ": запускайте тесты из каталога src/java "
                    + "или укажите путь: java -Dvr.data=<путь к sample_input.json> -cp out ru.mirea.vrtraining.AppTest");
            System.exit(2);
        }
        check("оценки совпадают с таблицей 6 отчёта", AppTest::scoresMatchReport);
        check("сортировка слиянием устойчива", AppTest::mergeSortIsStable);
        check("пустой и одноэлементный список", AppTest::mergeSortEdgeCases);
        check("порядок рейтинга", AppTest::ratingOrder);
        check("повторное открытое назначение запрещено", AppTest::duplicateAssignmentRejected);
        check("неизвестный сотрудник даёт ошибку", AppTest::unknownEmployeeRejected);
        check("критическая ошибка проваливает попытку", AppTest::criticalFails);
        check("команда score печатает заголовок и 5 строк оценок", AppTest::scoreCommandOutput);
        check("рейтинг: при равных балле и времени выбирается зачтённая попытка (ревью №1)", AppTest::ratingPrefersPassed);
        check("history для неизвестного сотрудника: сообщение и код 3 (ревью №5)", AppTest::historyUnknownEmployee);
        check("проверка входных данных: поля, типы, повтор id, диапазоны, таблицы (ревью №2)", AppTest::inputValidation);
        check("ошибка по критерию чужого сценария отклоняется (ревью №3)", AppTest::foreignCriterionRejected);
        check("инварианты модели: номер и лимит попыток, повтор критерия (ревью №4)", AppTest::modelInvariants);
        check("выгрузка протоколов воспроизводима при фиксированном времени (ревью №6)", AppTest::reproducibleExport);
        check("нет файла данных: одно понятное сообщение и код 2 (дефект D4)", AppTest::missingFile);
        check("история сотрудника без попыток: «попыток нет» (дефект D5)", AppTest::historyWithoutAttempts);
        System.out.println("\nВсего: " + total + ", провалено: " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    interface Check {
        void run() throws Exception;
    }

    private static void check(String name, Check c) {
        total++;
        try {
            c.run();
            System.out.println("OK    " + name);
        } catch (Throwable e) {
            failed++;
            System.out.println("FAIL  " + name + ": " + e.getMessage());
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static TrainingRegistry load() throws Exception {
        return new JsonDataStore().load(DATA);
    }

    /** Копия примера, изменённая функцией change, во временном файле. */
    @SuppressWarnings("unchecked")
    private static Path modifiedData(Consumer<Map<String, Object>> change) throws Exception {
        Map<String, Object> root = (Map<String, Object>) JsonParser.parse(Files.readString(DATA, StandardCharsets.UTF_8));
        change.accept(root);
        Path tmp = Files.createTempFile("vr-test", ".json");
        tmp.toFile().deleteOnExit();
        Files.writeString(tmp, JsonWriter.write(root), StandardCharsets.UTF_8);
        return tmp;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> table(Map<String, Object> root, String name) {
        return (List<Object>) root.get(name);
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        for (int k = 0; k < kv.length; k += 2) {
            m.put((String) kv[k], kv[k + 1]);
        }
        return m;
    }

    private static String runApp(String... args) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int rc = App.run(args, new PrintStream(buf, true, StandardCharsets.UTF_8));
        return rc + "\n" + buf.toString(StandardCharsets.UTF_8);
    }

    private static void missingFile() {
        String text = runApp("нет_такого_файла.json", "score");
        assertTrue(text.strip().equals("2\nНе удалось прочитать данные: файл не найден: нет_такого_файла.json"), text);
    }

    private static void historyWithoutAttempts() {
        String text = runApp(DATA.toString(), "history", "4");
        assertTrue(text.equals("0\n  попыток нет" + System.lineSeparator()), text);
    }

    private static void scoresMatchReport() throws Exception {
        TrainingRegistry reg = load();
        ScoreCalculator calc = ScoreCalculator.standard();
        Map<Integer, int[]> expected = Map.of(1, new int[]{90, 1}, 2, new int[]{90, 1}, 3, new int[]{14, 0},
                4, new int[]{90, 1}, 5, new int[]{58, 0});
        for (Map.Entry<Integer, int[]> e : expected.entrySet()) {
            EvaluationResult r = calc.evaluate(reg.findAttempt(e.getKey()).orElseThrow());
            assertTrue(r.getScore() == e.getValue()[0] && r.isPassed() == (e.getValue()[1] == 1),
                    "попытка " + e.getKey() + ": " + r.getScore());
        }
    }

    private static void mergeSortIsStable() {
        List<String[]> items = new ArrayList<>(List.of(new String[]{"b", "2"}, new String[]{"a", "1"},
                new String[]{"c", "2"}, new String[]{"d", "0"}));
        List<String[]> sorted = new MergeSorter<String[]>().sort(items, Comparator.comparing((String[] x) -> x[1]));
        String order = sorted.stream().map(x -> x[0]).reduce("", String::concat);
        assertTrue(order.equals("dabc"), order);
    }

    private static void mergeSortEdgeCases() {
        MergeSorter<Integer> s = new MergeSorter<>();
        assertTrue(s.sort(List.of(), Comparator.naturalOrder()).isEmpty(), "пустой");
        assertTrue(s.sort(List.of(5), Comparator.naturalOrder()).equals(List.of(5)), "один");
    }

    private static void ratingOrder() throws Exception {
        TrainingRegistry reg = load();
        Scenario sc = reg.findScenario(2).orElseThrow();
        List<RatingService.RatingRow> rating = new RatingService(reg, ScoreCalculator.standard()).buildRating(sc);
        assertTrue(rating.size() == 2 && rating.get(0).employee().equals("Петров Пётр Петрович")
                && rating.get(1).employee().equals("Сидорова Анна Олеговна"), rating.toString());
    }

    private static void duplicateAssignmentRejected() throws Exception {
        TrainingRegistry reg = load();
        ScoreCalculator calc = ScoreCalculator.standard();
        try {
            reg.assignModule(5, 1, 1, "2026-12-05", calc);
            throw new AssertionError("ожидалось исключение");
        } catch (AssignmentException expected) {
            // ок
        }
        assertTrue(reg.assignModule(4, 1, 1, "2026-12-05", calc).getId() == 5, "новый id");
    }

    private static void unknownEmployeeRejected() throws Exception {
        try {
            load().assignModule(99, 1, 1, "2026-12-05", ScoreCalculator.standard());
            throw new AssertionError("ожидалось исключение");
        } catch (AssignmentException e) {
            assertTrue(e.getMessage().equals("сотрудник 99 не найден"), e.getMessage());
        }
    }

    private static void criticalFails() throws Exception {
        EvaluationResult r = ScoreCalculator.standard().evaluate(load().findAttempt(3).orElseThrow());
        assertTrue(r.isCritical() && !r.isPassed(), "попытка 3");
    }

    private static void scoreCommandOutput() throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int rc = App.run(new String[]{DATA.toString(), "score"}, new PrintStream(buf, true, StandardCharsets.UTF_8));
        String text = buf.toString(StandardCharsets.UTF_8);
        assertTrue(rc == 0 && text.lines().count() == 1 + 5, text);           // заголовок + 5 попыток
        assertTrue(text.startsWith("Оценки попыток:"), text);
        assertTrue(text.contains("попытка 3:  14 б., не зачтено (критическая ошибка)"), text);
    }

    /**
     * Сценарий из ревью: незачтённая попытка (критическая ошибка) с тем же баллом и временем стоит в списке
     * раньше зачтённой. Незачтённая — попытка №1, зачтённая — №2 (попытки после зачёта запрещены проверкой данных).
     */
    @SuppressWarnings("unchecked")
    private static void ratingPrefersPassed() throws Exception {
        Path data = modifiedData(root -> {
            table(root, "criteria").add(row("id", 8, "scenario_id", 1, "name", "Тест: критический", "penalty", 10,
                    "is_critical", true));
            ((Map<String, Object>) table(root, "attempts").get(0)).put("attempt_no", 2);
            table(root, "attempts").add(0, row("id", 6, "assignment_id", 1, "attempt_no", 1,
                    "started_at", "2026-11-10T09:00", "duration_sec", 840, "admitted", true));
            table(root, "attempt_errors").add(row("attempt_id", 6, "criterion_id", 8, "count", 1));
        });
        TrainingRegistry reg = new JsonDataStore().load(data);
        EvaluationResult r6 = ScoreCalculator.standard().evaluate(reg.findAttempt(6).orElseThrow());
        assertTrue(r6.getScore() == 90 && !r6.isPassed(), "подготовка: попытка 6 — 90 б., не зачтено");
        RatingService.RatingRow first = new RatingService(reg, ScoreCalculator.standard())
                .buildRating(reg.findScenario(1).orElseThrow()).get(0);
        assertTrue(first.attemptNo() == 2 && first.passed(), first.toString());
    }

    private static void historyUnknownEmployee() {
        String text = runApp(DATA.toString(), "history", "99");
        assertTrue(text.equals("3\nсотрудник 99 не найден" + System.lineSeparator()), text);
    }

    /** Загрузка изменённых данных должна завершиться DataValidationException с указанной проблемой. */
    private static void expectProblem(Consumer<Map<String, Object>> change, String expected) throws Exception {
        try {
            new JsonDataStore().load(modifiedData(change));
        } catch (DataValidationException e) {
            assertTrue(e.getProblems().contains(expected), "ожидалось «" + expected + "», получено " + e.getProblems());
            return;
        }
        throw new AssertionError("данные приняты без ошибки, ожидалось «" + expected + "»");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> first(Map<String, Object> root, String name) {
        return (Map<String, Object>) table(root, name).get(0);
    }

    private static void inputValidation() throws Exception {
        expectProblem(root -> first(root, "employees").remove("id"),
                "employees[1]: поле id отсутствует или не целое число");
        expectProblem(root -> first(root, "employees").remove("full_name"),
                "employees[1]: поле full_name отсутствует или не непустая строка");
        expectProblem(root -> table(root, "employees").add(row("id", 1, "full_name", "Подменённый Сотрудник",
                "department_id", 1, "position_id", 1, "hire_date", "2020-01-01")), "employees[6]: повтор id 1");
        expectProblem(root -> first(root, "scenarios").put("pass_score", 150),
                "scenarios[1]: сценарий 1: порог зачёта должен быть от 0 до 100: 150");
        expectProblem(root -> first(root, "criteria").put("penalty", -5),
                "criteria[1]: штраф критерия 1 не может быть отрицательным: -5");
        expectProblem(root -> first(root, "attempts").put("duration_sec", -1),
                "attempts[1]: попытка 1: номер должен быть положительным, длительность — неотрицательной, "
                        + "время начала — заданным");
        expectProblem(root -> first(root, "departments").put("id", 0),
                "departments[1]: id должен быть положительным, получено 0");
        expectProblem(root -> root.remove("instructors"), "нет таблицы instructors");
    }

    private static void foreignCriterionRejected() throws Exception {
        // попытка 1 относится к сценарию 1, критерий 4 — к сценарию 2
        expectProblem(root -> table(root, "attempt_errors").add(row("attempt_id", 1, "criterion_id", 4, "count", 1)),
                "attempt_errors[8]: попытка 1: критерий 4 не относится к сценарию 1");
    }

    private static void modelInvariants() throws Exception {
        TrainingRegistry reg = load();
        Assignment a = reg.findAssignment(4).orElseThrow();       // сценарий 1, лимит 3, одна попытка №1
        expectThrows(() -> a.addAttempt(100, 1, java.time.LocalDateTime.now(), 600, true), "попытка №1 уже есть");
        a.addAttempt(101, 2, java.time.LocalDateTime.now(), 600, true);
        a.addAttempt(102, 3, java.time.LocalDateTime.now(), 600, true);
        expectThrows(() -> a.addAttempt(103, 4, java.time.LocalDateTime.now(), 600, true), "исчерпан лимит попыток");
        Attempt t = reg.findAttempt(1).orElseThrow();
        expectThrows(() -> t.recordError(reg.findCriterion(3).orElseThrow(), 1), "критерий 3 уже записан");
        expectThrows(() -> t.recordError(reg.findCriterion(4).orElseThrow(), 1), "не относится к сценарию");
        expectThrows(() -> reg.addScenario(new Scenario(1, "Повтор", 70, 600, 3)), "scenarios: повтор id 1");
    }

    private static void expectThrows(Runnable action, String fragment) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains(fragment), "ожидалось «" + fragment + "», получено «" + e.getMessage() + "»");
            return;
        }
        throw new AssertionError("исключения нет, ожидалось «" + fragment + "»");
    }

    private static void reproducibleExport() throws Exception {
        java.time.Clock fixed = java.time.Clock.fixed(java.time.Instant.parse("2026-12-17T09:00:00Z"),
                java.time.ZoneOffset.UTC);
        Path dir = Files.createTempDirectory("vr-export");
        dir.toFile().deleteOnExit();
        String[] texts = new String[2];
        for (int k = 0; k < 2; k++) {
            TrainingRegistry reg = load();
            Path file = new ru.mirea.vrtraining.service.ProtocolService(reg, ScoreCalculator.standard(), fixed)
                    .exportProtocols(dir, "run" + k + ".json", new ru.mirea.vrtraining.format.JsonProtocolFormatter());
            file.toFile().deleteOnExit();
            texts[k] = Files.readString(file, StandardCharsets.UTF_8);
        }
        assertTrue(texts[0].equals(texts[1]), "выгрузки различаются");
        assertTrue(texts[0].contains("2026-12-17"), "в created_at нет фиксированной даты");
    }
}
