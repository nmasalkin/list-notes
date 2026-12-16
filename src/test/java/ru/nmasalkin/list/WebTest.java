package ru.nmasalkin.list;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class WebTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;

    String unique() {
        return "user." + UUID.randomUUID().toString().substring(0, 12);
    }

    class Client {
        final String login = unique();
        final String password = UUID.randomUUID().toString();
        MockHttpSession session;
        String token;

        Client() throws Exception {
            refresh();
        }

        void refresh() throws Exception {
            var request = get("/api/session");
            if (session != null) request.session(session);
            var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
            session = (MockHttpSession) result.getRequest().getSession(false);
            token = mapper.readTree(result.getResponse().getContentAsByteArray()).get("csrf").asText();
        }

        MockHttpServletRequestBuilder mutate(MockHttpServletRequestBuilder request) {
            return request.session(session).header("X-CSRF-TOKEN", token);
        }

        MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object value) throws Exception {
            return mutate(request).contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(value));
        }

        MockHttpServletRequestBuilder registration(String name, String secret) throws Exception {
            return json(post("/api/register"), Map.of("login", name, "password", secret));
        }

        MockHttpServletRequestBuilder signIn(String name, String secret) {
            return mutate(post("/api/login")).param("login", name).param("password", secret);
        }

        void enter() throws Exception {
            mvc.perform(signIn(login, password)).andExpect(status().isNoContent());
            refresh();
        }
    }

    Client authorized() throws Exception {
        var user = new Client();
        mvc.perform(user.registration(user.login, user.password)).andExpect(status().isCreated());
        user.enter();
        return user;
    }
}
