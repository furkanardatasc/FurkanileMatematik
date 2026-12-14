package com.furkanilematematik.service;

import com.furkanilematematik.domain.AppSetting;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.SubscriptionStatus;
import com.furkanilematematik.domain.TeacherSubscriptionPayment;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.AppSettingRepository;
import com.furkanilematematik.repository.TeacherSubscriptionPaymentRepository;
import com.furkanilematematik.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TeacherSubscriptionServiceTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    private final AppSettingRepository settings = mock(AppSettingRepository.class);
    private final TeacherSubscriptionPaymentRepository payments = mock(TeacherSubscriptionPaymentRepository.class);
    private final Map<String, AppSetting> stored = new HashMap<>();

    // ---------- Durum hesabı ----------

    @Test
    void adminIsAlwaysExemptAndDisabledFeeMeansFree() {
        TeacherSubscriptionPayment pending = payment(TeacherSubscriptionPayment.Status.PENDING);
        assertThat(TeacherSubscriptionService.statusOf(true, true, List.of())).isEqualTo(SubscriptionStatus.EXEMPT);
        assertThat(TeacherSubscriptionService.statusOf(false, false, List.of(pending))).isEqualTo(SubscriptionStatus.FREE);
    }

    @Test
    void statusFollowsThisMonthsPayments() {
        TeacherSubscriptionPayment pending = payment(TeacherSubscriptionPayment.Status.PENDING);
        TeacherSubscriptionPayment confirmed = payment(TeacherSubscriptionPayment.Status.CONFIRMED);
        TeacherSubscriptionPayment rejected = payment(TeacherSubscriptionPayment.Status.REJECTED);

        assertThat(TeacherSubscriptionService.statusOf(false, true, List.of())).isEqualTo(SubscriptionStatus.UNPAID);
        assertThat(TeacherSubscriptionService.statusOf(false, true, List.of(rejected))).isEqualTo(SubscriptionStatus.UNPAID);
        assertThat(TeacherSubscriptionService.statusOf(false, true, List.of(rejected, pending)))
                .isEqualTo(SubscriptionStatus.PENDING);
        assertThat(TeacherSubscriptionService.statusOf(false, true, List.of(pending, confirmed)))
                .isEqualTo(SubscriptionStatus.PAID);
    }

    @Test
    void reminderOnlyAfterTheSeventhAndOnlyWhenUnpaid() {
        assertThat(TeacherSubscriptionService.reminderDue(SubscriptionStatus.UNPAID, LocalDate.of(2026, 12, 7))).isFalse();
        assertThat(TeacherSubscriptionService.reminderDue(SubscriptionStatus.UNPAID, LocalDate.of(2026, 12, 8))).isTrue();
        assertThat(TeacherSubscriptionService.reminderDue(SubscriptionStatus.PENDING, LocalDate.of(2026, 12, 20))).isFalse();
        assertThat(TeacherSubscriptionService.reminderDue(SubscriptionStatus.PAID, LocalDate.of(2026, 12, 20))).isFalse();
        assertThat(TeacherSubscriptionService.reminderDue(SubscriptionStatus.FREE, LocalDate.of(2026, 12, 20))).isFalse();
    }

    @Test
    void reminderUsesSettingsAndSkipsAdmin() {
        TeacherSubscriptionService service = service(LocalDate.of(2026, 12, 13));
        User teacher = teacher(5L, false);
        User admin = teacher(1L, true);
        when(payments.findByTeacherIdAndPeriodOrderByReportedAtDesc(anyLong(), anyString())).thenReturn(List.of());

        // Varsayılan: kapalı → kimse hatırlatma görmez
        stored.put("teacher_fee_enabled", new AppSetting("teacher_fee_enabled", "false"));
        assertThat(service.isReminderDue(teacher)).isFalse();
        assertThat(service.statusOf(teacher, DECEMBER)).isEqualTo(SubscriptionStatus.FREE);

        service.updateSettings(true, new BigDecimal("250"));
        assertThat(service.isFeeEnabled()).isTrue();
        assertThat(service.monthlyFee()).isEqualByComparingTo("250");
        assertThat(service.isReminderDue(teacher)).isTrue();
        assertThat(service.isReminderDue(admin)).isFalse();
        assertThat(service.statusOf(admin, DECEMBER)).isEqualTo(SubscriptionStatus.EXEMPT);

        // Ayın ilk haftasında hatırlatma yok
        assertThat(service(LocalDate.of(2026, 12, 5)).isReminderDue(teacher)).isFalse();
    }

    @Test
    void feeMustBeSetBeforeEnabling() {
        TeacherSubscriptionService service = service(LocalDate.of(2026, 12, 13));
        assertThatThrownBy(() -> service.updateSettings(true, BigDecimal.ZERO)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.updateSettings(true, null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.updateSettings(false, new BigDecimal("-5"))).isInstanceOf(BusinessException.class);
        service.updateSettings(false, new BigDecimal("99.999"));
        assertThat(service.monthlyFee()).isEqualByComparingTo("100.00");
        assertThat(service.isFeeEnabled()).isFalse();
    }

    @Test
    void currentPeriodUsesIstanbulTime() {
        // 31 Aralık 22:30 UTC = 1 Ocak 01:30 İstanbul
        Clock clock = Clock.fixed(Instant.parse("2026-12-31T22:30:00Z"), TimeLabels.ZONE);
        TeacherSubscriptionService service = new TeacherSubscriptionService(settings, payments, mock(UserRepository.class),
                mock(NotificationService.class), mock(FileStorageService.class), clock);
        assertThat(service.currentPeriod()).isEqualTo(YearMonth.of(2027, 1));
    }

    @Test
    void paymentShowsTurkishMonth() {
        assertThat(payment(TeacherSubscriptionPayment.Status.PENDING).getPeriodLabel()).isEqualTo("Aralık 2026");
    }

    // ---------- Yardımcılar ----------

    private TeacherSubscriptionService service(LocalDate today) {
        when(settings.findById(anyString())).thenAnswer(i -> Optional.ofNullable(stored.get(i.<String>getArgument(0))));
        when(settings.save(any(AppSetting.class))).thenAnswer(i -> {
            AppSetting setting = i.getArgument(0);
            stored.put(setting.getName(), setting);
            return setting;
        });
        Clock clock = Clock.fixed(ZonedDateTime.of(today.atTime(12, 0), TimeLabels.ZONE).toInstant(), TimeLabels.ZONE);
        return new TeacherSubscriptionService(settings, payments, mock(UserRepository.class),
                mock(NotificationService.class), mock(FileStorageService.class), clock);
    }

    private static TeacherSubscriptionPayment payment(TeacherSubscriptionPayment.Status status) {
        TeacherSubscriptionPayment payment = TeacherSubscriptionPayment.reported(teacher(5L, false), DECEMBER,
                new BigDecimal("250"), TeacherSubscriptionPayment.Method.TRANSFER, null, Instant.now());
        if (status == TeacherSubscriptionPayment.Status.CONFIRMED) {
            payment.confirm();
        } else if (status == TeacherSubscriptionPayment.Status.REJECTED) {
            payment.reject("Ulaşmadı");
        }
        return payment;
    }

    private static User teacher(Long id, boolean admin) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName("Öğretmen " + id);
        user.setEmail("ogretmen" + id + "@example.test");
        user.setRole(Role.TEACHER);
        user.setStatus(UserStatus.ACTIVE);
        user.setAdmin(admin);
        return user;
    }
}
