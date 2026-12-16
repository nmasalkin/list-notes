package ru.nmasalkin.list.auth;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

import java.util.UUID;

public final class Account extends User {
    private final UUID id;

    Account(UUID id, String login, String hash) {
        super(login, hash, AuthorityUtils.createAuthorityList("ROLE_USER"));
        this.id = id;
    }

    public UUID id() {
        return id;
    }
}
