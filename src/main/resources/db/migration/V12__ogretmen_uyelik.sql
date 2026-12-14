-- Öğretmen üyeliği (aylık sabit ücret). Altyapı: varsayılan olarak KAPALI, öğretmenler ücretsiz kullanır.
-- Öğretmen yöneticinin IBAN'ına havale yapıp "Ödedim" der (isteğe bağlı dekontla), yönetici onaylar.

-- Uygulama ayarları (yöneticinin panelden değiştirdiği basit anahtar/değer çiftleri)
CREATE TABLE app_settings (
    name       VARCHAR(50)  PRIMARY KEY,
    value      VARCHAR(500) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
INSERT INTO app_settings (name, value) VALUES
    ('teacher_fee_enabled', 'false'),
    -- TL, kuruşlu ondalık (ör. 250.00). 0 = henüz girilmedi
    ('teacher_monthly_fee', '0');

CREATE TABLE teacher_subscription_payments (
    id            BIGSERIAL PRIMARY KEY,
    teacher_id    BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Ödenen ay: YYYY-MM
    period        VARCHAR(7)    NOT NULL CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    amount        NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    method        VARCHAR(10)   NOT NULL CHECK (method IN ('TRANSFER', 'CARD')),
    status        VARCHAR(10)   NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
    receipt_path  VARCHAR(255),
    reported_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    decided_at    TIMESTAMPTZ,
    reject_reason VARCHAR(300)
);
CREATE INDEX idx_teacher_subscription_teacher ON teacher_subscription_payments (teacher_id, period);
CREATE INDEX idx_teacher_subscription_pending ON teacher_subscription_payments (reported_at) WHERE status = 'PENDING';
-- Bir ay için aynı anda tek bekleyen ya da onaylı ödeme olur (çift tıklama iki kayıt açmasın)
CREATE UNIQUE INDEX idx_teacher_subscription_active
    ON teacher_subscription_payments (teacher_id, period) WHERE status IN ('PENDING', 'CONFIRMED');
