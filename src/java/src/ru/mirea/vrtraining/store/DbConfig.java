package ru.mirea.vrtraining.store;

/**
 * Параметры подключения к PostgreSQL. Берутся из переменных окружения VR_DB_URL, VR_DB_USER,
 * VR_DB_PASSWORD (или системных свойств vr.db.url, vr.db.user, vr.db.password); паролей в коде нет.
 * По умолчанию — локальный сервер из README: jdbc:postgresql://localhost:5433/vr_training, пользователь vr.
 */
public record DbConfig(String url, String user, String password) {
    public static final String DEFAULT_URL = "jdbc:postgresql://localhost:5433/vr_training";
    public static final String DEFAULT_USER = "vr";

    public static DbConfig fromEnvironment() {
        return new DbConfig(setting("vr.db.url", "VR_DB_URL", DEFAULT_URL),
                setting("vr.db.user", "VR_DB_USER", DEFAULT_USER),
                setting("vr.db.password", "VR_DB_PASSWORD", ""));
    }

    private static String setting(String property, String env, String fallback) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(env);
        }
        return value == null || value.isBlank() ? fallback : value;
    }

    /** Пароль в сообщения и логи не попадает. */
    @Override
    public String toString() {
        return url + " (пользователь " + user + ")";
    }
}
