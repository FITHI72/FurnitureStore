package ru.mirea.furniture.repository;

import java.util.Optional;
import ru.mirea.furniture.domain.Employee;

/** Хранилище сотрудников. */
public interface EmployeeRepository extends Repository<Employee, Long> {

    Optional<Employee> findActiveByLogin(String login);
}
