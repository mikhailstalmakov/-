package ru.mirea.vrtraining.format;

import java.util.List;
import java.util.stream.Collectors;

import ru.mirea.vrtraining.model.Protocol;

/** Формат представления протокола. Реализации: текст для экрана, JSON для отдела кадров. */
public interface ProtocolFormatter {

    String format(Protocol protocol);

    /** Несколько протоколов в одном документе; по умолчанию — через пустую строку. */
    default String formatAll(List<Protocol> protocols) {
        return protocols.stream().map(this::format).collect(Collectors.joining("\n\n"));
    }
}
