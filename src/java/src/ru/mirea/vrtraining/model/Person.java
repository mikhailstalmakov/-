package ru.mirea.vrtraining.model;

/** Участник процесса — человек с идентификатором и ФИО. */
public abstract class Person {
    private final int id;
    private final String fullName;

    protected Person(int id, String fullName) {
        this.id = id;
        this.fullName = fullName;
    }

    public int getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    /** Как человек представляется в протоколе: у сотрудника и инструктора по-разному. */
    public abstract String describe();
}
