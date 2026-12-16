package ru.nmasalkin.list.notes;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NoteInputTest {
    @Test
    void trimMetadataKeepBodyAndFirstTagSpelling() {
        var input = new NoteInput(" Тема ", "  строка\n", " Архивы ", List.of(" Год ", "год", "Отчёты"));
        assertThat(input.normalized())
                .isEqualTo(new NoteInput("Тема", "  строка\n", "Архивы", List.of("Год", "Отчёты")));
    }

    @Test
    void optionalFieldsHaveEmptyDefaults() {
        assertThat(new NoteInput("Тема", null, null, null).normalized())
                .isEqualTo(new NoteInput("Тема", "", "", List.of()));
    }
}
