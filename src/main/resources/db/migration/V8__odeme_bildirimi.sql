-- Veli ödeme bildirimi: veli "ödeme yaptım" der (isteğe bağlı dekontla), öğretmen onaylayınca bakiyeye işlenir.
-- Öğretmenin IBAN bilgisi velide görünür; ay sonunda borcu olan veliye hatırlatma gider.

ALTER TABLE payments
    -- Öğretmenin girdiği ödemeler doğrudan onaylıdır; eski kayıtlar da onaylı sayılır
    ADD COLUMN status        VARCHAR(10) NOT NULL DEFAULT 'CONFIRMED'
        CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
    ADD COLUMN reported_by   BIGINT REFERENCES users (id) ON DELETE SET NULL,
    ADD COLUMN method        VARCHAR(10) CHECK (method IN ('TRANSFER', 'CASH', 'OTHER')),
    ADD COLUMN receipt_path  VARCHAR(255),
    ADD COLUMN decided_at    TIMESTAMPTZ,
    ADD COLUMN reject_reason VARCHAR(300);
CREATE INDEX idx_payments_pending ON payments (teacher_id) WHERE status = 'PENDING';

ALTER TABLE users
    ADD COLUMN iban              VARCHAR(34),
    ADD COLUMN iban_holder       VARCHAR(100),
    ADD COLUMN payment_reminders BOOLEAN NOT NULL DEFAULT TRUE;
