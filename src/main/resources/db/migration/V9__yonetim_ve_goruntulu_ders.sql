-- Yönetim paneli: yöneticinin açtığı hesaplar (kullanıcı adı + geçici şifre), hesap dondurma.
-- Görüntülü ders: öğretmen başlatır, 6 haneli kodla katılınır (kendi Jitsi sunucumuz).

ALTER TABLE users DROP CONSTRAINT users_status_check;
ALTER TABLE users ADD CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'PENDING', 'DISABLED'));

-- Yöneticinin açtığı hesapta geçici şifre verilir; ilk girişte değiştirilir
ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE video_lessons (
    id         BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code       VARCHAR(6)  NOT NULL,
    -- Jitsi oda adı: tahmin edilemeyen rastgele değer (kod sadece bizim uygulamada geçerli)
    room       VARCHAR(40) NOT NULL UNIQUE,
    started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at   TIMESTAMPTZ
);
-- Aynı anda açık iki derste aynı kod olmasın
CREATE UNIQUE INDEX idx_video_lessons_active_code ON video_lessons (code) WHERE ended_at IS NULL;
CREATE INDEX idx_video_lessons_student ON video_lessons (student_id) WHERE ended_at IS NULL;
CREATE INDEX idx_video_lessons_teacher ON video_lessons (teacher_id, started_at DESC);
