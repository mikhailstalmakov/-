package ru.mirea.vrtraining.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Учебный VR-сценарий. Сущность scenarios; критерии — его части (композиция). */
public class Scenario {
    private final int id;
    private final String title;
    private final int passScore;
    private final int timeLimitSec;
    private final int maxAttempts;
    private final List<Criterion> criteria = new ArrayList<>();

    public Scenario(int id, String title, int passScore, int timeLimitSec, int maxAttempts) {
        if (passScore < 0 || passScore > 100) {
            throw new IllegalArgumentException("сценарий " + id + ": порог зачёта должен быть от 0 до 100: " + passScore);
        }
        if (timeLimitSec <= 0 || maxAttempts <= 0) {
            throw new IllegalArgumentException("сценарий " + id + ": лимит времени и число попыток должны быть положительными");
        }
        this.id = id;
        this.title = title;
        this.passScore = passScore;
        this.timeLimitSec = timeLimitSec;
        this.maxAttempts = maxAttempts;
    }

    public void addCriterion(Criterion criterion) {
        if (criterion == null) {
            throw new IllegalArgumentException("критерий не задан");
        }
        criteria.add(criterion);
    }

    public List<Criterion> getCriteria() {
        return Collections.unmodifiableList(criteria);
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public int getPassScore() {
        return passScore;
    }

    public int getTimeLimitSec() {
        return timeLimitSec;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }
}
