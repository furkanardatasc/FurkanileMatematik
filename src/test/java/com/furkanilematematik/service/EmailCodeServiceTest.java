package com.furkanilematematik.service;

import com.furkanilematematik.domain.EmailCode;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.EmailCodeRepository;
import com.furkanilematematik.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailCodeServiceTest {

    /** Testte zamanı ileri sarabilmek için. */
    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-13T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final EmailCodeRepository codes = mock(EmailCodeRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final MailService mail = mock(MailService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final MutableClock clock = new MutableClock();
    private final EmailCodeService service = new EmailCodeService(codes, users, encoder, mail, events, clock);

    private final List<EmailCode> saved = new ArrayList<>();
    private User user;

    @BeforeEach
    void setUp() {
        when(mail.isEnabled()).thenReturn(true);
        when(encoder.encode(anyString())).thenAnswer(i -> "hash:" + i.getArgument(0));
        when(codes.save(any(EmailCode.class))).thenAnswer(i -> {
            saved.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(codes.findFirstByUserIdAndPurposeOrderByCreatedAtDescIdDesc(anyLong(), any())).thenAnswer(i -> saved.stream()
                .filter(c -> c.getUser().getId().equals(i.getArgument(0)) && c.getPurpose() == i.getArgument(1))
                .max(Comparator.comparing(EmailCode::getCreatedAt)));
        when(codes.countByUserIdAndPurposeAndCreatedAtAfter(anyLong(), any(), any())).thenAnswer(i -> saved.stream()
                .filter(c -> c.getUser().getId().equals(i.getArgument(0)) && c.getPurpose() == i.getArgument(1)
                        && c.getCreatedAt().isAfter(i.getArgument(2)))
                .count());

        user = user(7L, "ali@example.test");
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(users.findByEmail("ali@example.test")).thenReturn(Optional.of(user));
    }

    // ---------- Kod üretme ----------

    @Test
    void codeIsSixDigitsAndOnlyItsHashIsStored() {
        assertThat(EmailCodeService.newCode()).matches("\\d{6}");

        service.startVerification(user);

        String code = sentCode();
        assertThat(code).matches("\\d{6}");
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getCodeHash()).hasSize(64).doesNotContain(code)
                .isEqualTo(EmailCodeService.hash(7L, EmailCode.Purpose.VERIFY_EMAIL, code));
        assertThat(saved.get(0).getExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofMinutes(15)));
        assertThat(user.getEmailVerifiedAt()).isNull();
    }

    @Test
    void sameCodeGivesDifferentHashForAnotherUserOrPurpose() {
        String a = EmailCodeService.hash(1L, EmailCode.Purpose.VERIFY_EMAIL, "123456");
        assertThat(a).isNotEqualTo(EmailCodeService.hash(2L, EmailCode.Purpose.VERIFY_EMAIL, "123456"));
        assertThat(a).isNotEqualTo(EmailCodeService.hash(1L, EmailCode.Purpose.RESET_PASSWORD, "123456"));
    }

    @Test
    void mailDisabledSkipsVerification() {
        when(mail.isEnabled()).thenReturn(false);

        service.startVerification(user);

        assertThat(user.getEmailVerifiedAt()).isEqualTo(clock.instant());
        assertThat(user.isEmailVerificationPending()).isFalse();
        assertThat(saved).isEmpty();
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void usernameAccountsNeverNeedVerification() {
        User student = user(8L, "ayse.yilmaz");
        assertThat(student.isEmailVerificationPending()).isFalse();
        service.startVerification(student);
        assertThat(saved).isEmpty();
    }

    // ---------- Doğrulama ----------

    @Test
    void correctCodeVerifiesOnce() {
        service.startVerification(user);
        String code = sentCode();

        clock.advance(Duration.ofMinutes(14));
        service.verifyEmail(7L, code.substring(0, 3) + " " + code.substring(3)); // boşluklu yazılsa da olur

        assertThat(user.getEmailVerifiedAt()).isNotNull();
        assertThat(saved.get(0).isUsed()).isTrue();
        // Kullanılmış kod ikinci kez geçmez
        assertThatThrownBy(() -> service.consume(7L, EmailCode.Purpose.VERIFY_EMAIL, code))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void codeExpiresAfterFifteenMinutes() {
        service.startVerification(user);
        String code = sentCode();

        clock.advance(Duration.ofMinutes(15));

        assertThatThrownBy(() -> service.verifyEmail(7L, code))
                .isInstanceOf(BusinessException.class).hasMessageContaining("süresi doldu");
        assertThat(user.getEmailVerifiedAt()).isNull();
    }

    @Test
    void fiveWrongAttemptsBlockTheCode() {
        service.startVerification(user);
        String code = sentCode();
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 1; i <= 5; i++) {
            int left = 5 - i;
            assertThatThrownBy(() -> service.verifyEmail(7L, wrong))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining(left > 0 ? left + " deneme hakkın kaldı" : "hakkın bitti");
        }
        assertThat(saved.get(0).getAttempts()).isEqualTo(5);

        // Doğru kod da artık geçmez: yeni kod istemeli
        assertThatThrownBy(() -> service.verifyEmail(7L, code))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Yeni kod iste");
        assertThat(user.getEmailVerifiedAt()).isNull();
    }

    @Test
    void onlyTheLatestCodeCounts() {
        service.startVerification(user);
        String first = sentCode();
        clock.advance(Duration.ofSeconds(61));
        service.resendVerification(7L);
        String second = sentCode();

        if (!first.equals(second)) {
            assertThatThrownBy(() -> service.verifyEmail(7L, first)).isInstanceOf(BusinessException.class);
        }
        service.verifyEmail(7L, second);
        assertThat(user.getEmailVerifiedAt()).isNotNull();
    }

    @Test
    void resendHasCooldownAndHourlyLimit() {
        service.startVerification(user);
        assertThat(service.resendWaitSeconds(7L, EmailCode.Purpose.VERIFY_EMAIL)).isEqualTo(60);

        clock.advance(Duration.ofSeconds(30));
        assertThatThrownBy(() -> service.resendVerification(7L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("30 saniye");

        for (int i = 2; i <= 5; i++) {
            clock.advance(Duration.ofSeconds(61));
            service.resendVerification(7L);
        }
        assertThat(saved).hasSize(5);

        clock.advance(Duration.ofSeconds(61));
        assertThatThrownBy(() -> service.resendVerification(7L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Çok fazla");

        clock.advance(Duration.ofHours(1));
        service.resendVerification(7L);
        assertThat(saved).hasSize(6);
    }

    // ---------- Şifremi unuttum ----------

    @Test
    void resetFlowSetsNewPassword() {
        service.requestPasswordReset("  ALI@example.test ");
        String code = sentCode();

        service.resetPassword("ali@example.test", code, "yeni-sifre-1", "yeni-sifre-1");

        assertThat(user.getPasswordHash()).isEqualTo("hash:yeni-sifre-1");
        assertThat(saved.get(0).getPurpose()).isEqualTo(EmailCode.Purpose.RESET_PASSWORD);
        assertThat(saved.get(0).isUsed()).isTrue();
        // Kod bir kez kullanılır
        assertThatThrownBy(() -> service.resetPassword("ali@example.test", code, "baska-sifre-2", "baska-sifre-2"))
                .isInstanceOf(BusinessException.class).hasMessage(EmailCodeService.RESET_FAILED);
    }

    @Test
    void unknownEmailIsSilentAndGivesTheSameError() {
        service.requestPasswordReset("yok@example.test");
        assertThat(saved).isEmpty();
        verify(events, never()).publishEvent(any(Object.class));

        assertThatThrownBy(() -> service.resetPassword("yok@example.test", "123456", "yeni-sifre-1", "yeni-sifre-1"))
                .isInstanceOf(BusinessException.class).hasMessage(EmailCodeService.RESET_FAILED);
    }

    @Test
    void wrongResetCodeGivesNeutralMessageAndCountsAttempt() {
        service.requestPasswordReset("ali@example.test");
        String code = sentCode();
        String wrong = code.equals("000000") ? "111111" : "000000";

        assertThatThrownBy(() -> service.resetPassword("ali@example.test", wrong, "yeni-sifre-1", "yeni-sifre-1"))
                .isInstanceOf(BusinessException.class).hasMessage(EmailCodeService.RESET_FAILED);
        assertThat(saved.get(0).getAttempts()).isEqualTo(1);
        assertThat(user.getPasswordHash()).isEqualTo("eski");
    }

    @Test
    void resetChecksPasswordRulesBeforeUsingTheCode() {
        service.requestPasswordReset("ali@example.test");
        String code = sentCode();

        assertThatThrownBy(() -> service.resetPassword("ali@example.test", code, "kisa", "kisa"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("en az 8");
        assertThatThrownBy(() -> service.resetPassword("ali@example.test", code, "yeni-sifre-1", "yeni-sifre-2"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("tutmuyor");
        assertThat(saved.get(0).getAttempts()).isZero();
        assertThat(saved.get(0).isUsed()).isFalse();
    }

    @Test
    void resetRequestsAreRateLimitedSilently() {
        service.requestPasswordReset("ali@example.test");
        service.requestPasswordReset("ali@example.test"); // 60 sn dolmadı: sessizce geçer
        assertThat(saved).hasSize(1);
    }

    @Test
    void disabledAccountsGetNoResetCode() {
        user.setStatus(UserStatus.DISABLED);
        service.requestPasswordReset("ali@example.test");
        assertThat(saved).isEmpty();
    }

    // ---------- E-posta metni ----------

    @Test
    void mailTextIsFriendlyTurkish() {
        EmailCodeService.CodeIssued issued = new EmailCodeService.CodeIssued("ali@example.test", "Ali",
                EmailCode.Purpose.RESET_PASSWORD, "482913");
        assertThat(EmailCodeService.subject(issued)).contains("482913");
        assertThat(EmailCodeService.body(issued))
                .contains("Merhaba Ali", "482913", "15 dakika",
                        "Bu isteği sen yapmadıysan bu e-postayı yok sayabilirsin.");
        // Olay günlüğe yazılırsa kod görünmesin
        assertThat(issued.toString()).doesNotContain("482913");
    }

    // ---------- Yardımcılar ----------

    private String sentCode() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        List<Object> all = captor.getAllValues();
        return ((EmailCodeService.CodeIssued) all.get(all.size() - 1)).code();
    }

    private static User user(Long id, String email) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName("Ali Kaya");
        user.setEmail(email);
        user.setRole(Role.STUDENT);
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordHash("eski");
        return user;
    }
}
