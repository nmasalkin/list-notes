package ru.nmasalkin.list.notes;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.nmasalkin.list.auth.Account;

import java.util.UUID;

@RestController
@RequestMapping("/api/notes")
class NotesController {
    private final Notes notes;

    NotesController(Notes notes) {
        this.notes = notes;
    }

    @GetMapping
    Notes.Feed list(@AuthenticationPrincipal Account account,
                    @RequestParam(defaultValue = "") String q,
                    @RequestParam(defaultValue = "") String folder,
                    @RequestParam(defaultValue = "") String tag,
                    @RequestParam(defaultValue = "false") boolean archived) {
        return notes.list(account.id(), q, folder, tag, archived);
    }

    @GetMapping("/{id}")
    Note find(@AuthenticationPrincipal Account account, @PathVariable UUID id) {
        return notes.find(account.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Note create(@AuthenticationPrincipal Account account, @Valid @RequestBody NoteInput input) {
        return notes.create(account.id(), input);
    }

    @PutMapping("/{id}")
    Note update(@AuthenticationPrincipal Account account, @PathVariable UUID id, @Valid @RequestBody NoteInput input) {
        return notes.update(account.id(), id, input);
    }

    record Archive(@NotNull(message = "Укажите состояние архива.") Boolean archived) {}

    @PatchMapping("/{id}/archive")
    Note archive(@AuthenticationPrincipal Account account, @PathVariable UUID id, @Valid @RequestBody Archive input) {
        return notes.archive(account.id(), id, input.archived());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Account account, @PathVariable UUID id) {
        notes.delete(account.id(), id);
    }
}
