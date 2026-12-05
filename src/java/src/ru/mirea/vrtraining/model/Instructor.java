package ru.mirea.vrtraining.model;

/** Специалист отдела обучения. Сущность instructors из КТ2. */
public class Instructor extends Person {

    public Instructor(int id, String fullName) {
        super(id, fullName);
    }

    /** У инструктора в протоколе только ФИО. */
    @Override
    public String describe() {
        return getFullName();
    }
}
