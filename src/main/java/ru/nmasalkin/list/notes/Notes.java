package ru.nmasalkin.list.notes;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nmasalkin.list.ApiProblem;

import java.util.*;

@Service
public class Notes {
    private final NoteStore store;

    Notes(NoteStore store) {
        this.store = store;
    }

    public record Feed(List<Note> notes, Set<String> folders, Set<String> tags, int activeCount, int archiveCount) {}

    @Transactional(readOnly = true)
    public Feed list(UUID owner, String query, String folder, String tag, boolean archived) {
        var all = store.all(owner);
        var folders = new TreeSet<>(Comparator.comparing(NoteInput::key));
        var tags = new TreeSet<>(Comparator.comparing(NoteInput::key));
        var matches = new ArrayList<Note>();
        int archivedCount = 0;
        String q = NoteInput.key(query);
        String folderKey = NoteInput.key(folder);
        String tagKey = NoteInput.key(tag);
        for (Note note : all) {
            if (note.archived()) archivedCount++;
            if (note.archived() != archived) continue;
            if (!note.folder().isEmpty()) folders.add(note.folder());
            tags.addAll(note.tags());
            if (note.matches(q, folderKey, tagKey)) matches.add(note);
        }
        return new Feed(matches, folders, tags, all.size() - archivedCount, archivedCount);
    }

    @Transactional(readOnly = true)
    public Note find(UUID owner, UUID id) {
        return store.one(owner, id);
    }

    @Transactional
    public Note create(UUID owner, NoteInput input) {
        store.lockOwner(owner);
        UUID id = UUID.randomUUID();
        store.write(owner, id, input.normalized(), true);
        return store.one(owner, id);
    }

    @Transactional
    public Note update(UUID owner, UUID id, NoteInput input) {
        store.lockOwner(owner);
        if (store.one(owner, id).archived()) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Сначала верните заметку из архива.");
        }
        store.write(owner, id, input.normalized(), false);
        return store.one(owner, id);
    }

    @Transactional
    public Note archive(UUID owner, UUID id, boolean archived) {
        store.lockOwner(owner);
        Note note = store.one(owner, id);
        if (note.archived() != archived) store.setArchive(owner, id, archived);
        return store.one(owner, id);
    }

    @Transactional
    public void delete(UUID owner, UUID id) {
        store.lockOwner(owner);
        if (!store.one(owner, id).archived()) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Удалять можно только записи из архива.");
        }
        store.delete(owner, id);
    }

    @Transactional
    public void addExamples(UUID owner) {
        create(owner, new NoteInput("Суббота за городом",
                "Пройти по лесной тропе до смотровой площадки. На обратном пути заглянуть в пекарню.\n\nВзять термос, камеру и плед.",
                "Планы", List.of("выходные", "идеи")));
        create(owner, new NoteInput("Книжная полка",
                "Урсула Ле Гуин — «Волшебник Земноморья»\nРэй Брэдбери — «Вино из одуванчиков»\nДаниэль Пеннак — «Как роман»",
                "Чтение", List.of("книги")));
        create(owner, new NoteInput("Идеи для мастерской",
                "Поставить широкий стол у окна. Образцы светлого дуба оставить на подоконнике, посмотреть оттенок при дневном свете.",
                "Планы", List.of("дом", "идеи")));
    }
}
