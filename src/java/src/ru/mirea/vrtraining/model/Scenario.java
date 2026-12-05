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
        this.id = id;
        this.title = title;
        this.passScore = passScore;
        this.timeLimitSec = timeLimitSec;
        this.maxAttempts = maxAttempts;
    }

    public void addCriterion(Criterion criterion) {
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
