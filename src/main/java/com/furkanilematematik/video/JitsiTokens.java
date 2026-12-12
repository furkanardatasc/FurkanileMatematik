package com.furkanilematematik.video;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Jitsi giriş jetonu (JWT, HS256). Jetonda kişinin adı, girebileceği tek oda ve öğretmen mi (moderatör)
 * olduğu yazar; Jitsi sunucusu imzayı ortak gizli anahtarla doğrular.
 */
@Component
public class JitsiTokens {

    /** Ders uzasa da jeton yetsin; süre dolunca odadan atılmaz, sadece yeniden giriş yapılamaz. */
    static final Duration VALIDITY = Duration.ofHours(6);
    /** docker-jitsi-meet'te varsayılan XMPP alanı. */
    private static final String SUBJECT = "meet.jitsi";

    private final JitsiConfig config;
    private final JsonMapper json;

    public JitsiTokens(JitsiConfig config, JsonMapper json) {
        this.config = config;
        this.json = json;
    }

    /** Jeton kullanılmıyorsa (yerel deneme) null. */
    public String create(Long userId, String displayName, String room, boolean moderator, Instant now) {
        if (!config.usesTokens()) {
            return null;
        }
        if (config.isJaas()) {
            return createJaas(userId, displayName, room, moderator, now);
        }
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", String.valueOf(userId));
        user.put("name", displayName);
        user.put("moderator", moderator);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("aud", config.getAppId());
        payload.put("iss", config.getAppId());
        payload.put("sub", SUBJECT);
        payload.put("room", room);
        payload.put("iat", now.getEpochSecond());
        payload.put("nbf", now.minusSeconds(60).getEpochSecond());
        payload.put("exp", now.plus(VALIDITY).getEpochSecond());
        payload.put("moderator", moderator);
        payload.put("context", Map.of("user", user));

        String unsigned = base64(json.writeValueAsBytes(header)) + "." + base64(json.writeValueAsBytes(payload));
        return unsigned + "." + base64(sign(unsigned, config.getSecret()));
    }

    /** 8x8 JaaS jetonu: RS256, kid = panelde eklenen anahtarın kimliği. Ücretli özellikler (kayıt vb.) kapalı. */
    private String createJaas(Long userId, String displayName, String room, boolean moderator, Instant now) {
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "RS256");
        header.put("typ", "JWT");
        header.put("kid", config.getJaasKeyId());

        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", String.valueOf(userId));
        user.put("name", displayName);
        user.put("avatar", "");
        user.put("email", "");
        user.put("moderator", String.valueOf(moderator));
        user.put("hidden-from-recorder", "false");
        Map<String, Object> features = new LinkedHashMap<>();
        features.put("livestreaming", "false");
        features.put("recording", "false");
        features.put("transcription", "false");
        features.put("outbound-call", "false");
        features.put("sip-outbound-call", "false");
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("user", user);
        context.put("features", features);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("aud", "jitsi");
        payload.put("iss", "chat");
        payload.put("sub", config.getJaasAppId());
        payload.put("room", room);
        payload.put("iat", now.getEpochSecond());
        payload.put("nbf", now.minusSeconds(60).getEpochSecond());
        payload.put("exp", now.plus(VALIDITY).getEpochSecond());
        payload.put("context", context);

        String unsigned = base64(json.writeValueAsBytes(header)) + "." + base64(json.writeValueAsBytes(payload));
        return unsigned + "." + base64(signRsa(unsigned, config.getJaasPrivateKey()));
    }

    static byte[] signRsa(String data, String privateKeyBase64) {
        try {
            PrivateKey key = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKeyBase64)));
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(key);
            signature.update(data.getBytes(StandardCharsets.UTF_8));
            return signature.sign();
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("JaaS jetonu imzalanamadı (JAAS_PRIVATE_KEY hatalı olabilir)", e);
        }
    }

    static byte[] sign(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("JWT imzalanamadı", e);
        }
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
