package ru.nmasalkin.list.notes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record Note(UUID id, String title, String body, String folder,
                   List<String> tags, boolean archived, Instant updatedAt) {
    boolean matches(String query, String folderFilter, String tagFilter) {
        return (query.isEmpty() || NoteInput.key(title).contains(query) || NoteInput.key(body).contains(query))
                && (folderFilter.isEmpty() || NoteInput.key(folder).equals(folderFilter))
                && (tagFilter.isEmpty() || tags.stream().anyMatch(t -> NoteInput.key(t).equals(tagFilter)));
    }
}
