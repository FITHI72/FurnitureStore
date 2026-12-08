package ru.mirea.furniture.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import ru.mirea.furniture.common.UnauthorizedException;
import ru.mirea.furniture.domain.Employee;
import ru.mirea.furniture.repository.EmployeeRepository;
import ru.mirea.furniture.security.JwtService;
import ru.mirea.furniture.security.PasswordHasher;

/** Вход сотрудника в систему. */
@Service
public class AuthService {

    private final EmployeeRepository employees;
    private final PasswordHasher hasher;
    private final JwtService jwt;

    public AuthService(EmployeeRepository employees, PasswordHasher hasher, JwtService jwt) {
        this.employees = employees;
        this.hasher = hasher;
        this.jwt = jwt;
    }

    public Map<String, Object> login(String login, String password) {
        Employee employee = employees.findActiveByLogin(login)
                .filter(e -> hasher.verify(password, e.getPasswordHash()))
                .orElseThrow(() -> new UnauthorizedException("Неверный логин или пароль"));
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", employee.getId());
        info.put("full_name", employee.getFullName());
        info.put("role", employee.getRole().code());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", jwt.create(employee));
        result.put("employee", info);
        return result;
    }
}
