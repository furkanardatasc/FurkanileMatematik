-- Yapay zeka: sorunun metne çevrilmesi, öğretmene yardımcı çözüm ve öğretmen onaylı benzer sorular

ALTER TABLE questions
    ADD COLUMN ai_status        VARCHAR(20) CHECK (ai_status IN ('PENDING', 'DONE', 'FAILED', 'UNREADABLE')),
    ADD COLUMN ai_transcription TEXT,
    ADD COLUMN ai_solution      TEXT,
    ADD COLUMN ai_error         VARCHAR(500);

CREATE TABLE generated_questions (
    id                 BIGSERIAL PRIMARY KEY,
    source_question_id BIGINT      NOT NULL REFERENCES questions (id) ON DELETE CASCADE,
    topic_id           BIGINT REFERENCES topics (id),
    body               TEXT        NOT NULL,
    answer             TEXT        NOT NULL,
    solution           TEXT,
    status             VARCHAR(20) NOT NULL CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED')),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    reviewed_at        TIMESTAMPTZ
);
CREATE INDEX idx_generated_questions_source ON generated_questions (source_question_id);
CREATE INDEX idx_generated_questions_topic ON generated_questions (topic_id) WHERE status = 'APPROVED';
