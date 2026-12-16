package ru.nmasalkin.list;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NotesTest extends WebTest {
    private static final String NOTES = "/api/notes";
    private static final Map<String, Object> SAMPLE = Map.of(
            "title", "  Поход  ", "body", "Термос и плед", "folder", " Планы ",
            "tags", List.of(" лес ", "ЛЕС", "весна"));

    private String create(Client user, Object input) throws Exception {
        var response = mvc.perform(user.json(post(NOTES), input)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.archived").value(false)).andReturn().getResponse();
        return NOTES + "/" + mapper.readTree(response.getContentAsByteArray()).get("id").asText();
    }

    private UUID owner(Client user) {
        return db.queryForObject("SELECT id FROM accounts WHERE login = ?", UUID.class, user.login);
    }

    @Test
    void updateReplacesBindingsAndRemovesOnlyOrphans() throws Exception {
        Client user = authorized();
        String path = create(user, SAMPLE);
        mvc.perform(get(path).session(user.session))
                .andExpect(jsonPath("$.title").value("Поход"))
                .andExpect(jsonPath("$.folder").value("Планы"))
                .andExpect(jsonPath("$.tags", containsInAnyOrder("лес", "весна")));
        create(user, Map.of("title", "Вторая", "folder", "планы", "tags", List.of("ВЕСНА")));
        var edit = Map.of("title", "Прогулка", "body", "К вечеру", "folder", "Спорт", "tags", List.of("бег"));
        mvc.perform(user.json(put(path), edit)).andExpect(status().isOk())
                .andExpect(jsonPath("$.body").value("К вечеру"))
                .andExpect(jsonPath("$.title").value("Прогулка"))
                .andExpect(jsonPath("$.folder").value("Спорт"))
                .andExpect(jsonPath("$.tags[0]").value("бег"));
        mvc.perform(get(NOTES).session(user.session))
                .andExpect(jsonPath("$.folders", containsInAnyOrder("Планы", "Спорт")))
                .andExpect(jsonPath("$.tags", containsInAnyOrder("весна", "бег")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM tags WHERE owner_id=?", Integer.class, owner(user)))
                .isEqualTo(2);
    }

    @Test
    void combinesTextFolderAndTagAndDoesNotInterpretWildcards() throws Exception {
        Client user = authorized();
        create(user, SAMPLE);
        create(user, Map.of("title", "Плед 100% шерсть", "folder", "Покупки", "tags", List.of("весна")));
        mvc.perform(get(NOTES).session(user.session).param("q", "плЕД"))
                .andExpect(jsonPath("$.notes.length()").value(2));
        mvc.perform(get(NOTES).session(user.session).param("q", "  ПЛЕД ").param("tag", "Лес").param("folder", "планы"))
                .andExpect(jsonPath("$.notes.length()").value(1))
                .andExpect(jsonPath("$.notes[0].title").value("Поход"));
        mvc.perform(get(NOTES).session(user.session).param("tag", "Лес").param("folder", "покупки"))
                .andExpect(jsonPath("$.notes").isEmpty());
        mvc.perform(get(NOTES).session(user.session).param("q", "%"))
                .andExpect(jsonPath("$.notes.length()").value(1));
    }

    @Test
    void archiveIsReadOnlyAndDeleteRequiresArchive() throws Exception {
        Client user = authorized();
        String path = create(user, SAMPLE);
        mvc.perform(user.mutate(delete(path))).andExpect(status().isConflict());
        String action = path + "/archive";
        mvc.perform(user.json(patch(action), Map.of("archived", true))).andExpect(status().isOk());
        mvc.perform(get(NOTES).session(user.session)).andExpect(jsonPath("$.notes").isEmpty())
                .andExpect(jsonPath("$.folders").isEmpty()).andExpect(jsonPath("$.tags").isEmpty())
                .andExpect(jsonPath("$.activeCount").value(0)).andExpect(jsonPath("$.archiveCount").value(1));
        mvc.perform(user.json(put(path), Map.of("title", "Новое"))).andExpect(status().isConflict());
        mvc.perform(get(NOTES).session(user.session).param("archived", "true").param("q", "поход"))
                .andExpect(jsonPath("$.notes[0].body").value("Термос и плед"));
        mvc.perform(user.json(patch(action), Map.of("archived", false)))
                .andExpect(jsonPath("$.archived").value(false));
        mvc.perform(get(NOTES).session(user.session)).andExpect(jsonPath("$.notes[0].folder").value("Планы"));
        mvc.perform(user.json(patch(action), Map.of("archived", true))).andExpect(status().isOk());
        mvc.perform(user.mutate(delete(path))).andExpect(status().isNoContent());
        mvc.perform(get(path).session(user.session)).andExpect(status().isNotFound());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM note_tags WHERE owner_id=?", Integer.class, owner(user)))
                .isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM folders WHERE owner_id=?", Integer.class, owner(user)))
                .isZero();
    }

    @Test
    void privateNotesAreInaccessibleToOtherSessionsEvenWithKnownId() throws Exception {
        Client first = authorized(), second = authorized();
        String path = create(first, SAMPLE);
        mvc.perform(get(NOTES).session(second.session)).andExpect(jsonPath("$.notes").isEmpty())
                .andExpect(jsonPath("$.folders").isEmpty()).andExpect(jsonPath("$.tags").isEmpty());
        mvc.perform(get(path).session(second.session)).andExpect(status().isNotFound());
        mvc.perform(second.json(put(path), Map.of("title", "Изменено"))).andExpect(status().isNotFound());
        mvc.perform(second.json(patch(path + "/archive"), Map.of("archived", true))).andExpect(status().isNotFound());
        mvc.perform(second.mutate(delete(path))).andExpect(status().isNotFound());
        mvc.perform(second.json(post(NOTES), Map.of("title", "Чужая", "ownerId", owner(first))))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path).session(first.session)).andExpect(jsonPath("$.archived").value(false))
                .andExpect(jsonPath("$.title").value("Поход"));
    }

    @Test
    void databaseRejectsFolderOrTagFromAnotherOwner() throws Exception {
        var first = authorized();
        var second = authorized();
        create(first, SAMPLE);
        create(second, SAMPLE);
        UUID a = owner(first), b = owner(second);
        UUID firstNote = db.queryForObject("SELECT id FROM notes WHERE owner_id=?", UUID.class, a);
        UUID otherFolder = db.queryForObject("SELECT id FROM folders WHERE owner_id=?", UUID.class, b);
        UUID otherTag = db.queryForList("SELECT id FROM tags WHERE owner_id=?", UUID.class, b).getFirst();
        assertThatThrownBy(() -> db.update("UPDATE notes SET folder_id=? WHERE id=?", otherFolder, firstNote))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> db.update("INSERT INTO note_tags(owner_id,note_id,tag_id) VALUES(?,?,?)",
                a, firstNote, otherTag)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMalformedFieldsWithoutWritingPartialData() throws Exception {
        var user = authorized();
        for (Object invalid : List.of(
                Map.of(), Map.of("title", "   "), Map.of("title", "A".repeat(121)),
                Map.of("title", "А", "body", "x".repeat(20001)), Map.of("title", "А", "folder", "x".repeat(49)),
                Map.of("title", "А", "tags", List.of(" ")), Map.of("title", "А", "tags", List.of("x".repeat(25))),
                Map.of("title", "А", "tags", Collections.nCopies(11, "один")))) {
            mvc.perform(user.json(post(NOTES), invalid)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        mvc.perform(get(NOTES).session(user.session)).andExpect(jsonPath("$.notes").isEmpty());
        mvc.perform(get(NOTES + "/no-id").session(user.session)).andExpect(status().isBadRequest());
        String path = create(user, SAMPLE);
        mvc.perform(user.json(patch(path + "/archive"), Map.of())).andExpect(status().isBadRequest());
    }

    @Test
    void databaseFailureRollsBackNoteAndDoesNotLeakSql() throws Exception {
        var user = authorized();
        String path = create(user, SAMPLE);
        // Temporary constraint in the isolated in-memory test database, after the note has been written.
        db.execute("ALTER TABLE tags ADD CONSTRAINT test_reject_tag CHECK (name <> 'ошибка_бд')");
        try {
            var changed = Map.of("title", "Изменение", "folder", "Новая", "tags", List.of("ошибка_бд"));
            mvc.perform(user.json(put(path), changed)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value("Хранилище недоступно. Повторите попытку позже."))
                    .andExpect(jsonPath("$.trace").doesNotExist());
        } finally {
            db.execute("ALTER TABLE tags DROP CONSTRAINT test_reject_tag");
        }
        mvc.perform(get(path).session(user.session)).andExpect(jsonPath("$.title").value("Поход"))
                .andExpect(jsonPath("$.folder").value("Планы"))
                .andExpect(jsonPath("$.tags", containsInAnyOrder("лес", "весна")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM folders WHERE owner_id=?", Integer.class, owner(user)))
                .isEqualTo(1);
    }

    @Test
    void optInExamplesAreNotSharedAndAreNotRegeneratedAtLogin() throws Exception {
        Client user = new Client();
        var registration = Map.of("login", user.login, "password", user.password, "examples", true);
        mvc.perform(user.json(post("/api/register"), registration)).andExpect(status().isCreated());
        user.enter();
        mvc.perform(get(NOTES).session(user.session)).andExpect(jsonPath("$.activeCount").value(3));
        mvc.perform(user.mutate(post("/api/logout"))).andExpect(status().isNoContent());
        Client next = new Client();
        mvc.perform(next.signIn(user.login, user.password)).andExpect(status().isNoContent());
        mvc.perform(get(NOTES).session(next.session)).andExpect(jsonPath("$.activeCount").value(3));
        mvc.perform(get(NOTES).session(authorized().session)).andExpect(jsonPath("$.activeCount").value(0));
    }
}
