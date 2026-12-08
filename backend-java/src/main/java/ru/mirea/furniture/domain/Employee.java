package ru.mirea.furniture.domain;

/** Сотрудник салона: консультант, кассир или администратор. */
public class Employee extends Person {

    private final Role role;
    private final String login;
    private final String passwordHash;

    public Employee(long id, String fullName, Role role, String login, String passwordHash) {
        super(id, fullName);
        this.role = role;
        this.login = login;
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public String getLogin() {
        return login;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    @Override
    public String describe() {
        return role.title() + " " + getFullName();
    }
}
