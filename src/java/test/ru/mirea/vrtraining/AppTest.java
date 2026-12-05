package ru.mirea.vrtraining;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import ru.mirea.vrtraining.io.JsonDataStore;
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
    private static final Path DATA = Path.of("data", "sample_input.json");
    private static int failed;
    private static int total;

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        check("оценки совпадают с таблицей 6 отчёта", AppTest::scoresMatchReport);
        check("сортировка слиянием устойчива", AppTest::mergeSortIsStable);
        check("пустой и одноэлементный список", AppTest::mergeSortEdgeCases);
        check("порядок рейтинга", AppTest::ratingOrder);
        check("повторное открытое назначение запрещено", AppTest::duplicateAssignmentRejected);
        check("неизвестный сотрудник даёт ошибку", AppTest::unknownEmployeeRejected);
        check("критическая ошибка проваливает попытку", AppTest::criticalFails);
        check("команда score печатает 5 строк", AppTest::scoreCommandOutput);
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
        assertTrue(rc == 0 && text.lines().count() == 6, text);
        assertTrue(text.contains("попытка 3:  14 б., не зачтено (критическая ошибка)"), text);
    }
}
