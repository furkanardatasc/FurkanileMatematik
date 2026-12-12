package com.furkanilematematik.video;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Görüntülü ders ayarları. İki yol var:
 * <ul>
 *     <li><b>8x8 JaaS</b> (bulut, ücretsiz pakette ayda 25 kişi): {@code JAAS_APP_ID} (vpaas-magic-cookie-...),
 *     {@code JAAS_KEY_ID} (8x8 panelindeki anahtar kimliği) ve {@code JAAS_PRIVATE_KEY} (PKCS#8 özel anahtarın
 *     base64 hali, sadece sunucuda). Üçü doluysa bu yol kullanılır; jetonlar RS256 ile imzalanır.</li>
 *     <li><b>Kendi Jitsi sunucumuz</b>: {@code VIDEO_DOMAIN} + {@code JITSI_APP_ID} + {@code JITSI_JWT_SECRET} (HS256).
 *     Gizli anahtar boşsa jetonsuz bağlanılır (yalnızca yerelde deneme için).</li>
 * </ul>
 * Hiçbiri yoksa görüntülü ders kapalıdır; tahta ve mesajlaşma yine çalışır.
 */
@Component
public class JitsiConfig {

    static final String JAAS_DOMAIN = "8x8.vc";

    private final String domain;
    private final String appId;
    private final String secret;
    private final String jaasAppId;
    private final String jaasKeyId;
    private final String jaasPrivateKey;

    public JitsiConfig(@Value("${app.video.domain:}") String domain,
                       @Value("${app.video.app-id:furkanilematematik}") String appId,
                       @Value("${app.video.jwt-secret:}") String secret,
                       @Value("${app.video.jaas.app-id:}") String jaasAppId,
                       @Value("${app.video.jaas.key-id:}") String jaasKeyId,
                       @Value("${app.video.jaas.private-key:}") String jaasPrivateKey) {
        this.domain = domain.strip();
        this.appId = appId.strip();
        this.secret = secret.strip();
        this.jaasAppId = jaasAppId.strip();
        this.jaasKeyId = jaasKeyId.strip();
        this.jaasPrivateKey = jaasPrivateKey.replaceAll("\\s", "");
    }

    public boolean isJaas() {
        return StringUtils.hasText(jaasAppId) && StringUtils.hasText(jaasKeyId) && StringUtils.hasText(jaasPrivateKey);
    }

    public boolean isEnabled() {
        return isJaas() || StringUtils.hasText(domain);
    }

    public boolean usesTokens() {
        return isJaas() || StringUtils.hasText(secret);
    }

    public String getDomain() {
        return isJaas() ? JAAS_DOMAIN : domain;
    }

    /** Jitsi'nin sayfaya gömme betiği. */
    public String getScriptUrl() {
        return isJaas()
                ? "https://" + JAAS_DOMAIN + "/" + jaasAppId + "/external_api.js"
                : "https://" + domain + "/external_api.js";
    }

    /** Odanın Jitsi'deki tam adı (JaaS'ta hesap kimliği önüne eklenir). */
    public String roomName(String room) {
        return isJaas() ? jaasAppId + "/" + room : room;
    }

    String getAppId() {
        return appId;
    }

    String getSecret() {
        return secret;
    }

    String getJaasAppId() {
        return jaasAppId;
    }

    String getJaasKeyId() {
        return jaasKeyId;
    }

    String getJaasPrivateKey() {
        return jaasPrivateKey;
    }
}
