package ru.nmasalkin.list;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LabelFilterTest extends WebTest {
    @Test
    void maximumFolderLengthAllowsTheExpandedLowercaseKey() throws Exception {
        var user = authorized();
        String folder = "İ".repeat(48);
        mvc.perform(user.json(post("/api/notes"), Map.of("title", "Запись", "folder", folder)))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/notes").session(user.session).param("folder", folder))
                .andExpect(jsonPath("$.notes[0].folder").value(folder));
    }

    @Test
    void filterChoicesUseTheSameUnicodeKeysAsStorageAndLookup() throws Exception {
        var user = authorized();
        var names = List.of("Işık", "ışık");
        for (String name : names) {
            var input = Map.of("title", name, "folder", name, "tags", List.of(name));
            mvc.perform(user.json(post("/api/notes"), input)).andExpect(status().isCreated());
        }
        mvc.perform(get("/api/notes").session(user.session))
                .andExpect(jsonPath("$.folders", containsInAnyOrder("Işık", "ışık")))
                .andExpect(jsonPath("$.tags", containsInAnyOrder("Işık", "ışık")));
        for (String name : names) {
            for (String field : List.of("folder", "tag")) {
                mvc.perform(get("/api/notes").session(user.session).param(field, name))
                        .andExpect(jsonPath("$.notes.length()").value(1))
                        .andExpect(jsonPath("$.notes[0].title").value(name));
            }
        }
    }
}
