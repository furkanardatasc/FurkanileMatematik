-- E-posta doğrulama ve "Şifremi unuttum": e-postaya giden 6 haneli tek kullanımlık kodlar.

-- Doğrulanan an. Boşsa (ve giriş adı e-postaysa) kullanıcı önce e-postasını doğrular.
ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMPTZ;
-- Bugüne kadar açılmış bütün hesaplar doğrulanmış sayılır: kimse dışarıda kalmasın
UPDATE users SET email_verified_at = now();

CREATE TABLE email_codes (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose    VARCHAR(20) NOT NULL CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD')),
    -- Kodun kendisi değil, SHA-256 özeti (hex)
    code_hash  VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts   INT         NOT NULL DEFAULT 0,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_email_codes_user ON email_codes (user_id, purpose, created_at DESC);
