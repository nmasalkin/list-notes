package ru.nmasalkin.list.auth;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nmasalkin.list.ApiProblem;
import ru.nmasalkin.list.notes.Notes;

import java.util.Locale;
import java.util.UUID;

@Service
class Accounts implements UserDetailsService {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final Notes notes;

    Accounts(JdbcTemplate db, PasswordEncoder passwords, Notes notes) {
        this.notes = notes;
        this.db = db;
        this.passwords = passwords;
    }

    static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    @Override
    public Account loadUserByUsername(String login) {
        return db.query("SELECT id, login, password_hash FROM accounts WHERE login = ?",
                (rs, i) -> new Account(rs.getObject("id", UUID.class),
                        rs.getString("login"), rs.getString("password_hash")), normalize(login))
                .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Аккаунт не найден"));
    }

    @Transactional
    public UUID create(String login, String password, boolean examples) {
        String name = normalize(login);
        if (!name.matches("[a-zа-яё0-9][a-zа-яё0-9._-]{2,31}")) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST,
                    "Логин: от 3 до 32 символов. Используйте русские или латинские буквы, цифры, "
                    + "точку, дефис и подчёркивание. Начните с буквы или цифры.");
        }
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST, "Пароль должен содержать от 8 до 128 символов.");
        }
        if (password.isBlank()) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST, "Пароль не может состоять только из пробелов.");
        }
        UUID id = UUID.randomUUID();
        try {
            db.update("INSERT INTO accounts (id, login, password_hash) VALUES (?, ?, ?)",
                    id, name, passwords.encode(password));
        } catch (DuplicateKeyException duplicate) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Этот логин уже занят. Выберите другой.");
        }
        if (examples) notes.addExamples(id);
        return id;
    }
}
