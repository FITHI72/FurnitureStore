package ru.mirea.furniture.domain;

/** Человек в системе: общий предок покупателя и сотрудника. */
public abstract class Person {

    private final long id;
    private final String fullName;

    protected Person(long id, String fullName) {
        this.id = id;
        this.fullName = fullName;
    }

    public long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    /** Кем человек является для салона — переопределяется в наследниках. */
    public abstract String describe();
}
