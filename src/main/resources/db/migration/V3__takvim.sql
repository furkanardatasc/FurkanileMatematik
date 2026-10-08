-- Özel ders takvimi: öğretmenin müsaitliği ve öğrencilerin ders talepleri

ALTER TABLE users
    ADD COLUMN gives_lessons  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN lesson_minutes INTEGER NOT NULL DEFAULT 60 CHECK (lesson_minutes BETWEEN 15 AND 240);

-- Haftalık düzen: "Her salı 17:00-20:00"
CREATE TABLE availability_rules (
    id          BIGSERIAL PRIMARY KEY,
    teacher_id  BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day_of_week INTEGER NOT NULL CHECK (day_of_week BETWEEN 1 AND 7), -- 1 = Pazartesi
    start_time  TIME    NOT NULL,
    end_time    TIME    NOT NULL,
    CHECK (start_time < end_time)
);
CREATE INDEX idx_availability_rules_teacher ON availability_rules (teacher_id);

-- İstisnalar: o gün tamamen kapalı (CLOSED) ya da o güne ek saat (EXTRA)
CREATE TABLE availability_exceptions (
    id             BIGSERIAL PRIMARY KEY,
    teacher_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exception_date DATE        NOT NULL,
    kind           VARCHAR(10) NOT NULL CHECK (kind IN ('CLOSED', 'EXTRA')),
    start_time     TIME,
    end_time       TIME,
    CHECK ((kind = 'CLOSED' AND start_time IS NULL AND end_time IS NULL)
        OR (kind = 'EXTRA' AND start_time IS NOT NULL AND start_time < end_time))
);
CREATE INDEX idx_availability_exceptions_teacher_date ON availability_exceptions (teacher_id, exception_date);

CREATE TABLE lessons (
    id         BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT      NOT NULL REFERENCES users (id),
    student_id BIGINT      NOT NULL REFERENCES users (id),
    starts_at  TIMESTAMPTZ NOT NULL,
    ends_at    TIMESTAMPTZ NOT NULL,
    status     VARCHAR(20) NOT NULL CHECK (status IN ('REQUESTED', 'CONFIRMED', 'REJECTED', 'CANCELLED')),
    note       TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (starts_at < ends_at)
);
CREATE INDEX idx_lessons_teacher_starts ON lessons (teacher_id, starts_at);
CREATE INDEX idx_lessons_student_starts ON lessons (student_id, starts_at);
