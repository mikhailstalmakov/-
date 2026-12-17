package ru.mirea.vrtraining.store;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

import ru.mirea.vrtraining.io.DataValidationException;
import ru.mirea.vrtraining.io.JsonDataStore;
import ru.mirea.vrtraining.model.Assignment;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.service.TrainingRegistry;
import ru.mirea.vrtraining.service.TrainingRegistry.AssignmentRequest;
import ru.mirea.vrtraining.service.TrainingRegistry.AttemptRequest;

/**
 * Файловое хранилище КТ2–КТ3: исходный JSON не меняется, изменённые данные пишутся в output/.
 * Оставлено для сверки с процедурной версией на Python и для работы без СУБД.
 */
public class JsonFileStore implements TrainingStore {
    private final Path source;
    private final Path outDir;
    private final JsonDataStore json = new JsonDataStore();
    private Path lastSaved;

    public JsonFileStore(Path source, Path outDir) {
        this.source = source;
        this.outDir = outDir;
    }

    @Override
    public TrainingRegistry load() throws StoreException, DataValidationException {
        try {
            return json.load(source);
        } catch (NoSuchFileException e) {
            throw new StoreException("файл не найден: " + source, e);
        } catch (IOException | RuntimeException e) {
            throw new StoreException(source + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Assignment saveAssignment(TrainingRegistry registry, AssignmentRequest request) throws StoreException {
        Assignment a = registry.addCreated(registry.nextAssignmentId(), request);
        write(registry, "data_after_assign.json");
        return a;
    }

    @Override
    public Attempt saveAttempt(TrainingRegistry registry, AttemptRequest request) throws StoreException {
        Attempt t = registry.addCreated(registry.nextAttemptId(), request);
        write(registry, "data_after_attempt.json");
        return t;
    }

    @Override
    public int saveProtocols(List<Protocol> protocols) {
        return -1;                                  // в JSON-модели КТ2 таблицы протоколов нет
    }

    private void write(TrainingRegistry registry, String name) throws StoreException {
        Path path = outDir.resolve(name).toAbsolutePath();
        try {
            json.save(registry, path);
            lastSaved = path;
        } catch (IOException e) {
            throw new StoreException("ошибка записи файла: " + e.getMessage(), e);
        }
    }

    @Override
    public String describe() {
        return lastSaved == null ? source.toString() : lastSaved.toString();
    }
}
