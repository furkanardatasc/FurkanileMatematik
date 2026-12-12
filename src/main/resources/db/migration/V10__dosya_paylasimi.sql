-- Öğretmenin öğrencilerine gönderdiği dosyalar (PDF, Word, Excel, fotoğraf...). Sadece öğretmen gönderir.

CREATE TABLE shared_files (
    id            BIGSERIAL PRIMARY KEY,
    teacher_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    original_name VARCHAR(200) NOT NULL,
    -- Diskteki göreli yol (FileStorageService)
    path          VARCHAR(200) NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    note          VARCHAR(500),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_shared_files_teacher ON shared_files (teacher_id, created_at DESC);

CREATE TABLE shared_file_recipients (
    file_id    BIGINT NOT NULL REFERENCES shared_files (id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    PRIMARY KEY (file_id, student_id)
);
CREATE INDEX idx_shared_file_recipients_student ON shared_file_recipients (student_id);
