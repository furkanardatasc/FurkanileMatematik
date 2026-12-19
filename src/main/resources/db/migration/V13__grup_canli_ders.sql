-- Canlı derse birden fazla öğrenci katılabilsin: dersin öğrencileri ayrı tabloda.
-- video_lessons.student_id kalır ve "dersin ilk öğrencisi" anlamına gelir (eski kayıtlar bozulmasın).

CREATE TABLE video_lesson_students (
    lesson_id  BIGINT      NOT NULL REFERENCES video_lessons (id) ON DELETE CASCADE,
    student_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    added_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (lesson_id, student_id)
);
CREATE INDEX idx_video_lesson_students_student ON video_lesson_students (student_id);

-- Var olan dersler: tek öğrencileri bu tabloya da yazılır
INSERT INTO video_lesson_students (lesson_id, student_id, added_at)
SELECT id, student_id, started_at
FROM video_lessons;
