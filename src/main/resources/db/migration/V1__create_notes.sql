CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    login VARCHAR(32) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    CONSTRAINT account_login_not_blank CHECK (CHAR_LENGTH(TRIM(login)) BETWEEN 3 AND 32)
);

CREATE TABLE folders (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id),
    name VARCHAR(48) NOT NULL CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    name_key VARCHAR(64) NOT NULL,
    UNIQUE (owner_id, name_key),
    UNIQUE (owner_id, id)
);

CREATE TABLE tags (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id),
    name VARCHAR(24) NOT NULL CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    name_key VARCHAR(48) NOT NULL,
    UNIQUE (owner_id, name_key),
    UNIQUE (owner_id, id)
);

CREATE TABLE notes (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id),
    folder_id UUID,
    title VARCHAR(120) NOT NULL CHECK (CHAR_LENGTH(TRIM(title)) > 0),
    body VARCHAR(20000) NOT NULL DEFAULT '',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (owner_id, id),
    FOREIGN KEY (owner_id, folder_id) REFERENCES folders(owner_id, id)
);

CREATE INDEX notes_by_owner ON notes(owner_id, archived, updated_at DESC);

CREATE TABLE note_tags (
    owner_id UUID NOT NULL,
    note_id UUID NOT NULL,
    tag_id UUID NOT NULL,
    PRIMARY KEY (note_id, tag_id),
    FOREIGN KEY (owner_id, note_id) REFERENCES notes(owner_id, id) ON DELETE CASCADE,
    FOREIGN KEY (owner_id, tag_id) REFERENCES tags(owner_id, id)
);
