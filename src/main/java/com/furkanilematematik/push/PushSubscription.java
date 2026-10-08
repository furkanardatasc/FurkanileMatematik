package com.furkanilematematik.push;

import com.furkanilematematik.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** Kullanıcının bildirim izni verdiği bir cihaz/tarayıcı. */
@Entity
@Table(name = "push_subscriptions")
public class PushSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    /** Push servisinin adresi (Google, Apple, Mozilla ...). */
    @Column(nullable = false, unique = true, columnDefinition = "text")
    private String endpoint;

    /** Tarayıcının açık anahtarı (base64url). */
    @Column(nullable = false, length = 200)
    private String p256dh;

    /** Tarayıcının kimlik doğrulama sırrı (base64url). */
    @Column(nullable = false, length = 100)
    private String auth;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PushSubscription() {
    }

    public PushSubscription(User user, String endpoint, String p256dh, String auth) {
        this.user = user;
        this.endpoint = endpoint;
        update(user, p256dh, auth);
    }

    /** Aynı cihaz başka hesapla girdiyse ya da tarayıcı anahtarları yenilediyse. */
    public void update(User user, String p256dh, String auth) {
        this.user = user;
        this.p256dh = p256dh;
        this.auth = auth;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getP256dh() {
        return p256dh;
    }

    public String getAuth() {
        return auth;
    }
}
