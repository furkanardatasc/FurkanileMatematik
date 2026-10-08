CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('TEACHER', 'STUDENT')),
    status        VARCHAR(20)  NOT NULL CHECK (status IN ('ACTIVE', 'PENDING')),
    is_admin      BOOLEAN      NOT NULL DEFAULT FALSE,
    grade_level   INTEGER CHECK (grade_level BETWEEN 1 AND 12),
    invite_code   VARCHAR(12) UNIQUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Bir öğrencinin birden fazla öğretmeni olabilir
CREATE TABLE teacher_students (
    teacher_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (teacher_id, student_id)
);
CREATE INDEX idx_teacher_students_student ON teacher_students (student_id);

CREATE TABLE topics (
    id          BIGSERIAL PRIMARY KEY,
    grade_level INTEGER      NOT NULL CHECK (grade_level BETWEEN 1 AND 12),
    name        VARCHAR(150) NOT NULL,
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    UNIQUE (grade_level, name)
);

CREATE TABLE questions (
    id           BIGSERIAL PRIMARY KEY,
    student_id   BIGINT       NOT NULL REFERENCES users (id),
    teacher_id   BIGINT       NOT NULL REFERENCES users (id),
    topic_id     BIGINT REFERENCES topics (id),
    note         TEXT,
    image_path   VARCHAR(255) NOT NULL,
    status       VARCHAR(20)  NOT NULL CHECK (status IN ('WAITING', 'ANSWERED', 'SOLVED')),
    solved_by_id BIGINT REFERENCES users (id),
    solved_at    TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_questions_teacher_status ON questions (teacher_id, status);
CREATE INDEX idx_questions_student ON questions (student_id);

-- Öğretmenin çözümleri ve öğrencinin ek soruları
CREATE TABLE question_replies (
    id          BIGSERIAL PRIMARY KEY,
    question_id BIGINT      NOT NULL REFERENCES questions (id) ON DELETE CASCADE,
    author_id   BIGINT      NOT NULL REFERENCES users (id),
    body        TEXT,
    image_path  VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (body IS NOT NULL OR image_path IS NOT NULL)
);
CREATE INDEX idx_question_replies_question ON question_replies (question_id);
