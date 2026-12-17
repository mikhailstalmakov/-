package ru.mirea.vrtraining.store;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.mirea.vrtraining.io.DataValidationException;
import ru.mirea.vrtraining.io.JsonDataStore;
import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Criterion;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.service.TrainingRegistry;
import ru.mirea.vrtraining.service.TrainingRegistry.AssignmentRequest;
import ru.mirea.vrtraining.service.TrainingRegistry.AttemptRequest;

/**
 * Хранилище в PostgreSQL через JDBC (схема db/schema.sql). Все запросы с данными пользователя —
 * параметризованные (PreparedStatement); изменения нескольких таблиц выполняются в транзакции.
 */
public class JdbcTrainingStore implements TrainingStore {

    /** Таблицы в порядке зависимостей и порядок строк — как в JSON-файле КТ2. Имена — константы, не ввод. */
    private static final String[][] TABLES = {
            {"departments", "id"}, {"positions", "id"}, {"employees", "id"}, {"instructors", "id"},
            {"scenarios", "id"}, {"criteria", "id"}, {"assignments", "id"}, {"attempts", "id"},
            {"attempt_errors", "attempt_id, criterion_id"},
    };

    private final DbConfig config;

    public JdbcTrainingStore(DbConfig config) {
        this.config = config;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(config.url(), config.user(), config.password());
    }

    @Override
    public TrainingRegistry load() throws StoreException, DataValidationException {
        Map<String, Object> root = new LinkedHashMap<>();
        try (Connection c = connect()) {
            c.setReadOnly(true);
            for (String[] t : TABLES) {
                root.put(t[0], readTable(c, t[0], t[1]));
            }
        } catch (SQLException e) {
            throw new StoreException("не удалось прочитать данные из БД " + config + ": " + describe(e), e);
        }
        return new JsonDataStore().build(root);
    }

    /** Строки таблицы в виде «столбец → значение» с теми же типами, что даёт JsonParser. */
    private static List<Object> readTable(Connection c, String table, String orderBy) throws SQLException {
        List<Object> rows = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM " + table + " ORDER BY " + orderBy)) {
            ResultSetMetaData md = rs.getMetaData();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= md.getColumnCount(); i++) {
                    row.put(md.getColumnName(i), toJsonValue(rs.getObject(i)));
                }
                rows.add(row);
            }
        }
        return rows;
    }

    private static Object toJsonValue(Object v) {
        if (v instanceof Integer || v instanceof Short) {
            return ((Number) v).longValue();
        }
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (v instanceof Timestamp ts) {
            return ts.toLocalDateTime().toString();
        }
        return v;                                   // String, Boolean, null
    }

    /**
     * Правило «не больше одного открытого назначения на сценарий» проверяет TrainingRegistry по данным,
     * прочитанным при запуске. Чтобы два сеанса не создали два назначения одновременно (дефект D3),
     * запись сотрудника блокируется до конца транзакции и сверяется число его назначений на сценарий:
     * если в БД их больше, чем знает этот сеанс, данные устарели и запись отменяется.
     */
    @Override
    public Assignment saveAssignment(TrainingRegistry registry, AssignmentRequest r) throws StoreException {
        long known = registry.getAssignments().stream()
                .filter(a -> a.getEmployee() == r.employee() && a.getScenario() == r.scenario()).count();
        int id;
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("SELECT id FROM employees WHERE id = ? FOR UPDATE")) {
                    ps.setInt(1, r.employee().getId());
                    ps.executeQuery().close();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT count(*) FROM assignments WHERE employee_id = ? AND scenario_id = ?")) {
                    ps.setInt(1, r.employee().getId());
                    ps.setInt(2, r.scenario().getId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        if (rs.getLong(1) != known) {
                            c.rollback();
                            throw new StoreException("назначение не сохранено: данные изменены другим пользователем "
                                    + "(у сотрудника появилось назначение на этот сценарий), повторите команду", null);
                        }
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO assignments "
                        + "(employee_id, scenario_id, instructor_id, planned_date) VALUES (?, ?, ?, ?) RETURNING id")) {
                    ps.setInt(1, r.employee().getId());
                    ps.setInt(2, r.scenario().getId());
                    ps.setInt(3, r.instructor().getId());
                    ps.setObject(4, r.plannedDate());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        id = rs.getInt(1);
                    }
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new StoreException("назначение не сохранено: " + describe(e), e);
        }
        return registry.addCreated(id, r);
    }

    @Override
    public Attempt saveAttempt(TrainingRegistry registry, AttemptRequest r) throws StoreException {
        int attemptId;
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO attempts "
                        + "(assignment_id, attempt_no, started_at, duration_sec, admitted) VALUES (?, ?, ?, ?, ?) RETURNING id")) {
                    ps.setInt(1, r.assignment().getId());
                    ps.setInt(2, r.attemptNo());
                    ps.setObject(3, r.startedAt());
                    ps.setInt(4, r.durationSec());
                    ps.setBoolean(5, r.admitted());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        attemptId = rs.getInt(1);
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO attempt_errors (attempt_id, criterion_id, count) VALUES (?, ?, ?)")) {
                    for (Map.Entry<Criterion, Integer> e : r.errors().entrySet()) {
                        ps.setInt(1, attemptId);
                        ps.setInt(2, e.getKey().getId());
                        ps.setInt(3, e.getValue());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();                       // попытка без своих ошибок не должна остаться в БД
                throw e;
            }
        } catch (SQLException e) {
            throw new StoreException("попытка не сохранена, изменения отменены: " + describe(e), e);
        }
        return registry.addCreated(attemptId, r);
    }

    @Override
    public int saveProtocols(List<Protocol> protocols) throws StoreException {
        String sql = "INSERT INTO protocols (attempt_id, created_at, score, result) VALUES (?, ?, ?, ?) "
                + "ON CONFLICT (attempt_id) DO NOTHING";
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                int saved = 0;
                for (Protocol p : protocols) {
                    ps.setInt(1, p.getAttempt().getId());
                    ps.setObject(2, p.getCreatedAt().withNano(0));
                    ps.setInt(3, p.getResult().getScore());
                    ps.setString(4, p.getResultText());
                    saved += ps.executeUpdate();
                }
                c.commit();
                return saved;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new StoreException("протоколы не сохранены: " + describe(e), e);
        }
    }

    @Override
    public String describe() {
        return "БД PostgreSQL " + config;
    }

    /** Понятное описание ошибки СУБД по коду SQLSTATE (первая строка сообщения сервера). */
    public static String describe(SQLException e) {
        if (e.getNextException() != null) {
            e = e.getNextException();               // в пакетной вставке причина лежит во вложенном исключении
        }
        String state = e.getSQLState() == null ? "" : e.getSQLState();
        String message = e.getMessage() == null ? "" : e.getMessage().lines().findFirst().orElse("");
        message = message.replaceFirst("^ERROR: |^ОШИБКА: ", "");
        if (state.startsWith("08")) {
            return "нет соединения с сервером (" + message + "). Запущен ли PostgreSQL, верны ли VR_DB_URL и VR_DB_USER?";
        }
        if (message.startsWith("No suitable driver")) {
            return "не найден драйвер PostgreSQL: добавьте lib/postgresql-42.7.11.jar в -cp (см. README)";
        }
        return switch (state) {
            case "23505" -> "нарушена уникальность — " + message;
            case "23503", "23001" -> "нарушена ссылочная целостность — " + message;   // 23001: ON DELETE RESTRICT
            case "23514" -> "нарушено ограничение — " + message;
            case "23502" -> "не заполнено обязательное поле — " + message;
            default -> message + (state.isEmpty() ? "" : " [SQLSTATE " + state + "]");
        };
    }
}
