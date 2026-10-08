package com.furkanilematematik.push;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** Uygulamanın ürettiği ve kalıcı tuttuğu anahtar (ör. VAPID). */
@Entity
@Table(name = "app_keys")
public class AppKey {

    @Id
    @Column(length = 50)
    private String name;

    @Column(nullable = false, columnDefinition = "text")
    private String value;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AppKey() {
    }

    public AppKey(String name, String value) {
        this.name = name;
        this.value = value;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }
}
