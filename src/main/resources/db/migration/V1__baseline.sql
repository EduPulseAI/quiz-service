-- Baseline: the tables as Hibernate created them before Flyway was added.
-- A database that already has them is marked as version 1 and does not run this file.
-- Constraint names are Hibernate's, so later migrations can refer to them in every environment.

CREATE TABLE answer_choices (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    value text NOT NULL,
    question_id uuid
);

CREATE TABLE questions (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by character varying(255),
    difficulty_level smallint NOT NULL,
    explanation text,
    question_text text NOT NULL,
    tag character varying(255),
    correct_answer_id uuid,
    topic_id uuid,
    CONSTRAINT questions_difficulty_level_check CHECK (((difficulty_level >= 0) AND (difficulty_level <= 4)))
);

CREATE TABLE sessions (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    current_difficulty character varying(255),
    ended_at timestamp(6) with time zone,
    instructor_id uuid,
    started_at timestamp(6) with time zone NOT NULL,
    status character varying(255),
    student_id uuid NOT NULL,
    current_question_id uuid,
    CONSTRAINT sessions_current_difficulty_check CHECK (((current_difficulty)::text = ANY ((ARRAY['BEGINNER'::character varying, 'EASY'::character varying, 'INTERMEDIATE'::character varying, 'HARD'::character varying, 'ADVANCED'::character varying])::text[]))),
    CONSTRAINT sessions_status_check CHECK (((status)::text = ANY ((ARRAY['STARTED'::character varying, 'NAVIGATION'::character varying, 'DWELL'::character varying, 'PAUSED'::character varying, 'RESUMED'::character varying, 'COMPLETED'::character varying])::text[])))
);

CREATE TABLE student_progress (
    student_id uuid NOT NULL,
    topic_id uuid NOT NULL,
    last_updated timestamp(6) with time zone,
    questions_attempted integer,
    questions_correct integer
);

CREATE TABLE students (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    email character varying(255) NOT NULL,
    pwd_hash character varying(255) NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name character varying(255)
);

CREATE TABLE topics (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    skill character varying(255) NOT NULL
);

ALTER TABLE answer_choices
    ADD CONSTRAINT answer_choices_pkey PRIMARY KEY (id);

ALTER TABLE questions
    ADD CONSTRAINT questions_pkey PRIMARY KEY (id);

ALTER TABLE sessions
    ADD CONSTRAINT sessions_pkey PRIMARY KEY (id);

ALTER TABLE student_progress
    ADD CONSTRAINT student_progress_pkey PRIMARY KEY (student_id, topic_id);

ALTER TABLE students
    ADD CONSTRAINT students_pkey PRIMARY KEY (id);

ALTER TABLE topics
    ADD CONSTRAINT topics_pkey PRIMARY KEY (id);

ALTER TABLE answer_choices
    ADD CONSTRAINT uc_value_question UNIQUE (value, question_id);

ALTER TABLE topics
    ADD CONSTRAINT uk1s3uj0ci4nibthsvx0yqqf5o2 UNIQUE (skill);

ALTER TABLE questions
    ADD CONSTRAINT uk6ey3nho2iy65ypkwwhody06tx UNIQUE (correct_answer_id);

ALTER TABLE students
    ADD CONSTRAINT uke2rndfrsx22acpq2ty1caeuyw UNIQUE (email);

CREATE INDEX idx_skill_topic ON topics USING btree (skill);

CREATE INDEX idx_student_session ON sessions USING btree (student_id);

CREATE INDEX idx_topic_difficulty_question ON questions USING btree (difficulty_level, topic_id);

ALTER TABLE questions
    ADD CONSTRAINT fk6k6xcqtfcd5xi9mt65wjjtmx6 FOREIGN KEY (correct_answer_id) REFERENCES answer_choices(id);

ALTER TABLE questions
    ADD CONSTRAINT fkdb5p6ukb0v76he4pq87cbymhg FOREIGN KEY (topic_id) REFERENCES topics(id);

ALTER TABLE answer_choices
    ADD CONSTRAINT fkku98swgfyohtq2v85ec98ex0e FOREIGN KEY (question_id) REFERENCES questions(id);

ALTER TABLE sessions
    ADD CONSTRAINT fkpf833sgnhohd028gwcw20wsf6 FOREIGN KEY (current_question_id) REFERENCES questions(id);
