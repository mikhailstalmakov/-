package ru.mirea.vrtraining.model;

/** Подразделение. Сущность departments из КТ2. */
public class Department {
    private final int id;
    private final String name;

    public Department(int id, String name) {
        this.id = id;
        this.name = name;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
