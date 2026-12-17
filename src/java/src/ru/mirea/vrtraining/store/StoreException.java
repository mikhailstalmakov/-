package ru.mirea.vrtraining.store;

/** Ошибка хранилища: нет соединения с БД, нарушено ограничение схемы, не удалось записать файл. */
public class StoreException extends Exception {
    public StoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
