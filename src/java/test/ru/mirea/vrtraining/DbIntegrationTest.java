package ru.mirea.vrtraining;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.mirea.vrtraining.io.JsonDataStore;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Criterion;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.ScoreCalculator;
import ru.mirea.vrtraining.service.TrainingRegistry;
import ru.mirea.vrtraining.store.DbConfig;
import ru.mirea.vrtraining.store.JdbcTrainingStore;
import ru.mirea.vrtraining.store.StoreException;

/**
 * Интеграционные тесты программы с PostgreSQL (КТ4), номера T01–T25 — как в tests/test_cases.md.
 * Работают на отдельной базе vr_training_test (схема db/schema.sql): перед каждым тестом база
 * возвращается в исходное состояние скриптом db/seed.sql, поэтому тесты не зависят друг от друга.
 * Параметры: VR_TEST_DB_URL, VR_DB_USER, VR_DB_PASSWORD; -Dvr.seed=путь к seed.sql.
 */
public class DbIntegrationTest {
    private static final String URL = env("VR_TEST_DB_URL", "jdbc:postgresql://localhost:5433/vr_training_test");
    private static final String USER = env("VR_DB_USER", DbConfig.DEFAULT_USER);
    private static final String PASSWORD = env("VR_DB_PASSWORD", "");
    private static final Path SEED = Path.of(System.getProperty("vr.seed", "../../db/seed.sql"));
    private static final Path DATA = Path.of("data/sample_input.json");
    private static final ScoreCalculator CALC = ScoreCalculator.standard();
    private static String seedSql;
    private static int failed;
    private static int total;

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        if (!URL.contains("test")) {
            System.out.println("Тесты очищают базу; имя тестовой базы должно содержать «test»: " + URL);
            System.exit(2);
        }
        if (!Files.isRegularFile(SEED) || !Files.isRegularFile(DATA)) {
            System.out.println("Запускайте из каталога src/java (нужны " + SEED + " и " + DATA + ")");
            System.exit(2);
        }
        seedSql = Files.readString(SEED, StandardCharsets.UTF_8);
        System.setProperty("vr.db.url", URL);       // App --db работает с тестовой базой
        System.setProperty("vr.db.user", USER);
        System.setProperty("vr.db.password", PASSWORD);

        System.out.println("Операция 1. Назначить VR-модуль");
        check("T01", "назначение сохраняется в БД и видно после перезапуска", DbIntegrationTest::assignPersists);
        check("T02", "неизвестный сотрудник: отказ, БД не меняется", DbIntegrationTest::assignUnknownEmployee);
        check("T03", "повторное открытое назначение: отказ, БД не меняется", DbIntegrationTest::assignDuplicateOpen);
        check("T04", "несуществующая дата 2026-02-30: отказ", DbIntegrationTest::assignBadDate);
        check("T05", "после зачёта сценарий можно назначить снова", DbIntegrationTest::assignAfterPass);
        check("T27", "два одновременных сеанса: второе открытое назначение отклонено", DbIntegrationTest::assignConcurrent);
        System.out.println("Операция 2. Записать попытку и ошибки");
        check("T06", "попытка с ошибкой сохраняется вместе с ошибкой", DbIntegrationTest::attemptPersists);
        check("T07", "граница лимита времени: 900 с без штрафа, 901 с — минус 2", DbIntegrationTest::attemptTimeBoundary);
        check("T08", "критерий чужого сценария: отказ, БД не меняется", DbIntegrationTest::attemptForeignCriterion);
        check("T09", "число нарушений 0 и повтор критерия: отказ", DbIntegrationTest::attemptBadCount);
        check("T10", "лимит попыток: третья принимается, четвёртая — нет", DbIntegrationTest::attemptLimit);
        check("T11", "после зачтённой попытки новая не принимается", DbIntegrationTest::attemptAfterPass);
        check("T12", "попытка раньше предыдущей и отрицательная длительность: отказ", DbIntegrationTest::attemptBadTime);
        check("T13", "транзакция: сбой на ошибках откатывает и саму попытку", DbIntegrationTest::attemptRollback);
        check("T14", "два одновременных сеанса: вторая запись того же номера отклонена", DbIntegrationTest::attemptConcurrent);
        check("T26", "граница числа нарушений: 100 принимается, 101 и 40000 — отказ", DbIntegrationTest::attemptCountBoundary);
        System.out.println("Операции 3, 4. Оценка и рейтинг");
        check("T15", "оценки из БД = оценки из JSON = расчёт SQL-запросом", DbIntegrationTest::scoresMatch);
        check("T16", "рейтинг из БД = рейтинг SQL-запросом; пустой сценарий", DbIntegrationTest::ratingMatches);
        System.out.println("Операции 5, 6. Протокол и история");
        check("T17", "протокол сохраняется один раз и не перезаписывается", DbIntegrationTest::protocolSavedOnce);
        check("T18", "протокол несуществующей попытки: отказ, БД не меняется", DbIntegrationTest::protocolUnknown);
        check("T19", "demo сохраняет все протоколы, повторный запуск — ни одного", DbIntegrationTest::demoSavesProtocols);
        check("T20", "история: хронология, неизвестный сотрудник, сотрудник без попыток", DbIntegrationTest::history);
        System.out.println("Ограничения схемы");
        check("T21", "CHECK: порог 101, пустое название, нулевой лимит отклоняются", DbIntegrationTest::checkConstraints);
        check("T22", "ON DELETE RESTRICT: сотрудник с назначениями, попытка с протоколом", DbIntegrationTest::restrictRules);
        check("T23", "ON DELETE CASCADE: назначение удаляется с попытками и ошибками", DbIntegrationTest::cascadeRules);
        check("T24", "UNIQUE и PK: номер попытки, критерий в попытке", DbIntegrationTest::uniqueRules);
        System.out.println("Подключение");
        check("T25", "нет сервера: понятное сообщение, код 2, пароль не выводится", DbIntegrationTest::noServer);
        System.out.println("\nВсего: " + total + ", провалено: " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ---------- инфраструктура ----------

    interface Check {
        void run() throws Exception;
    }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }

    private static void check(String id, String name, Check c) {
        total++;
        try {
            resetDatabase();
            c.run();
            System.out.println("  OK    " + id + "  " + name);
        } catch (Throwable e) {
            failed++;
            System.out.println("  FAIL  " + id + "  " + name + ": " + e.getMessage());
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    /** Восстановление данных: seed.sql (TRUNCATE ... RESTART IDENTITY и вставка примера) одним запросом. */
    private static void resetDatabase() throws SQLException {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute(seedSql);
        }
    }

    private static long count(String sql) throws SQLException {
        try (Connection c = connect(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static List<String> rows(String sql) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection c = connect(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            int n = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i <= n; i++) {
                    sb.append(i > 1 ? "|" : "").append(rs.getString(i));
                }
                out.add(sb.toString());
            }
        }
        return out;
    }

    /** Выполнить изменение и вернуть SQLSTATE ошибки (null — ошибки не было). */
    private static String sqlState(String sql) throws SQLException {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute(sql);
            return null;
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }

    private static String[] app(String... args) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        String[] full = new String[args.length + 1];
        full[0] = "--db";
        System.arraycopy(args, 0, full, 1, args.length);
        int rc = App.run(full, new PrintStream(buf, true, StandardCharsets.UTF_8));
        return new String[]{String.valueOf(rc), buf.toString(StandardCharsets.UTF_8)};
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void expectRc(String[] r, int rc, String text) {
        expect(r[0].equals(String.valueOf(rc)) && r[1].contains(text),
                "ожидался код " + rc + " и «" + text + "», получено " + r[0] + ": " + r[1].strip());
    }

    private static void expectCount(String sql, long expected) throws SQLException {
        long actual = count(sql);
        expect(actual == expected, sql + " = " + actual + ", ожидалось " + expected);
    }

    private static TrainingRegistry loadDb() throws Exception {
        return new JdbcTrainingStore(new DbConfig(URL, USER, PASSWORD)).load();
    }

    // ---------- операция 1 ----------

    private static void assignPersists() throws Exception {
        expectRc(app("assign", "4", "1", "1", "2026-12-18"), 0, "'id': 5");
        expect(rows("SELECT employee_id, scenario_id, instructor_id, planned_date FROM assignments WHERE id = 5")
                .equals(List.of("4|1|1|2026-12-18")), "строка назначения 5 не найдена");
        TrainingRegistry reloaded = loadDb();                // новый «запуск» программы
        expect(reloaded.findAssignment(5).map(a -> a.getEmployee().getId() == 4).orElse(false),
                "после перезагрузки назначение 5 не прочитано");
        expectRc(app("assign", "4", "2", "2", "2026-12-19"), 0, "'id': 6");   // id из последовательности
    }

    private static void assignUnknownEmployee() throws Exception {
        expectRc(app("assign", "99", "1", "1", "2026-12-18"), 3, "сотрудник 99 не найден");
        expectCount("SELECT count(*) FROM assignments", 4);
    }

    private static void assignDuplicateOpen() throws Exception {
        expectRc(app("assign", "5", "1", "1", "2026-12-18"), 3, "незавершённое назначение");
        expectCount("SELECT count(*) FROM assignments", 4);
    }

    private static void assignBadDate() throws Exception {
        expectRc(app("assign", "4", "1", "1", "2026-02-30"), 3, "неверная дата");
        expectCount("SELECT count(*) FROM assignments", 4);
    }

    private static void assignAfterPass() throws Exception {
        expectRc(app("assign", "1", "1", "1", "2026-12-18"), 0, "'id': 5");
        expectCount("SELECT count(*) FROM assignments WHERE employee_id = 1 AND scenario_id = 1", 2);
    }

    /** Два сеанса прочитали данные до назначения и оба назначают сотруднику 4 сценарий 1. */
    private static void assignConcurrent() throws Exception {
        JdbcTrainingStore store = new JdbcTrainingStore(new DbConfig(URL, USER, PASSWORD));
        TrainingRegistry first = store.load();
        TrainingRegistry second = store.load();
        TrainingRegistry.AssignmentRequest a = first.checkAssignment(4, 1, 1, "2026-12-18", CALC);
        TrainingRegistry.AssignmentRequest b = second.checkAssignment(4, 1, 2, "2026-12-19", CALC);
        store.saveAssignment(first, a);
        try {
            store.saveAssignment(second, b);
            throw new AssertionError("второе открытое назначение сохранено");
        } catch (StoreException e) {
            expect(e.getMessage().contains("изменены другим пользователем"), "неожиданное сообщение: " + e.getMessage());
        }
        expectCount("SELECT count(*) FROM assignments WHERE employee_id = 4 AND scenario_id = 1", 1);
        expect(second.findAssignment(5).isEmpty(), "объект в памяти изменён, хотя запись отклонена");
    }

    // ---------- операция 2 ----------

    private static void attemptPersists() throws Exception {
        String[] r = app("attempt", "4", "2026-12-18T10:00", "900", "3=1");
        expectRc(r, 0, "попытка 6:  90 б., зачтено");
        expect(r[1].contains("Записана попытка №2"), "номер попытки должен быть 2: " + r[1]);
        expect(rows("SELECT assignment_id, attempt_no, started_at, duration_sec, admitted FROM attempts WHERE id = 6")
                .equals(List.of("4|2|2026-12-18 10:00:00|900|t")), "строка попытки 6 неверна");
        expect(rows("SELECT criterion_id, count FROM attempt_errors WHERE attempt_id = 6").equals(List.of("3|1")),
                "ошибка попытки 6 не сохранена");
        Attempt t = loadDb().findAttempt(6).orElseThrow();
        expect(CALC.evaluate(t).getScore() == 90, "после перезагрузки балл должен быть 90");
    }

    private static void attemptTimeBoundary() throws Exception {
        expectRc(app("attempt", "4", "2026-12-18T10:00", "901"), 0, "попытка 6:  98 б., зачтено");
        resetDatabase();
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900"), 0, "попытка 6: 100 б., зачтено");
        resetDatabase();
        expectRc(app("attempt", "4", "2026-12-18T10:00", "0"), 0, "попытка 6: 100 б., зачтено");
    }

    private static void attemptForeignCriterion() throws Exception {
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "4=1"), 3, "не относится к сценарию");
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "77=1"), 3, "критерий 77 не найден");
        expectCount("SELECT count(*) FROM attempts", 5);
    }

    private static void attemptBadCount() throws Exception {
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "2=0"), 3, "от 1 до 100");
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "2=1", "2=2"), 3, "указан дважды");
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "2:1"), 1, "ожидается «критерий=число»");
        expectCount("SELECT count(*) FROM attempts", 5);
    }

    private static void attemptLimit() throws Exception {
        // назначение 4: сценарий 1, лимит 3, уже 1 незачтённая попытка
        expectRc(app("attempt", "4", "2026-12-18T10:00", "800", "1=1"), 0, "не зачтено (критическая ошибка)");
        expectRc(app("attempt", "4", "2026-12-19T10:00", "800", "1=1"), 0, "Записана попытка №3");
        expectRc(app("attempt", "4", "2026-12-20T10:00", "800"), 3, "исчерпан лимит попыток (3)");
        expectCount("SELECT count(*) FROM attempts WHERE assignment_id = 4", 3);
        expectRc(app("assign", "5", "1", "1", "2026-12-21"), 0, "'id': 5");   // закрыто лимитом — можно назначить снова
    }

    private static void attemptAfterPass() throws Exception {
        expectRc(app("attempt", "1", "2026-12-18T10:00", "800"), 3, "уже зачтена");
        expectCount("SELECT count(*) FROM attempts WHERE assignment_id = 1", 1);
    }

    private static void attemptBadTime() throws Exception {
        expectRc(app("attempt", "4", "2026-11-12T13:00", "800"), 3, "позже предыдущей");
        expectRc(app("attempt", "4", "2026-12-18T10:00", "-1"), 3, "не может быть отрицательной");
        expectRc(app("attempt", "4", "18.12.2026", "800"), 3, "неверное время начала");
        expectCount("SELECT count(*) FROM attempts", 5);
    }

    private static void attemptCountBoundary() throws Exception {
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "2=101"), 3, "от 1 до 100");
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "2=40000"), 3, "от 1 до 100");
        expectCount("SELECT count(*) FROM attempts", 5);
        expectRc(app("attempt", "4", "2026-12-18T10:00", "900", "2=100"), 0, "попытка 6:   0 б., не зачтено");
        expect("23514".equals(sqlState("INSERT INTO attempt_errors VALUES (6, 3, 101)")), "БД приняла 101 нарушение");
    }

    /** Ошибка по чужому критерию в обход проверки сервиса: триггер БД отклоняет, транзакция откатывается. */
    private static void attemptRollback() throws Exception {
        TrainingRegistry reg = loadDb();
        TrainingRegistry.AttemptRequest valid = reg.checkAttempt(4, "2026-12-18T10:00", 800, true,
                Map.of(2, 1), CALC);
        Map<Criterion, Integer> errors = new LinkedHashMap<>(valid.errors());
        errors.put(reg.findCriterion(4).orElseThrow(), 1);  // критерий сценария 2
        TrainingRegistry.AttemptRequest broken = new TrainingRegistry.AttemptRequest(valid.assignment(),
                valid.attemptNo(), valid.startedAt(), valid.durationSec(), true, errors);
        try {
            new JdbcTrainingStore(new DbConfig(URL, USER, PASSWORD)).saveAttempt(reg, broken);
            throw new AssertionError("ожидалась ошибка БД");
        } catch (StoreException e) {
            expect(e.getMessage().contains("изменения отменены") && e.getMessage().contains("не относится к сценарию"),
                    "неожиданное сообщение: " + e.getMessage());
        }
        expectCount("SELECT count(*) FROM attempts", 5);
        expectCount("SELECT count(*) FROM attempt_errors", 7);
        expect(reg.findAttempt(6).isEmpty() && valid.assignment().getAttempts().size() == 1,
                "объект в памяти изменён, хотя запись не удалась");
    }

    /** Два сеанса прочитали данные одновременно и записывают попытку №2 одного назначения. */
    private static void attemptConcurrent() throws Exception {
        JdbcTrainingStore store = new JdbcTrainingStore(new DbConfig(URL, USER, PASSWORD));
        TrainingRegistry first = store.load();
        TrainingRegistry second = store.load();
        TrainingRegistry.AttemptRequest a = first.checkAttempt(4, "2026-12-18T10:00", 800, true, Map.of(), CALC);
        TrainingRegistry.AttemptRequest b = second.checkAttempt(4, "2026-12-18T11:00", 700, true, Map.of(3, 1), CALC);
        store.saveAttempt(first, a);
        try {
            store.saveAttempt(second, b);
            throw new AssertionError("вторая запись попытки №2 должна быть отклонена");
        } catch (StoreException e) {
            expect(e.getMessage().contains("уникальность"), "неожиданное сообщение: " + e.getMessage());
        }
        expectCount("SELECT count(*) FROM attempts WHERE assignment_id = 4", 2);
        expectCount("SELECT count(*) FROM attempt_errors", 7);   // ошибка второй попытки тоже откатилась
    }

    // ---------- операции 3 и 4 ----------

    private static final String SQL_SCORES = """
            WITH p AS (SELECT e.attempt_id, sum(c.penalty * e.count) AS pen, bool_or(c.is_critical) AS crit
                         FROM attempt_errors e JOIN criteria c ON c.id = e.criterion_id GROUP BY e.attempt_id)
            SELECT t.id, greatest(0, 100 - coalesce(p.pen, 0)
                         - 2 * ceil(greatest(0, t.duration_sec - s.time_limit_sec) / 60.0)::int) AS score,
                   coalesce(p.crit, false) AS crit, s.pass_score
              FROM attempts t JOIN assignments a ON a.id = t.assignment_id JOIN scenarios s ON s.id = a.scenario_id
              LEFT JOIN p ON p.attempt_id = t.id ORDER BY t.id""";

    private static void scoresMatch() throws Exception {
        TrainingRegistry db = loadDb();
        TrainingRegistry json = new JsonDataStore().load(DATA);
        List<String> sql = rows(SQL_SCORES);
        expect(sql.size() == 5 && db.getAttempts().size() == 5, "ожидалось 5 попыток");
        for (int i = 0; i < 5; i++) {
            String[] s = sql.get(i).split("\\|");
            int id = Integer.parseInt(s[0]);
            EvaluationResult fromDb = CALC.evaluate(db.findAttempt(id).orElseThrow());
            EvaluationResult fromJson = CALC.evaluate(json.findAttempt(id).orElseThrow());
            boolean sqlPassed = s[2].equals("f") && Integer.parseInt(s[1]) >= Integer.parseInt(s[3]);
            expect(fromDb.getScore() == fromJson.getScore() && fromDb.getScore() == Integer.parseInt(s[1])
                            && fromDb.isPassed() == sqlPassed && fromJson.isPassed() == sqlPassed,
                    "попытка " + id + ": БД " + fromDb.getScore() + ", JSON " + fromJson.getScore() + ", SQL " + s[1]);
        }
        String[] r = app("score");
        String[] j = new String[2];
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        j[0] = String.valueOf(App.run(new String[]{DATA.toString(), "score"}, new PrintStream(buf, true, StandardCharsets.UTF_8)));
        j[1] = buf.toString(StandardCharsets.UTF_8);
        expect(r[1].equals(j[1]), "вывод score из БД и из JSON различается");
    }

    private static void ratingMatches() throws Exception {
        List<String> sql = rows("""
                WITH p AS (SELECT e.attempt_id, sum(c.penalty * e.count) AS pen, bool_or(c.is_critical) AS crit
                             FROM attempt_errors e JOIN criteria c ON c.id = e.criterion_id GROUP BY e.attempt_id),
                s AS (SELECT a.scenario_id, emp.full_name, t.duration_sec, sc.pass_score, coalesce(p.crit, false) AS crit,
                             greatest(0, 100 - coalesce(p.pen, 0)
                               - 2 * ceil(greatest(0, t.duration_sec - sc.time_limit_sec) / 60.0)::int) AS score
                        FROM attempts t JOIN assignments a ON a.id = t.assignment_id
                        JOIN scenarios sc ON sc.id = a.scenario_id JOIN employees emp ON emp.id = a.employee_id
                        LEFT JOIN p ON p.attempt_id = t.id),
                r AS (SELECT *, NOT crit AND score >= pass_score AS passed,
                             row_number() OVER (PARTITION BY scenario_id, full_name
                                 ORDER BY score DESC, (NOT crit AND score >= pass_score) DESC, duration_sec) AS best FROM s)
                SELECT scenario_id, full_name, score FROM r WHERE best = 1
                 ORDER BY scenario_id, score DESC, passed DESC, duration_sec""");
        String out = app("rating")[1];
        int from = 0;
        for (String row : sql) {
            String name = row.split("\\|")[1];
            int at = out.indexOf(name, from);
            expect(at >= 0, "порядок рейтинга расходится с SQL на строке " + row);
            from = at;
        }
        expect(out.contains("«Пожарная безопасность: эвакуация»:\n  попыток нет")
                || out.contains("«Пожарная безопасность: эвакуация»:\r\n  попыток нет"), "пустой сценарий 3 не выведен");
    }

    // ---------- операции 5 и 6 ----------

    private static void protocolSavedOnce() throws Exception {
        expectRc(app("protocol", "3"), 0, "Протокол сохранён");
        List<String> first = rows("SELECT attempt_id, created_at, score, result FROM protocols");
        expect(first.size() == 1 && first.get(0).startsWith("3|") && first.get(0).endsWith("|14|не зачтено"),
                "сохранён неверный протокол: " + first);
        Thread.sleep(1100);
        expectRc(app("protocol", "3"), 0, "уже был сохранён ранее");
        expect(rows("SELECT attempt_id, created_at, score, result FROM protocols").equals(first),
                "протокол перезаписан");
    }

    private static void protocolUnknown() throws Exception {
        expectRc(app("protocol", "99"), 3, "попытка 99 не найдена");
        expectCount("SELECT count(*) FROM protocols", 0);
    }

    private static void demoSavesProtocols() throws Exception {
        expectRc(app("demo"), 0, "Новых протоколов сохранено в БД: 5 из 5");
        expectCount("SELECT count(*) FROM protocols WHERE result = 'зачтено'", 3);
        expectRc(app("demo"), 0, "Новых протоколов сохранено в БД: 0 из 5");
    }

    private static void history() throws Exception {
        String[] r = app("history", "3");
        expect(r[0].equals("0") && r[1].indexOf("попытка 1:  14") < r[1].indexOf("попытка 2:  90")
                && r[1].indexOf("попытка 1:  14") >= 0, "история сотрудника 3 неверна: " + r[1]);
        expectRc(app("history", "99"), 3, "сотрудник 99 не найден");
        expectRc(app("history", "4"), 0, "попыток нет");                    // дефект D5
    }

    // ---------- ограничения схемы ----------

    private static void checkConstraints() throws Exception {
        expect("23514".equals(sqlState("INSERT INTO scenarios (title, pass_score, time_limit_sec, max_attempts) "
                + "VALUES ('Тест', 101, 600, 1)")), "порог 101 принят");
        expect("23514".equals(sqlState("INSERT INTO scenarios (title, pass_score, time_limit_sec, max_attempts) "
                + "VALUES ('  ', 50, 600, 1)")), "пустое название принято");
        expect("23514".equals(sqlState("INSERT INTO scenarios (title, pass_score, time_limit_sec, max_attempts) "
                + "VALUES ('Тест', 50, 0, 1)")), "нулевой лимит времени принят");
        expect("23502".equals(sqlState("INSERT INTO employees (full_name, hire_date, department_id) "
                + "VALUES ('Тест Т. Т.', '2026-01-01', 1)")), "сотрудник без должности принят");
        expect(sqlState("INSERT INTO scenarios (title, pass_score, time_limit_sec, max_attempts) "
                + "VALUES ('Граница', 100, 1, 1)") == null, "граничные значения 100, 1, 1 должны приниматься");
    }

    /** ON DELETE RESTRICT сообщает SQLSTATE 23001 (restrict_violation), а не 23503, как NO ACTION (дефект D1). */
    private static void restrictRules() throws Exception {
        expect("23001".equals(sqlState("DELETE FROM employees WHERE id = 1")), "сотрудник с назначением удалён");
        expect("23001".equals(sqlState("DELETE FROM departments WHERE id = 1")), "подразделение с сотрудниками удалено");
        expect("23001".equals(sqlState("DELETE FROM criteria WHERE id = 3")), "критерий с ошибками удалён");
        app("protocol", "1");
        expect("23001".equals(sqlState("DELETE FROM attempts WHERE id = 1")), "попытка с протоколом удалена");
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("DELETE FROM employees WHERE id = 1");
            throw new AssertionError("сотрудник с назначением удалён");
        } catch (SQLException e) {
            String text = JdbcTrainingStore.describe(e);
            expect(text.startsWith("нарушена ссылочная целостность"), "ошибка RESTRICT не распознана: " + text);
        }
        expect(sqlState("DELETE FROM employees WHERE id = 4") == null, "сотрудник без назначений должен удаляться");
    }

    private static void cascadeRules() throws Exception {
        expect(sqlState("DELETE FROM assignments WHERE id = 3") == null, "назначение 3 не удалено");
        expectCount("SELECT count(*) FROM attempts WHERE id IN (3, 4)", 0);
        expectCount("SELECT count(*) FROM attempt_errors WHERE attempt_id IN (3, 4)", 0);
        expectCount("SELECT count(*) FROM attempts", 3);
        expect(sqlState("DELETE FROM scenarios WHERE id = 3") == null, "сценарий без назначений не удалён");
        expectCount("SELECT count(*) FROM criteria WHERE scenario_id = 3", 0);
    }

    private static void uniqueRules() throws Exception {
        expect("23505".equals(sqlState("INSERT INTO attempts (assignment_id, attempt_no, started_at, duration_sec) "
                + "VALUES (3, 2, '2026-12-18 10:00', 100)")), "повтор номера попытки принят");
        expect("23505".equals(sqlState("INSERT INTO attempt_errors VALUES (3, 4, 1)")), "повтор критерия в попытке принят");
        expect("23514".equals(sqlState("INSERT INTO attempt_errors VALUES (1, 4, 1)")), "триггер: чужой критерий принят");
        expect("23505".equals(sqlState("INSERT INTO criteria (scenario_id, name, penalty) "
                + "SELECT scenario_id, name, 1 FROM criteria WHERE id = 1")), "повтор названия критерия принят");
    }

    // ---------- подключение ----------

    private static void noServer() throws Exception {
        String url = System.getProperty("vr.db.url");
        String password = System.getProperty("vr.db.password");
        System.setProperty("vr.db.url", "jdbc:postgresql://localhost:1/vr_training_test?connectTimeout=3");
        System.setProperty("vr.db.password", "секрет-не-печатать");
        try {
            String[] r = app("score");
            expectRc(r, 2, "Не удалось прочитать данные: БД jdbc:postgresql://localhost:1/");   // дефект D4
            expectRc(r, 2, "нет соединения с сервером");
            expect(!r[1].contains("секрет-не-печатать"), "пароль попал в вывод");
        } finally {
            System.setProperty("vr.db.url", url);
            System.setProperty("vr.db.password", password);
        }
    }
}
