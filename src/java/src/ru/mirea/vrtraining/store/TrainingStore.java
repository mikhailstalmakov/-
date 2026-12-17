package ru.mirea.vrtraining.store;

import java.util.List;

import ru.mirea.vrtraining.io.DataValidationException;
import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.service.TrainingRegistry;
import ru.mirea.vrtraining.service.TrainingRegistry.AssignmentRequest;
import ru.mirea.vrtraining.service.TrainingRegistry.AttemptRequest;

/**
 * Постоянное хранилище данных процесса. Слой данных отделён от бизнес-логики (service: правила
 * проверяет TrainingRegistry) и от консольного ввода (App). Реализации: JdbcTrainingStore (PostgreSQL)
 * и JsonFileStore (JSON-файл КТ2–КТ3). Объект в памяти меняется только после успешной записи.
 */
public interface TrainingStore {

    /** Прочитать все таблицы и построить объектную модель. */
    TrainingRegistry load() throws StoreException, DataValidationException;

    /** Сохранить проверенное назначение (операция 1) и добавить его в registry с выданным id. */
    Assignment saveAssignment(TrainingRegistry registry, AssignmentRequest request) throws StoreException;

    /** Сохранить проверенную попытку вместе с ошибками (операция 2) атомарно и добавить её в registry. */
    Attempt saveAttempt(TrainingRegistry registry, AttemptRequest request) throws StoreException;

    /**
     * Сохранить протоколы (операция 5). Уже сохранённый протокол не перезаписывается: это документ.
     * Возвращает число новых протоколов или -1, если хранилище протоколы не хранит.
     */
    int saveProtocols(List<Protocol> protocols) throws StoreException;

    /** Где лежат данные — для сообщений пользователю (без пароля). */
    String describe();
}
