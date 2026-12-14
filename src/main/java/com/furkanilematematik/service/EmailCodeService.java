package com.furkanilematematik.service;

import com.furkanilematematik.domain.EmailCode;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.EmailCodeRepository;
import com.furkanilematematik.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/**
 * E-postaya giden 6 haneli kodlar: kayıtta e-posta doğrulama ve "Şifremi unuttum".
 * Kod 15 dakika geçerli, en fazla 5 yanlış deneme; yeni kod 60 saniyede bir, saatte en fazla 5 kez istenebilir.
 * Sadece en son gönderilen kod geçerlidir. E-posta kapalıysa doğrulama atlanır.
 */
@Service
public class EmailCodeService {

    private static final Logger log = LoggerFactory.getLogger(EmailCodeService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    public static final Duration TTL = Duration.ofMinutes(15);
    public static final int MAX_ATTEMPTS = 5;
    public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    public static final int HOURLY_LIMIT = 5;

    /** Şifre sıfırlamada her hata aynı mesajı verir (hangi e-postanın kayıtlı olduğu anlaşılmasın). */
    static final String RESET_FAILED = "Kod yanlış ya da süresi dolmuş. Kontrol et ya da yeni kod iste.";

    private final EmailCodeRepository codes;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final MailService mail;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Autowired
    public EmailCodeService(EmailCodeRepository codes, UserRepository users, PasswordEncoder passwordEncoder,
                            MailService mail, ApplicationEventPublisher events) {
        this(codes, users, passwordEncoder, mail, events, Clock.systemUTC());
    }

    EmailCodeService(EmailCodeRepository codes, UserRepository users, PasswordEncoder passwordEncoder,
                     MailService mail, ApplicationEventPublisher events, Clock clock) {
        this.codes = codes;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.mail = mail;
        this.events = events;
        this.clock = clock;
    }

    /** Kod e-postası: kayıt kesinleşince arka planda gönderilir. */
    public record CodeIssued(String to, String name, EmailCode.Purpose purpose, String code) {
        @Override
        public String toString() {
            return "CodeIssued[to=" + to + ", purpose=" + purpose + "]"; // kod günlüğe düşmesin
        }
    }

    public boolean isMailEnabled() {
        return mail.isEnabled();
    }

    // ---------- E-posta doğrulama ----------

    /** Yeni kayıt: e-posta açıksa doğrulama kodu gönderir, kapalıysa hesabı hemen doğrulanmış sayar. */
    @Transactional
    public void startVerification(User user) {
        if (!user.isEmailVerificationPending()) {
            return;
        }
        if (mail.isEnabled()) {
            issue(user, EmailCode.Purpose.VERIFY_EMAIL);
        } else {
            user.setEmailVerifiedAt(clock.instant());
        }
    }

    @Transactional
    public void resendVerification(Long userId) {
        User user = user(userId);
        if (user.isEmailVerificationPending()) {
            issue(user, EmailCode.Purpose.VERIFY_EMAIL);
        }
    }

    /** Yanlış denemeler kaydedilsin diye hata durumunda da işlem geri alınmaz. */
    @Transactional(noRollbackFor = BusinessException.class)
    public void verifyEmail(Long userId, String code) {
        User user = user(userId);
        if (!user.isEmailVerificationPending()) {
            return;
        }
        consume(userId, EmailCode.Purpose.VERIFY_EMAIL, code);
        user.setEmailVerifiedAt(clock.instant());
    }

    /** E-posta kapatıldıysa bekleyen kullanıcı takılı kalmasın. */
    @Transactional
    public void markVerified(Long userId) {
        User user = user(userId);
        if (user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(clock.instant());
        }
    }

    /** Yeni kod istemeden önce kaç saniye beklenmeli (0 = hemen). */
    public long resendWaitSeconds(Long userId, EmailCode.Purpose purpose) {
        return codes.findFirstByUserIdAndPurposeOrderByCreatedAtDescIdDesc(userId, purpose)
                .map(last -> Math.max(0, RESEND_COOLDOWN.minus(Duration.between(last.getCreatedAt(), clock.instant()))
                        .toSeconds()))
                .orElse(0L);
    }

    // ---------- Şifremi unuttum ----------

    /**
     * Bu e-postayla açık bir hesap varsa sıfırlama kodu gönderir. Hesap yoksa ya da sınır dolduysa sessizce geçer:
     * ekranda her durumda aynı mesaj görünür.
     */
    @Transactional
    public void requestPasswordReset(String email) {
        Optional<User> user = resettable(email);
        if (user.isEmpty()) {
            return;
        }
        String blocked = blockReason(user.get().getId(), EmailCode.Purpose.RESET_PASSWORD, clock.instant());
        if (blocked != null) {
            log.info("Şifre sıfırlama kodu sınırı dolu, gönderilmedi (kullanıcı {})", user.get().getId());
            return;
        }
        issue(user.get(), EmailCode.Purpose.RESET_PASSWORD);
    }

    /** Kod doğruysa yeni şifreyi kaydeder. Yanlış denemeler kaydedilir. */
    @Transactional(noRollbackFor = BusinessException.class)
    public void resetPassword(String email, String code, String newPassword, String repeat) {
        AccountService.checkNewPassword(newPassword, repeat);
        User user = resettable(email).orElseThrow(() -> new BusinessException(RESET_FAILED));
        try {
            consume(user.getId(), EmailCode.Purpose.RESET_PASSWORD, code);
        } catch (BusinessException e) {
            throw new BusinessException(RESET_FAILED);
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        if (user.getEmailVerifiedAt() == null) {
            // Koda ulaşabildiğine göre e-posta onun
            user.setEmailVerifiedAt(clock.instant());
        }
    }

    // ---------- Kod üretme ve kontrol ----------

    void issue(User user, EmailCode.Purpose purpose) {
        Instant now = clock.instant();
        String blocked = blockReason(user.getId(), purpose, now);
        if (blocked != null) {
            throw new BusinessException(blocked);
        }
        String code = newCode();
        codes.save(new EmailCode(user, purpose, hash(user.getId(), purpose, code), now, now.plus(TTL)));
        events.publishEvent(new CodeIssued(user.getEmail(), user.getFullName(), purpose, code));
    }

    /** Neden yeni kod gönderilemez; gönderilebilirse null. */
    private String blockReason(Long userId, EmailCode.Purpose purpose, Instant now) {
        Optional<EmailCode> last = codes.findFirstByUserIdAndPurposeOrderByCreatedAtDescIdDesc(userId, purpose);
        if (last.isPresent()) {
            long wait = RESEND_COOLDOWN.minus(Duration.between(last.get().getCreatedAt(), now)).toSeconds();
            if (wait > 0) {
                return "Yeni kodu " + wait + " saniye sonra isteyebilirsin.";
            }
        }
        if (codes.countByUserIdAndPurposeAndCreatedAtAfter(userId, purpose, now.minus(Duration.ofHours(1))) >= HOURLY_LIMIT) {
            return "Çok fazla kod istedin. Biraz bekleyip bir saat içinde tekrar dene.";
        }
        return null;
    }

    /** En son kodu kontrol eder; doğruysa kullanılmış sayar, yanlışsa deneme hakkından düşer. */
    void consume(Long userId, EmailCode.Purpose purpose, String rawCode) {
        Instant now = clock.instant();
        EmailCode current = codes.findFirstByUserIdAndPurposeOrderByCreatedAtDescIdDesc(userId, purpose)
                .filter(c -> !c.isUsed())
                .orElseThrow(() -> new BusinessException("Geçerli bir kodun yok. Yeni kod iste."));
        if (current.isExpired(now)) {
            throw new BusinessException("Kodun süresi doldu. Yeni kod iste.");
        }
        if (current.getAttempts() >= MAX_ATTEMPTS) {
            throw new BusinessException("Çok fazla yanlış deneme yaptın. Yeni kod iste.");
        }
        String code = rawCode == null ? "" : rawCode.replaceAll("\\s", "");
        boolean matches = code.matches("\\d{6}") && MessageDigest.isEqual(
                hash(userId, purpose, code).getBytes(StandardCharsets.US_ASCII),
                current.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!matches) {
            current.failedAttempt();
            int left = MAX_ATTEMPTS - current.getAttempts();
            throw new BusinessException(left > 0
                    ? "Kod yanlış. " + left + " deneme hakkın kaldı."
                    : "Kod yanlış ve deneme hakkın bitti. Yeni kod iste.");
        }
        current.markUsed(now);
    }

    private Optional<User> resettable(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return users.findByEmail(email.strip().toLowerCase(Locale.ROOT))
                .filter(u -> !u.isUsernameLogin() && !u.isDisabled());
    }

    private User user(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    static String newCode() {
        return "%06d".formatted(RANDOM.nextInt(1_000_000));
    }

    /** Kullanıcı ve amaçla birlikte özetlenir: aynı kod başka hesapta/amaçta aynı özeti vermez. */
    static String hash(Long userId, EmailCode.Purpose purpose, String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((userId + ":" + purpose.name() + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------- E-posta gönderimi ----------

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void sendCode(CodeIssued issued) {
        mail.send(issued.to(), subject(issued), body(issued));
    }

    static String subject(CodeIssued issued) {
        return issued.purpose() == EmailCode.Purpose.VERIFY_EMAIL
                ? issued.code() + " · E-posta doğrulama kodun"
                : issued.code() + " · Şifre yenileme kodun";
    }

    static String body(CodeIssued issued) {
        String purpose = issued.purpose() == EmailCode.Purpose.VERIFY_EMAIL
                ? "E-posta adresini doğrulamak için kodun:"
                : "Şifreni yenilemek için kodun:";
        return "Merhaba " + issued.name() + ",\n\n"
                + purpose + "\n\n"
                + "    " + issued.code() + "\n\n"
                + "Bu kod 15 dakika geçerli.\n\n"
                + "Bu isteği sen yapmadıysan bu e-postayı yok sayabilirsin.\n\n"
                + "Furkan ile Matematik\n";
    }

    /** Eski kodlar bir günden sonra gereksiz. Her gece temizlenir. */
    @Scheduled(cron = "0 30 4 * * *", zone = "Europe/Istanbul")
    @Transactional
    public void deleteOldCodes() {
        int deleted = codes.deleteCreatedBefore(clock.instant().minus(Duration.ofDays(1)));
        if (deleted > 0) {
            log.info("{} eski e-posta kodu silindi", deleted);
        }
    }
}
