-- Uygulama içi bildirimler (zil) ve telefona web bildirimi (Web Push)

CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(30)  NOT NULL,
    title      VARCHAR(200) NOT NULL,
    body       VARCHAR(500),
    link       VARCHAR(300) NOT NULL,
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

-- Kullanıcının bildirim izni verdiği her cihaz/tarayıcı
CREATE TABLE push_subscriptions (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    endpoint   TEXT        NOT NULL UNIQUE,
    p256dh     VARCHAR(200) NOT NULL,
    auth       VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_push_subscriptions_user ON push_subscriptions (user_id);

-- Uygulamanın kendi ürettiği kalıcı anahtarlar (ör. Web Push VAPID anahtarı)
CREATE TABLE app_keys (
    name       VARCHAR(50) PRIMARY KEY,
    value      TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE users
    -- Günlük tekrar hatırlatması aynı gün iki kez gitmesin
    ADD COLUMN review_reminded_on DATE,
    -- Aydınlatma metninin onaylandığı an (KVKK)
    ADD COLUMN privacy_accepted_at TIMESTAMPTZ;
