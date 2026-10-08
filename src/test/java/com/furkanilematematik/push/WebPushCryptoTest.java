package com.furkanilematematik.push;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushCryptoTest {

    @Test
    void browserCanDecryptWhatServerEncrypts() throws Exception {
        // Tarayıcı tarafı: abonelikteki p256dh ve auth
        KeyPair browser = WebPushCrypto.generateKeyPair();
        byte[] p256dh = WebPushCrypto.rawPublicKey(browser.getPublic());
        byte[] auth = new byte[16];
        Arrays.fill(auth, (byte) 7);

        byte[] payload = "{\"title\":\"Yeni soru: Ayşe\",\"body\":\"Üslü ifadeler\"}".getBytes(StandardCharsets.UTF_8);
        byte[] body = WebPushCrypto.encrypt(payload, p256dh, auth);

        // Başlık: salt(16) + rs(4) + idlen(1)=65 + sunucunun geçici açık anahtarı
        assertThat(body[20]).isEqualTo((byte) 65);
        assertThat(body[21]).isEqualTo((byte) 0x04);
        assertThat(WebPushCrypto.decrypt(body, browser.getPrivate(), p256dh, auth)).isEqualTo(payload);
    }

    /** RFC 8291 Ek A'daki örnek: aynı girdilerle bayt bayt aynı gövde üretilmeli (tarayıcı uyumluluğu). */
    @Test
    void matchesRfc8291Example() throws Exception {
        byte[] plaintext = "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.US_ASCII);
        byte[] asPublic = b64("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        byte[] asPrivate = b64("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        byte[] uaPublic = b64("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] authSecret = b64("BTBZMqHH6r4Tts7J_aSIgg");
        byte[] salt = b64("DGv6ra1nlYgDCS1FRnbzlw");
        String expected = "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN";

        KeyPair ephemeral = new KeyPair(WebPushCrypto.publicKeyFromRaw(asPublic), privateKeyFromRaw(asPrivate));
        byte[] body = WebPushCrypto.encrypt(plaintext, uaPublic, authSecret, ephemeral, salt);

        assertThat(WebPushCrypto.base64Url(body)).isEqualTo(expected);
    }

    private static byte[] b64(String text) {
        return WebPushCrypto.fromBase64Url(text);
    }

    private static java.security.PrivateKey privateKeyFromRaw(byte[] d) throws Exception {
        java.security.spec.ECParameterSpec params =
                ((java.security.interfaces.ECPublicKey) WebPushCrypto.generateKeyPair().getPublic()).getParams();
        return java.security.KeyFactory.getInstance("EC")
                .generatePrivate(new java.security.spec.ECPrivateKeySpec(new java.math.BigInteger(1, d), params));
    }

    @Test
    void wrongAuthSecretCannotDecrypt() {
        KeyPair browser = WebPushCrypto.generateKeyPair();
        byte[] p256dh = WebPushCrypto.rawPublicKey(browser.getPublic());
        byte[] body = WebPushCrypto.encrypt("gizli".getBytes(StandardCharsets.UTF_8), p256dh, new byte[16]);

        byte[] otherAuth = new byte[16];
        otherAuth[0] = 1;
        assertThatThrownBy(() -> WebPushCrypto.decrypt(body, browser.getPrivate(), p256dh, otherAuth))
                .isInstanceOf(java.security.GeneralSecurityException.class);
    }

    @Test
    void rawPublicKeyRoundTrips() {
        KeyPair pair = WebPushCrypto.generateKeyPair();
        byte[] raw = WebPushCrypto.rawPublicKey(pair.getPublic());

        assertThat(raw).hasSize(65);
        assertThat(WebPushCrypto.rawPublicKey(WebPushCrypto.publicKeyFromRaw(raw))).isEqualTo(raw);
    }

    @Test
    void vapidJwtIsSignedWithServerKey() throws Exception {
        KeyPair server = WebPushCrypto.generateKeyPair();
        String jwt = WebPushCrypto.vapidJwt("https://fcm.googleapis.com", "mailto:test@example.com", 1_900_000_000L,
                server.getPrivate());

        String[] parts = jwt.split("\\.");
        assertThat(parts).hasSize(3);
        assertThat(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8))
                .isEqualTo("{\"aud\":\"https://fcm.googleapis.com\",\"exp\":1900000000,\"sub\":\"mailto:test@example.com\"}");

        byte[] signatureBytes = Base64.getUrlDecoder().decode(parts[2]);
        assertThat(signatureBytes).hasSize(64);
        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(server.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(signatureBytes)).isTrue();
    }
}
