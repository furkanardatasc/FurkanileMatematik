package com.furkanilematematik.push;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.AppKeyRepository;
import com.furkanilematematik.repository.PushSubscriptionRepository;
import com.furkanilematematik.repository.UserRepository;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Sahte bir push servisine gönderip, tarayıcının yapacağı gibi şifreyi çözer ve VAPID imzasını doğrular. */
class WebPushServiceTest {

    private final PushSubscriptionRepository subscriptions = mock(PushSubscriptionRepository.class);
    private final AtomicReference<byte[]> receivedBody = new AtomicReference<>();
    private final AtomicReference<Headers> receivedHeaders = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(201);
    private HttpServer pushServer;
    private WebPushService service;
    private VapidKeys vapidKeys;

    @BeforeEach
    void setUp() throws Exception {
        pushServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        pushServer.createContext("/push/abc", exchange -> {
            receivedBody.set(exchange.getRequestBody().readAllBytes());
            receivedHeaders.set(exchange.getRequestHeaders());
            exchange.sendResponseHeaders(responseStatus.get(), -1);
            exchange.close();
        });
        pushServer.start();

        AppKeyRepository appKeys = mock(AppKeyRepository.class);
        when(appKeys.findById(any())).thenReturn(Optional.empty());
        when(appKeys.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        vapidKeys = new VapidKeys(appKeys, mock(PlatformTransactionManager.class));
        service = new WebPushService(vapidKeys, subscriptions, mock(UserRepository.class), "mailto:test@example.com");
    }

    @AfterEach
    void tearDown() {
        pushServer.stop(0);
    }

    @Test
    void sendsEncryptedPayloadWithValidVapidSignature() throws Exception {
        KeyPair browser = WebPushCrypto.generateKeyPair();
        byte[] p256dh = WebPushCrypto.rawPublicKey(browser.getPublic());
        byte[] auth = "0123456789abcdef".getBytes(StandardCharsets.US_ASCII);
        String origin = "http://127.0.0.1:" + pushServer.getAddress().getPort();
        PushSubscription subscription = new PushSubscription(new User(), origin + "/push/abc",
                WebPushCrypto.base64Url(p256dh), WebPushCrypto.base64Url(auth));
        String payload = "{\"title\":\"Sorunun cevabı geldi\",\"url\":\"/bildirimler/5\"}";

        int status = service.send(subscription, payload);

        assertThat(status).isEqualTo(201);
        Headers headers = receivedHeaders.get();
        assertThat(headers.getFirst("Content-Encoding")).isEqualTo("aes128gcm");
        assertThat(headers.getFirst("TTL")).isEqualTo("86400");

        // Tarayıcı içeriği kendi özel anahtarıyla çözebilmeli
        byte[] decrypted = WebPushCrypto.decrypt(receivedBody.get(), browser.getPrivate(), p256dh, auth);
        assertThat(new String(decrypted, StandardCharsets.UTF_8)).isEqualTo(payload);

        // Authorization: vapid t=<jwt>, k=<sunucunun açık anahtarı>
        String authorization = headers.getFirst("Authorization");
        assertThat(authorization).startsWith("vapid t=").contains(", k=" + vapidKeys.publicKey());
        String jwt = authorization.substring("vapid t=".length(), authorization.indexOf(", k="));
        String[] parts = jwt.split("\\.");
        assertThat(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8))
                .contains("\"aud\":\"" + origin + "\"").contains("\"sub\":\"mailto:test@example.com\"");
        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(WebPushCrypto.publicKeyFromRaw(WebPushCrypto.fromBase64Url(vapidKeys.publicKey())));
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
    }

    @Test
    void expiredSubscriptionIsDeleted() {
        responseStatus.set(410);
        PushSubscription expired = subscription();
        when(subscriptions.findByUserId(1L)).thenReturn(List.of(expired));

        service.sendToUser(1L, "{}");

        verify(subscriptions).delete(expired);
    }

    @Test
    void healthySubscriptionIsKept() {
        PushSubscription healthy = subscription();
        when(subscriptions.findByUserId(1L)).thenReturn(List.of(healthy));

        service.sendToUser(1L, "{}");

        verify(subscriptions, never()).delete(any());
    }

    private PushSubscription subscription() {
        KeyPair browser = WebPushCrypto.generateKeyPair();
        return new PushSubscription(new User(), "http://127.0.0.1:" + pushServer.getAddress().getPort() + "/push/abc",
                WebPushCrypto.base64Url(WebPushCrypto.rawPublicKey(browser.getPublic())),
                WebPushCrypto.base64Url(new byte[16]));
    }
}
