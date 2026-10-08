package com.furkanilematematik.push;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Web Push için gereken kriptografi, sadece JDK ile:
 * <ul>
 *   <li>RFC 8291 (aes128gcm): bildirim içeriği tarayıcının açık anahtarıyla şifrelenir; push servisi okuyamaz.</li>
 *   <li>RFC 8292 (VAPID): istek, sunucunun özel anahtarıyla imzalanan kısa bir JWT ile kimliklendirilir.</li>
 * </ul>
 */
public final class WebPushCrypto {

    /** RFC 8188 kayıt boyutu; bildirimler tek kayda sığar. */
    private static final int RECORD_SIZE = 4096;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ECParameterSpec P256;

    static {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            P256 = parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private WebPushCrypto() {
    }

    // ---------- Anahtarlar ----------

    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sıkıştırılmamış P-256 noktası: 0x04 || X(32) || Y(32). Tarayıcı bu biçimi bekler. */
    public static byte[] rawPublicKey(PublicKey key) {
        ECPoint point = ((ECPublicKey) key).getW();
        byte[] raw = new byte[65];
        raw[0] = 0x04;
        copyUnsigned(point.getAffineX(), raw, 1);
        copyUnsigned(point.getAffineY(), raw, 33);
        return raw;
    }

    public static PublicKey publicKeyFromRaw(byte[] raw) {
        if (raw.length != 65 || raw[0] != 0x04) {
            throw new IllegalArgumentException("Geçersiz P-256 açık anahtarı");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(raw, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(raw, 33, 65));
        try {
            return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), P256));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Geçersiz P-256 açık anahtarı", e);
        }
    }

    public static PrivateKey privateKeyFromPkcs8(byte[] encoded) {
        try {
            return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Geçersiz özel anahtar", e);
        }
    }

    private static void copyUnsigned(BigInteger value, byte[] target, int offset) {
        byte[] bytes = value.toByteArray();
        int start = Math.max(0, bytes.length - 32);
        int length = bytes.length - start;
        System.arraycopy(bytes, start, target, offset + 32 - length, length);
    }

    // ---------- RFC 8291: içerik şifreleme ----------

    /**
     * @param uaPublicRaw tarayıcının aboneliğindeki "p256dh" (65 bayt)
     * @param authSecret  tarayıcının aboneliğindeki "auth" (16 bayt)
     * @return push servisine gönderilecek gövde (başlık + şifreli içerik)
     */
    public static byte[] encrypt(byte[] payload, byte[] uaPublicRaw, byte[] authSecret) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return encrypt(payload, uaPublicRaw, authSecret, generateKeyPair(), salt);
    }

    static byte[] encrypt(byte[] payload, byte[] uaPublicRaw, byte[] authSecret, KeyPair ephemeral, byte[] salt) {
        try {
            byte[] asPublicRaw = rawPublicKey(ephemeral.getPublic());
            byte[] ecdhSecret = ecdh(ephemeral.getPrivate(), publicKeyFromRaw(uaPublicRaw));
            byte[][] keyAndNonce = deriveKeyAndNonce(ecdhSecret, authSecret, uaPublicRaw, asPublicRaw, salt);

            // Tek kayıt: içerik + 0x02 (son kayıt işareti), dolgu yok
            byte[] plaintext = Arrays.copyOf(payload, payload.length + 1);
            plaintext[payload.length] = 0x02;
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyAndNonce[0], "AES"), new GCMParameterSpec(128, keyAndNonce[1]));
            byte[] ciphertext = cipher.doFinal(plaintext);

            // RFC 8188 başlığı: salt(16) || rs(4) || idlen(1) || keyid(as_public)
            ByteBuffer body = ByteBuffer.allocate(16 + 4 + 1 + asPublicRaw.length + ciphertext.length);
            body.put(salt).putInt(RECORD_SIZE).put((byte) asPublicRaw.length).put(asPublicRaw).put(ciphertext);
            return body.array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Bildirim şifrelenemedi", e);
        }
    }

    /** Sadece testler için: tarayıcının yapacağı çözme işlemi. */
    static byte[] decrypt(byte[] body, PrivateKey uaPrivate, byte[] uaPublicRaw, byte[] authSecret) throws GeneralSecurityException {
        ByteBuffer buffer = ByteBuffer.wrap(body);
        byte[] salt = new byte[16];
        buffer.get(salt);
        buffer.getInt(); // rs
        byte[] asPublicRaw = new byte[buffer.get()];
        buffer.get(asPublicRaw);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);

        byte[] ecdhSecret = ecdh(uaPrivate, publicKeyFromRaw(asPublicRaw));
        byte[][] keyAndNonce = deriveKeyAndNonce(ecdhSecret, authSecret, uaPublicRaw, asPublicRaw, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyAndNonce[0], "AES"), new GCMParameterSpec(128, keyAndNonce[1]));
        byte[] plaintext = cipher.doFinal(ciphertext);
        int end = plaintext.length - 1;
        while (end >= 0 && plaintext[end] == 0) {
            end--;
        }
        if (end < 0 || plaintext[end] != 0x02) {
            throw new GeneralSecurityException("Kayıt sonu işareti yok");
        }
        return Arrays.copyOf(plaintext, end);
    }

    /** RFC 8291 bölüm 3.4 ve RFC 8188 bölüm 2.2: içerik anahtarı (16 bayt) ve nonce (12 bayt). */
    private static byte[][] deriveKeyAndNonce(byte[] ecdhSecret, byte[] authSecret, byte[] uaPublicRaw,
                                              byte[] asPublicRaw, byte[] salt) throws GeneralSecurityException {
        byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublicRaw, asPublicRaw);
        byte[] ikm = hkdfExpand(hmac(authSecret, ecdhSecret), keyInfo, 32);
        byte[] prk = hmac(salt, ikm);
        byte[] cek = hkdfExpand(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = hkdfExpand(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);
        return new byte[][]{cek, nonce};
    }

    private static byte[] ecdh(PrivateKey privateKey, PublicKey publicKey) throws GeneralSecurityException {
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(privateKey);
        agreement.doPhase(publicKey, true);
        return agreement.generateSecret();
    }

    /** Tek bloklu HKDF-Expand (çıktı ≤ 32 bayt): HMAC(prk, info || 0x01) kırpılır. */
    private static byte[] hkdfExpand(byte[] prk, byte[] info, int length) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(prk, concat(info, new byte[]{1})), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    // ---------- RFC 8292: VAPID ----------

    /**
     * @param audience push servisinin kökü, ör. "https://fcm.googleapis.com"
     * @param subject  iletişim adresi, ör. "mailto:ogretmen@ornek.com"
     */
    public static String vapidJwt(String audience, String subject, long expiresAtEpochSeconds, PrivateKey privateKey) {
        String header = base64Url("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String claims = base64Url(("{\"aud\":\"" + audience + "\",\"exp\":" + expiresAtEpochSeconds
                + ",\"sub\":\"" + subject + "\"}").getBytes(StandardCharsets.UTF_8));
        String signingInput = header + "." + claims;
        try {
            // P1363 biçimi doğrudan JWT'nin istediği r||s (64 bayt) imzasını verir
            Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
            signature.initSign(privateKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + base64Url(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("VAPID imzası oluşturulamadı", e);
        }
    }

    public static String base64Url(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    public static byte[] fromBase64Url(String text) {
        return Base64.getUrlDecoder().decode(text.trim());
    }
}
