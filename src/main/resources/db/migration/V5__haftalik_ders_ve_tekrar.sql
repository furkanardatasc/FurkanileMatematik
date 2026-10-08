-- 1) Haftalık sabit ders: tarihli tek tek randevular yerine "her salı 17:00" düzeni

DROP TABLE lessons;
DROP TABLE availability_exceptions;

CREATE TABLE weekly_lessons (
    id          BIGSERIAL PRIMARY KEY,
    teacher_id  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day_of_week INTEGER     NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL,
    status      VARCHAR(20) NOT NULL CHECK (status IN ('REQUESTED', 'ACTIVE', 'REJECTED', 'ENDED')),
    note        TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (start_time < end_time)
);
CREATE INDEX idx_weekly_lessons_teacher ON weekly_lessons (teacher_id, status);
CREATE INDEX idx_weekly_lessons_student ON weekly_lessons (student_id, status);

-- Tek bir haftaya özel değişiklik: o hafta iptal ya da başka saate taşındı
CREATE TABLE lesson_changes (
    id               BIGSERIAL PRIMARY KEY,
    weekly_lesson_id BIGINT      NOT NULL REFERENCES weekly_lessons (id) ON DELETE CASCADE,
    lesson_date      DATE        NOT NULL, -- dersin normalde olacağı gün
    kind             VARCHAR(10) NOT NULL CHECK (kind IN ('CANCELLED', 'MOVED')),
    new_starts_at    TIMESTAMPTZ,
    new_ends_at      TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (weekly_lesson_id, lesson_date),
    CHECK ((kind = 'CANCELLED' AND new_starts_at IS NULL AND new_ends_at IS NULL)
        OR (kind = 'MOVED' AND new_starts_at IS NOT NULL AND new_starts_at < new_ends_at))
);

-- 2) Cevap anahtarları: testte otomatik değerlendirme için

ALTER TABLE questions
    ADD COLUMN answer_choice VARCHAR(1) CHECK (answer_choice IN ('A', 'B', 'C', 'D', 'E')),
    ADD COLUMN choice_count  INTEGER CHECK (choice_count BETWEEN 2 AND 5),
    ADD COLUMN answer_text   TEXT;

ALTER TABLE generated_questions
    ADD COLUMN answer_choice VARCHAR(1) CHECK (answer_choice IN ('A', 'B', 'C', 'D', 'E')),
    ADD COLUMN choice_count  INTEGER CHECK (choice_count BETWEEN 2 AND 5);

-- Önceden üretilmiş "C) 9" biçimindeki cevaplardan şıkkı çıkar
UPDATE generated_questions
SET answer_choice = substring(answer FROM '^\s*([A-E])\)'),
    choice_count  = 5
WHERE answer ~ '^\s*[A-E]\)';

-- 3) Tekrar sistemi: öğrencinin yapamadığı her soru bir tekrar kartı olur (aralıklı tekrar)

CREATE TABLE review_items (
    id                    BIGSERIAL PRIMARY KEY,
    student_id            BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    question_id           BIGINT REFERENCES questions (id) ON DELETE CASCADE,
    generated_question_id BIGINT REFERENCES generated_questions (id) ON DELETE CASCADE,
    box                   INTEGER     NOT NULL DEFAULT 0, -- kaç kez üst üste doğru yapıldı
    due_at                TIMESTAMPTZ NOT NULL DEFAULT now(),
    attempts              INTEGER     NOT NULL DEFAULT 0,
    wrong_count           INTEGER     NOT NULL DEFAULT 0,
    last_result           VARCHAR(10) CHECK (last_result IN ('CORRECT', 'WRONG')),
    mastered              BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((question_id IS NULL) <> (generated_question_id IS NULL)),
    UNIQUE (student_id, question_id),
    UNIQUE (student_id, generated_question_id)
);
CREATE INDEX idx_review_items_student_due ON review_items (student_id, due_at) WHERE NOT mastered;

-- Mevcut sorular ve onaylı benzer sorular tekrar listesine eklenir
INSERT INTO review_items (student_id, question_id)
SELECT student_id, id FROM questions;

INSERT INTO review_items (student_id, generated_question_id)
SELECT q.student_id, g.id
FROM generated_questions g
         JOIN questions q ON q.id = g.source_question_id
WHERE g.status = 'APPROVED';

CREATE TABLE practice_tests (
    id            BIGSERIAL PRIMARY KEY,
    student_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    title         VARCHAR(200) NOT NULL,
    status        VARCHAR(20)  NOT NULL CHECK (status IN ('IN_PROGRESS', 'GRADING', 'FINISHED')),
    total_count   INTEGER      NOT NULL,
    correct_count INTEGER,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at   TIMESTAMPTZ
);
CREATE INDEX idx_practice_tests_student ON practice_tests (student_id, created_at DESC);

CREATE TABLE practice_test_items (
    id             BIGSERIAL PRIMARY KEY,
    test_id        BIGINT  NOT NULL REFERENCES practice_tests (id) ON DELETE CASCADE,
    position       INTEGER NOT NULL,
    review_item_id BIGINT  NOT NULL REFERENCES review_items (id) ON DELETE CASCADE,
    answered       BOOLEAN NOT NULL DEFAULT FALSE,
    given_choice   VARCHAR(1) CHECK (given_choice IN ('A', 'B', 'C', 'D', 'E')),
    given_text     TEXT,
    result         VARCHAR(10) CHECK (result IN ('CORRECT', 'WRONG')),
    feedback       TEXT,
    UNIQUE (test_id, position)
);

-- Yapay zekanın öğrenciye özel çalışma önerisi (son üretilen)
CREATE TABLE study_advice (
    student_id BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    body       TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
