package ru.nmasalkin.list.notes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.*;

public record NoteInput(
        @NotBlank(message = "Добавьте заголовок.")
        @Size(max = 120, message = "В заголовке не больше 120 символов.") String title,
        @Size(max = 20_000, message = "В заметке не больше 20 000 символов.") String body,
        @Size(max = 48, message = "В названии папки не больше 48 символов.") String folder,
        @Size(max = 10, message = "Можно указать до 10 тегов.")
        List<@NotBlank(message = "У тега не может быть пустого имени.")
             @Size(max = 24, message = "В названии тега не больше 24 символов.") String> tags
) {
    NoteInput normalized() {
        Map<String, String> unique = new LinkedHashMap<>();
        if (tags != null) {
            for (String tag : tags) unique.putIfAbsent(key(tag), tag.strip());
        }
        return new NoteInput(title.strip(), body == null ? "" : body,
                folder == null ? "" : folder.strip(), List.copyOf(unique.values()));
    }

    static String key(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
