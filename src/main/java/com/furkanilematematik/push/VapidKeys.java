package com.furkanilematematik.push;

import com.furkanilematematik.repository.AppKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.KeyPair;
import java.security.PrivateKey;
import java.util.Base64;

/**
 * Sunucunun Web Push (VAPID) anahtar çifti. İlk ihtiyaçta üretilip veritabanına kaydedilir; böylece kurulumda
 * elle anahtar üretmek gerekmez ve sunucu yeniden başlasa da tarayıcı abonelikleri geçerli kalır.
 */
@Component
public class VapidKeys {

    private static final Logger log = LoggerFactory.getLogger(VapidKeys.class);
    private static final String PUBLIC = "vapid_public";
    private static final String PRIVATE = "vapid_private";

    private final AppKeyRepository keys;
    private final TransactionTemplate tx;
    private volatile Loaded loaded;

    public VapidKeys(AppKeyRepository keys, PlatformTransactionManager transactionManager) {
        this.keys = keys;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** Tarayıcıya verilen açık anahtar (applicationServerKey), base64url. */
    public String publicKey() {
        return load().publicKey();
    }

    PrivateKey privateKey() {
        return load().privateKey();
    }

    private Loaded load() {
        Loaded current = loaded;
        if (current == null) {
            synchronized (this) {
                if (loaded == null) {
                    loaded = tx.execute(status -> readOrCreate());
                }
                current = loaded;
            }
        }
        return current;
    }

    private Loaded readOrCreate() {
        AppKey publicKey = keys.findById(PUBLIC).orElse(null);
        AppKey privateKey = keys.findById(PRIVATE).orElse(null);
        if (publicKey == null || privateKey == null) {
            KeyPair pair = WebPushCrypto.generateKeyPair();
            publicKey = keys.save(new AppKey(PUBLIC, WebPushCrypto.base64Url(WebPushCrypto.rawPublicKey(pair.getPublic()))));
            privateKey = keys.save(new AppKey(PRIVATE, Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())));
            log.info("Web Push için yeni VAPID anahtarı üretildi");
        }
        return new Loaded(publicKey.getValue(),
                WebPushCrypto.privateKeyFromPkcs8(Base64.getDecoder().decode(privateKey.getValue())));
    }

    private record Loaded(String publicKey, PrivateKey privateKey) {
    }
}
