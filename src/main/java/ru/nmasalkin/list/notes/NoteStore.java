package ru.nmasalkin.list.notes;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;
import ru.nmasalkin.list.ApiProblem;

import java.util.*;

@Repository
class NoteStore {
    private static final String READ = """
            SELECT n.id, n.title, n.body, n.archived, n.updated_at,
                   COALESCE(f.name, '') AS folder_name, t.name AS tag_name
            FROM notes n
            LEFT JOIN folders f ON n.owner_id = f.owner_id AND f.id = n.folder_id
            LEFT JOIN note_tags nt ON n.owner_id = nt.owner_id AND nt.note_id = n.id
            LEFT JOIN tags t ON n.owner_id = t.owner_id AND t.id = nt.tag_id
            WHERE n.owner_id = ?
            """;
    private static final String ORDER = " ORDER BY n.updated_at DESC, n.id, t.name_key";
    private final JdbcTemplate db;

    NoteStore(JdbcTemplate db) {
        this.db = db;
    }

    private static final ResultSetExtractor<List<Note>> GROUP_TAGS = rs -> {
        List<Note> notes = new ArrayList<>();
        Note current = null;
        while (rs.next()) {
            UUID id = rs.getObject("id", UUID.class);
            if (current == null || !current.id().equals(id)) {
                current = new Note(id, rs.getString("title"), rs.getString("body"),
                        rs.getString("folder_name"), new ArrayList<>(), rs.getBoolean("archived"),
                        rs.getTimestamp("updated_at").toInstant());
                notes.add(current);
            }
            String tag = rs.getString("tag_name");
            if (tag != null) current.tags().add(tag);
        }
        return notes;
    };

    List<Note> all(UUID owner) {
        return db.query(READ + ORDER, GROUP_TAGS, owner);
    }

    Note one(UUID owner, UUID id) {
        return db.query(READ + " AND n.id = ?" + ORDER, GROUP_TAGS, owner, id).stream()
                .findFirst().orElseThrow(() -> new ApiProblem(HttpStatus.NOT_FOUND, "Заметка не найдена."));
    }

    void lockOwner(UUID owner) {
        db.queryForObject("SELECT id FROM accounts WHERE id = ? FOR UPDATE", UUID.class, owner);
    }

    void write(UUID owner, UUID id, NoteInput input, boolean create) {
        UUID folderId = input.folder().isEmpty() ? null : label(owner, input.folder(), Label.FOLDER);
        if (create) {
            db.update("INSERT INTO notes(id, owner_id, title, body, folder_id) VALUES(?, ?, ?, ?, ?)",
                    id, owner, input.title(), input.body(), folderId);
        } else {
            db.update("""
                    UPDATE notes SET title = ?, body = ?, folder_id = ?, updated_at = CURRENT_TIMESTAMP
                    WHERE id = ? AND owner_id = ?
                    """, input.title(), input.body(), folderId, id, owner);
            db.update("DELETE FROM note_tags WHERE owner_id = ? AND note_id = ?", owner, id);
        }
        for (String tag : input.tags()) {
            UUID tagId = label(owner, tag, Label.TAG);
            db.update("INSERT INTO note_tags(owner_id, note_id, tag_id) VALUES(?, ?, ?)", owner, id, tagId);
        }
        if (!create) removeUnusedLabels(owner);
    }

    void setArchive(UUID owner, UUID id, boolean archived) {
        db.update("UPDATE notes SET archived = ?, updated_at = CURRENT_TIMESTAMP WHERE owner_id = ? AND id = ?",
                archived, owner, id);
    }

    void delete(UUID owner, UUID id) {
        db.update("DELETE FROM notes WHERE owner_id = ? AND id = ? AND archived = TRUE", owner, id);
        removeUnusedLabels(owner);
    }

    private enum Label {
        FOLDER("folders"), TAG("tags");

        final String table;

        Label(String table) {
            this.table = table;
        }
    }

    // Only the two enum constants select a table. All external values are parameters.
    private UUID label(UUID owner, String name, Label label) {
        String key = NoteInput.key(name);
        List<UUID> existing = db.queryForList(
                "SELECT id FROM " + label.table + " WHERE owner_id = ? AND name_key = ?",
                UUID.class, owner, key);
        if (!existing.isEmpty()) return existing.getFirst();
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO " + label.table + "(id, owner_id, name, name_key) VALUES (?, ?, ?, ?)",
                id, owner, name, key);
        return id;
    }

    private void removeUnusedLabels(UUID owner) {
        db.update("""
                DELETE FROM tags WHERE owner_id = ?
                  AND NOT EXISTS (SELECT 1 FROM note_tags WHERE tag_id = tags.id)
                """, owner);
        db.update("""
                DELETE FROM folders WHERE owner_id = ?
                  AND NOT EXISTS (SELECT 1 FROM notes WHERE folder_id = folders.id)
                """, owner);
    }
}
