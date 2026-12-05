package ru.mirea.vrtraining.model;

import java.time.LocalDate;

/** Сотрудник (обучаемый). Сущность employees из КТ2. */
public class Employee extends Person {
    private final Department department;
    private final Position position;
    private final LocalDate hireDate;

    public Employee(int id, String fullName, Department department, Position position, LocalDate hireDate) {
        super(id, fullName);
        this.department = department;
        this.position = position;
        this.hireDate = hireDate;
    }

    public Department getDepartment() {
        return department;
    }

    public Position getPosition() {
        return position;
    }

    public LocalDate getHireDate() {
        return hireDate;
    }

    /** ФИО с должностью и подразделением. */
    @Override
    public String describe() {
        return getFullName() + " (" + position.getTitle() + ", " + department.getName() + ")";
    }
}
