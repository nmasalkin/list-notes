package ru.nmasalkin.list;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthenticationTest extends WebTest {
    @Autowired PasswordEncoder passwords;

    @Test
    void registrationStoresSaltedHashAndRejectsDuplicate() throws Exception {
        var user = new Client();
        mvc.perform(user.registration(user.login, user.password)).andExpect(status().isCreated());
        var hash = db.queryForObject("SELECT password_hash FROM accounts WHERE login = ?", String.class, user.login);
        assertThat(hash).isNotEqualTo(user.password);
        assertThat(passwords.matches(user.password, hash)).isTrue();
        mvc.perform(user.registration(" " + user.login.toUpperCase() + " ", user.password))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsBlankPasswordAndInvalidLogin() throws Exception {
        var user = new Client();
        mvc.perform(user.registration(user.login, "")).andExpect(status().isBadRequest());
        mvc.perform(user.registration(user.login, " ".repeat(9))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Пароль не может состоять только из пробелов."));
    }

    @Test
    void invalidLoginExplainsAllowedSymbols() throws Exception {
        var user = new Client();
        mvc.perform(user.registration("ника!", user.password)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Логин: от 3 до 32 символов. Используйте русские или латинские буквы, цифры, "
                        + "точку, дефис и подчёркивание. Начните с буквы или цифры."));
        mvc.perform(user.registration("-#", user.password)).andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordDoesNotOpenSession() throws Exception {
        var user = new Client();
        mvc.perform(user.registration(user.login, user.password)).andExpect(status().isCreated());
        mvc.perform(user.signIn(user.login, unique())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/session").session(user.session)).andExpect(jsonPath("$.login").isEmpty());
    }

    @Test
    void currentUserAndLogout() throws Exception {
        var user = authorized();
        mvc.perform(get("/api/session").session(user.session))
                .andExpect(jsonPath("$.login").value(user.login))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(user.mutate(post("/api/logout"))).andExpect(status().isNoContent());
        assertThat(user.session.isInvalid()).isTrue();
        mvc.perform(get("/api/notes")).andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedSessionWithoutUserRoleIsForbidden() throws Exception {
        // A test principal without ROLE_USER must not reach the notes controller.
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(unique(), null, List.of()));
        mvc.perform(get("/api/notes")
                .sessionAttr(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context))
                .andExpect(status().isForbidden());
    }

    @Test
    void protectedPathsRequireAuthenticationAndWritesRequireCsrf() throws Exception {
        mvc.perform(get("/api/notes")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/register")).andExpect(status().isForbidden());
        var user = new Client();
        mvc.perform(user.mutate(post("/api/notes"))).andExpect(status().isUnauthorized());
    }
}
