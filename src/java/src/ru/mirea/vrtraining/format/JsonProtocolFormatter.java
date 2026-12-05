package ru.mirea.vrtraining.format;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.mirea.vrtraining.io.JsonWriter;
import ru.mirea.vrtraining.model.Attempt;
import ru.mirea.vrtraining.model.Protocol;
import ru.mirea.vrtraining.scoring.EvaluationResult;
import ru.mirea.vrtraining.scoring.PenaltyLine;

/** JSON-протокол для отдела кадров — те же поля, что в КТ2 (protocols_for_hr.json). */
public class JsonProtocolFormatter implements ProtocolFormatter {
    private static final DateTimeFormatter CREATED = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Override
    public String format(Protocol protocol) {
        return JsonWriter.write(toMap(protocol));
    }

    /** Все протоколы — один JSON-массив. */
    @Override
    public String formatAll(List<Protocol> protocols) {
        List<Object> list = new ArrayList<>();
        for (Protocol p : protocols) {
            list.add(toMap(p));
        }
        return JsonWriter.write(list);
    }

    private Map<String, Object> toMap(Protocol p) {
        Attempt a = p.getAttempt();
        EvaluationResult r = p.getResult();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("attempt_id", a.getId());
        m.put("employee", p.getEmployee().getFullName());
        m.put("department", p.getEmployee().getDepartment().getName());
        m.put("position", p.getEmployee().getPosition().getTitle());
        m.put("scenario", p.getScenario().getTitle());
        m.put("instructor", p.getInstructor().getFullName());
        m.put("started_at", a.getStartedAt().toString());
        m.put("attempt_no", a.getAttemptNo());
        m.put("duration_sec", a.getDurationSec());
        List<Object> errors = new ArrayList<>();
        for (PenaltyLine line : r.getLines()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("criterion", line.criterion().getName());
            e.put("count", line.count());
            e.put("penalty", line.penalty());
            e.put("critical", line.criterion().isCritical());
            errors.add(e);
        }
        m.put("errors", errors);
        m.put("time_penalty", r.getTimePenalty());
        m.put("score", r.getScore());
        m.put("pass_score", p.getScenario().getPassScore());
        m.put("result", p.getResultText());
        m.put("created_at", p.getCreatedAt().format(CREATED));
        return m;
    }
}
