-- Answer options for one version of a question in the question bank. Append-only: the newest row for a
-- question and version is current. The bank owns the question, so there is no foreign key to it.
CREATE TABLE mcq_option_set (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    question_id       UUID        NOT NULL,
    question_version  INTEGER     NOT NULL CHECK (question_version > 0),
    options           JSONB       NOT NULL,
    correct_option_id UUID        NOT NULL,
    explanation       TEXT,
    source            VARCHAR(16) NOT NULL CHECK (source IN ('MANUAL', 'AI')),
    created_by        UUID        NOT NULL REFERENCES students (id),
    created_at        TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_option_set_current ON mcq_option_set (question_id, question_version, id DESC);
