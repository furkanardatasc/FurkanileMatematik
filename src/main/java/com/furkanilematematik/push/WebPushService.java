package com.furkanilematematik.push;

import com.furkanilematematik.repository.PushSubscriptionRepository;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.service.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Telefona/tarayıcıya bildirim gönderir (Web Push). Ücretsizdir; Google, Apple ve Mozilla'nın push servislerini kullanır. */
@Service
public class WebPushService {

    private static final Logger log = LoggerFactory.getLogger(WebPushService.class);
    /** Cihaz kapalıysa push servisi bildirimi en fazla bu kadar saklar. */
    private static final Duration TIME_TO_LIVE = Duration.ofDays(1);

    private final VapidKeys vapidKeys;
    private final PushSubscriptionRepository subscriptions;
    private final UserRepository users;
    private final String subject;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public WebPushService(VapidKeys vapidKeys, PushSubscriptionRepository subscriptions, UserRepository users,
                          @Value("${app.push.subject}") String subject) {
        this.vapidKeys = vapidKeys;
        this.subscriptions = subscriptions;
        this.users = users;
        this.subject = subject;
    }

    public String publicKey() {
        return vapidKeys.publicKey();
    }

    public boolean hasSubscription(Long userId) {
        return subscriptions.countByUserId(userId) > 0;
    }

    /** Tarayıcının verdiği aboneliği kaydeder. Aynı cihaz tekrar abone olursa günceller. */
    @Transactional
    public void subscribe(Long userId, String endpoint, String p256dh, String auth) {
        validate(endpoint, p256dh, auth);
        var user = users.getReferenceById(userId);
        subscriptions.findByEndpoint(endpoint).ifPresentOrElse(
                existing -> existing.update(user, p256dh, auth),
                () -> subscriptions.save(new PushSubscription(user, endpoint, p256dh, auth)));
    }

    @Transactional
    public void unsubscribe(Long userId, String endpoint) {
        subscriptions.findByEndpoint(endpoint)
                .filter(s -> s.getUser().getId().equals(userId))
                .ifPresent(subscriptions::delete);
    }

    /** Kullanıcının bütün cihazlarına gönderir. Süresi dolmuş abonelikler silinir. */
    @Transactional
    public void sendToUser(Long userId, String jsonPayload) {
        List<PushSubscription> targets = subscriptions.findByUserId(userId);
        for (PushSubscription target : targets) {
            int status = send(target, jsonPayload);
            if (status == 404 || status == 410) {
                // Kullanıcı izni kaldırdı ya da uygulamayı sildi
                subscriptions.delete(target);
            }
        }
    }

    /** @return push servisinin HTTP durum kodu (bağlantı hatasında -1) */
    int send(PushSubscription target, String jsonPayload) {
        try {
            byte[] body = WebPushCrypto.encrypt(jsonPayload.getBytes(StandardCharsets.UTF_8),
                    WebPushCrypto.fromBase64Url(target.getP256dh()), WebPushCrypto.fromBase64Url(target.getAuth()));
            URI endpoint = URI.create(target.getEndpoint());
            String audience = endpoint.getScheme() + "://" + endpoint.getHost()
                    + (endpoint.getPort() == -1 ? "" : ":" + endpoint.getPort());
            String jwt = WebPushCrypto.vapidJwt(audience, subject,
                    Instant.now().plus(Duration.ofHours(12)).getEpochSecond(), vapidKeys.privateKey());

            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(15))
                    .header("TTL", String.valueOf(TIME_TO_LIVE.toSeconds()))
                    .header("Urgency", "normal")
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("Authorization", "vapid t=" + jwt + ", k=" + vapidKeys.publicKey())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300 && response.statusCode() != 404 && response.statusCode() != 410) {
                log.warn("Push servisi {} döndü ({}): {}", response.statusCode(), endpoint.getHost(), response.body());
            }
            return response.statusCode();
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Bildirim gönderilemedi ({}): {}", e.getClass().getSimpleName(), e.getMessage());
            return -1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -1;
        }
    }

    private static void validate(String endpoint, String p256dh, String auth) {
        try {
            URI uri = URI.create(endpoint);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null) {
                throw new IllegalArgumentException();
            }
            if (WebPushCrypto.fromBase64Url(p256dh).length != 65 || WebPushCrypto.fromBase64Url(auth).length < 16) {
                throw new IllegalArgumentException();
            }
        } catch (RuntimeException e) {
            throw new BusinessException("Geçersiz bildirim aboneliği.");
        }
    }
}
