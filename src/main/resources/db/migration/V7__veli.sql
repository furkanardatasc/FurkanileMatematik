-- Veli bölümü: veli hesabı ve onayı (KVKK), ders oturumları (not, ödev, yoklama), ödeme takibi, veli mesajları

-- 1) Veli rolü ve onay
ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('TEACHER', 'STUDENT', 'PARENT'));

ALTER TABLE users
    -- 18 yaşında ya da büyük öğrenci kendi onayını verir
    ADD COLUMN is_adult            BOOLEAN NOT NULL DEFAULT FALSE,
    -- Bir veli onay verdiği an (yapay zeka ancak bundan sonra açılır)
    ADD COLUMN parent_consent_at   TIMESTAMPTZ,
    -- Öğrencinin velisini davet ettiği kod
    ADD COLUMN parent_invite_code  VARCHAR(12) UNIQUE;

CREATE TABLE parent_students (
    id         BIGSERIAL PRIMARY KEY,
    parent_id  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    consent_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (parent_id, student_id)
);
CREATE INDEX idx_parent_students_student ON parent_students (student_id);

-- 2) Haftalık dersin hangi tarihler arasında geçerli olduğu (geçmiş dersleri saymak için)
ALTER TABLE weekly_lessons
    ADD COLUMN active_from TIMESTAMPTZ,
    ADD COLUMN ended_at    TIMESTAMPTZ;
UPDATE weekly_lessons SET active_from = created_at WHERE status IN ('ACTIVE', 'ENDED');

-- 3) Yapılan dersler: haftalık programdan otomatik oluşur; öğretmen not/ödev yazar, "gelmedi" işaretleyebilir
CREATE TABLE lesson_sessions (
    id               BIGSERIAL PRIMARY KEY,
    weekly_lesson_id BIGINT REFERENCES weekly_lessons (id) ON DELETE SET NULL,
    teacher_id       BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id       BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    lesson_date      DATE          NOT NULL, -- haftalık programdaki gün (taşındıysa bile asıl gün)
    starts_at        TIMESTAMPTZ   NOT NULL,
    ends_at          TIMESTAMPTZ   NOT NULL,
    status           VARCHAR(10)   NOT NULL CHECK (status IN ('DONE', 'ABSENT')),
    summary          TEXT,         -- "Bugün ne yaptık"
    homework         TEXT,
    fee              NUMERIC(10, 2), -- dersin ücreti (o anki ders ücretinden)
    note_added_at    TIMESTAMPTZ,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (weekly_lesson_id, lesson_date)
);
CREATE INDEX idx_lesson_sessions_teacher_student ON lesson_sessions (teacher_id, student_id, starts_at DESC);
CREATE INDEX idx_lesson_sessions_student ON lesson_sessions (student_id, starts_at DESC);

-- 4) Ödeme takibi (online ödeme yok, sadece kayıt)
CREATE TABLE lesson_fees (
    teacher_id BIGINT         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id BIGINT         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    amount     NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    updated_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    PRIMARY KEY (teacher_id, student_id)
);

CREATE TABLE payments (
    id         BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id BIGINT         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    amount     NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    paid_on    DATE           NOT NULL,
    note       VARCHAR(300),
    created_at TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_teacher_student ON payments (teacher_id, student_id, paid_on DESC);

-- 5) Öğretmen–veli mesajlaşması: her öğrenci için tek sohbet (öğrenci görmez)
CREATE TABLE parent_messages (
    id         BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    author_id  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    body       TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_parent_messages_thread ON parent_messages (teacher_id, student_id, created_at);

-- 6) Veli "soruya özel test çözüldü mü" görebilsin diye test hangi sorudan oluştu
ALTER TABLE practice_tests
    ADD COLUMN source_question_id BIGINT REFERENCES questions (id) ON DELETE SET NULL;
