package ru.mirea.vrtraining.model;

/** Должность. Сущность positions из КТ2. */
public class Position {
    private final int id;
    private final String title;

    public Position(int id, String title) {
        this.id = id;
        this.title = title;
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }
}
