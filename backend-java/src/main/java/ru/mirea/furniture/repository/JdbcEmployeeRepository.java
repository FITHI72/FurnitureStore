package ru.mirea.furniture.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.mirea.furniture.domain.Employee;
import ru.mirea.furniture.domain.Role;

/** Реализация хранилища сотрудников на JDBC. */
@Repository
public class JdbcEmployeeRepository implements EmployeeRepository {

    private static final String SELECT = "SELECT id, full_name, role, login, password_hash FROM employee";

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcEmployeeRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Employee> findById(Long id) {
        return jdbc.query(SELECT + " WHERE id = :id", Map.of("id", id), JdbcEmployeeRepository::map)
                .stream().findFirst();
    }

    @Override
    public Optional<Employee> findActiveByLogin(String login) {
        return jdbc.query(SELECT + " WHERE login = :login AND is_active", Map.of("login", login),
                JdbcEmployeeRepository::map).stream().findFirst();
    }

    private static Employee map(ResultSet rs, int row) throws SQLException {
        return new Employee(rs.getLong("id"), rs.getString("full_name"), Role.fromCode(rs.getString("role")),
                rs.getString("login"), rs.getString("password_hash"));
    }
}
