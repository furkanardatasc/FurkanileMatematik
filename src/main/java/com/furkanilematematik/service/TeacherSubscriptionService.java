package com.furkanilematematik.service;

import com.furkanilematematik.domain.AppSetting;
import com.furkanilematematik.domain.Money;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.SubscriptionStatus;
import com.furkanilematematik.domain.TeacherSubscriptionPayment;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.AppSettingRepository;
import com.furkanilematematik.repository.TeacherSubscriptionPaymentRepository;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Öğretmen üyeliği (aylık sabit ücret). Varsayılan olarak kapalıdır. Açıkken öğretmen yöneticinin IBAN'ına havale
 * yapıp "Ödedim" der, yönetici onaylar. Ödemeyen öğretmen kilitlenmez; ayın 7'sinden sonra sadece hatırlatma görür.
 * Yönetici hiç ödemez.
 */
@Service
public class TeacherSubscriptionService {

    static final String FEE_ENABLED = "teacher_fee_enabled";
    static final String MONTHLY_FEE = "teacher_monthly_fee";
    /** Ayın bu gününe kadar hatırlatma gösterilmez. */
    public static final int GRACE_DAY = 7;
    private static final BigDecimal MAX_FEE = new BigDecimal("100000");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("tr-TR"));

    private final AppSettingRepository settings;
    private final TeacherSubscriptionPaymentRepository payments;
    private final UserRepository users;
    private final NotificationService notifications;
    private final FileStorageService storage;
    private final Clock clock;

    @Autowired
    public TeacherSubscriptionService(AppSettingRepository settings, TeacherSubscriptionPaymentRepository payments,
                                      UserRepository users, NotificationService notifications,
                                      FileStorageService storage) {
        this(settings, payments, users, notifications, storage, Clock.system(TimeLabels.ZONE));
    }

    TeacherSubscriptionService(AppSettingRepository settings, TeacherSubscriptionPaymentRepository payments,
                               UserRepository users, NotificationService notifications, FileStorageService storage,
                               Clock clock) {
        this.settings = settings;
        this.payments = payments;
        this.users = users;
        this.notifications = notifications;
        this.storage = storage;
        this.clock = clock;
    }

    /** Yönetici ekranındaki satır: öğretmen, bu ayki durumu, bu ayki son bildirimi (yoksa null). */
    public record TeacherRow(User teacher, SubscriptionStatus status, TeacherSubscriptionPayment payment) {
    }

    // ---------- Ayarlar ----------

    public boolean isFeeEnabled() {
        return settings.findById(FEE_ENABLED).map(s -> Boolean.parseBoolean(s.getValue())).orElse(false);
    }

    public BigDecimal monthlyFee() {
        return settings.findById(MONTHLY_FEE).map(s -> parseFee(s.getValue())).orElse(BigDecimal.ZERO);
    }

    @Transactional
    public void updateSettings(boolean enabled, BigDecimal fee) {
        BigDecimal value = fee == null ? BigDecimal.ZERO : fee.setScale(2, RoundingMode.HALF_UP);
        if (value.signum() < 0 || value.compareTo(MAX_FEE) >= 0) {
            throw new BusinessException("Aylık ücret 0 ile 100.000 ₺ arasında olmalı.");
        }
        if (enabled && value.signum() == 0) {
            throw new BusinessException("Ücret almayı açmadan önce aylık ücreti yaz.");
        }
        save(MONTHLY_FEE, value.toPlainString());
        save(FEE_ENABLED, Boolean.toString(enabled));
    }

    // ---------- Durum ----------

    public YearMonth currentPeriod() {
        return YearMonth.now(clock.withZone(TimeLabels.ZONE));
    }

    public String currentPeriodLabel() {
        return MONTH.format(currentPeriod());
    }

    /** Ödemeleri verilen aya ait olmalı. */
    static SubscriptionStatus statusOf(boolean admin, boolean feeEnabled,
                                       Collection<TeacherSubscriptionPayment> periodPayments) {
        if (admin) {
            return SubscriptionStatus.EXEMPT;
        }
        if (!feeEnabled) {
            return SubscriptionStatus.FREE;
        }
        if (periodPayments.stream().anyMatch(TeacherSubscriptionPayment::isConfirmed)) {
            return SubscriptionStatus.PAID;
        }
        if (periodPayments.stream().anyMatch(TeacherSubscriptionPayment::isPending)) {
            return SubscriptionStatus.PENDING;
        }
        return SubscriptionStatus.UNPAID;
    }

    /** Ödemedi ve ayın 7'si geçti: hatırlatma bandı gösterilir (öğretmen kilitlenmez). */
    static boolean reminderDue(SubscriptionStatus status, LocalDate today) {
        return status == SubscriptionStatus.UNPAID && today.getDayOfMonth() > GRACE_DAY;
    }

    public SubscriptionStatus statusOf(User teacher, YearMonth period) {
        boolean enabled = !teacher.isAdmin() && isFeeEnabled();
        List<TeacherSubscriptionPayment> list = enabled
                ? payments.findByTeacherIdAndPeriodOrderByReportedAtDesc(teacher.getId(), period.toString())
                : List.of();
        return statusOf(teacher.isAdmin(), enabled, list);
    }

    /** Öğretmen sayfalarının üstündeki hatırlatma gösterilsin mi. Yönetici, onay bekleyen öğretmen hariç. */
    public boolean isReminderDue(User user) {
        if (user == null || !user.isTeacher() || user.isAdmin() || user.isPending() || !isFeeEnabled()) {
            return false;
        }
        LocalDate today = LocalDate.now(clock.withZone(TimeLabels.ZONE));
        if (today.getDayOfMonth() <= GRACE_DAY) {
            return false;
        }
        return reminderDue(statusOf(user, YearMonth.from(today)), today);
    }

    /** Yönetici ekranı: yönetici olmayan aktif öğretmenlerin bu ayki durumu. */
    public List<TeacherRow> overview(YearMonth period) {
        boolean enabled = isFeeEnabled();
        Map<Long, List<TeacherSubscriptionPayment>> byTeacher = payments.findByPeriodOrderByReportedAtDesc(period.toString())
                .stream().collect(Collectors.groupingBy(p -> p.getTeacher().getId()));
        return users.findByRoleAndStatusOrderByCreatedAtAsc(Role.TEACHER, UserStatus.ACTIVE).stream()
                .filter(t -> !t.isAdmin())
                .map(t -> {
                    List<TeacherSubscriptionPayment> list = byTeacher.getOrDefault(t.getId(), List.of());
                    return new TeacherRow(t, statusOf(false, enabled, list), list.isEmpty() ? null : list.get(0));
                })
                .toList();
    }

    public List<TeacherSubscriptionPayment> pendingReports() {
        return payments.findByStatusOrderByReportedAtAsc(TeacherSubscriptionPayment.Status.PENDING);
    }

    public List<TeacherSubscriptionPayment> history(Long teacherId) {
        return payments.findByTeacherIdOrderByReportedAtDesc(teacherId);
    }

    /** Ödemenin yapılacağı hesap: ilk yöneticinin IBAN'ı. */
    public Optional<User> payee() {
        return users.findFirstByAdminTrueOrderByIdAsc();
    }

    /** Havale açıklamasına yazılması önerilen metin. */
    public String transferDescription(User teacher) {
        return "Üyelik " + currentPeriodLabel() + " - " + teacher.getFullName();
    }

    // ---------- Öğretmen: "Ödedim" ----------

    @Transactional
    public TeacherSubscriptionPayment report(Long teacherId, MultipartFile receipt) {
        User teacher = users.findById(teacherId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!teacher.isTeacher() || teacher.isAdmin() || teacher.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!isFeeEnabled()) {
            throw new BusinessException("Şu an ücretsiz kullanıyorsun; ödeme yapman gerekmiyor.");
        }
        YearMonth period = currentPeriod();
        if (payments.existsByTeacherIdAndPeriodAndStatusIn(teacherId, period.toString(),
                List.of(TeacherSubscriptionPayment.Status.PENDING, TeacherSubscriptionPayment.Status.CONFIRMED))) {
            throw new BusinessException("Bu ayın ödemesini zaten bildirdin.");
        }
        BigDecimal fee = monthlyFee();
        if (fee.signum() <= 0) {
            throw new BusinessException("Aylık ücret henüz belirlenmemiş. Yöneticiye yaz.");
        }
        String receiptPath = receipt == null || receipt.isEmpty() ? null : storage.storeReceipt(receipt);
        TeacherSubscriptionPayment payment = payments.save(TeacherSubscriptionPayment.reported(teacher, period, fee,
                TeacherSubscriptionPayment.Method.TRANSFER, receiptPath, Instant.now(clock)));

        for (User admin : users.findByAdminTrue()) {
            notifications.notify(admin.getId(), NotificationType.PAYMENT_REPORTED, "Üyelik ödemesi · " + teacher.getFullName(),
                    teacher.getFullName() + " " + payment.getPeriodLabel() + " üyeliği için " + payment.getAmountLabel()
                            + " havale yaptığını bildirdi. Onaylarsan ödendi sayılır.",
                    "/yonetim/uyelikler");
        }
        return payment;
    }

    /** Öğretmen, yönetici henüz onaylamadıysa bildirimini geri çekebilir. */
    @Transactional
    public void cancelReport(Long paymentId, Long teacherId) {
        TeacherSubscriptionPayment payment = payments.findById(paymentId)
                .filter(p -> p.isPending() && p.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        payments.delete(payment);
        storage.deleteQuietly(payment.getReceiptPath());
    }

    // ---------- Yönetici: onay / ret ----------

    @Transactional
    public TeacherSubscriptionPayment confirm(Long paymentId) {
        TeacherSubscriptionPayment payment = pending(paymentId);
        payment.confirm();
        notifications.notify(payment.getTeacher().getId(), NotificationType.PAYMENT_RECORDED, "Üyelik ödemen onaylandı",
                payment.getPeriodLabel() + " üyeliği için " + payment.getAmountLabel() + " ödemen onaylandı. Teşekkürler!",
                "/ogretmen/uyelik");
        return payment;
    }

    @Transactional
    public TeacherSubscriptionPayment reject(Long paymentId, String reason) {
        TeacherSubscriptionPayment payment = pending(paymentId);
        String note = reason == null || reason.isBlank() ? null : reason.strip();
        if (note != null && note.length() > 300) {
            throw new BusinessException("Not çok uzun (en fazla 300 karakter).");
        }
        payment.reject(note);
        notifications.notify(payment.getTeacher().getId(), NotificationType.PAYMENT_REJECTED,
                "Üyelik ödemesi onaylanmadı",
                payment.getPeriodLabel() + " için bildirdiğin " + payment.getAmountLabel() + " onaylanmadı."
                        + (note != null ? " Not: " + note : ""),
                "/ogretmen/uyelik");
        return payment;
    }

    /** Dekontu sadece yönetici ve ödemeyi bildiren öğretmen görebilir. */
    public String receiptFor(Long paymentId, Long viewerId) {
        boolean admin = users.findById(viewerId).map(User::isAdmin).orElse(false);
        return payments.findById(paymentId)
                .filter(TeacherSubscriptionPayment::hasReceipt)
                .filter(p -> admin || p.getTeacher().getId().equals(viewerId))
                .map(TeacherSubscriptionPayment::getReceiptPath)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public String feeLabel() {
        return Money.format(monthlyFee());
    }

    // ---------- Yardımcılar ----------

    private TeacherSubscriptionPayment pending(Long paymentId) {
        TeacherSubscriptionPayment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!payment.isPending()) {
            throw new BusinessException("Bu bildirim zaten sonuçlandırılmış.");
        }
        return payment;
    }

    private void save(String name, String value) {
        AppSetting setting = settings.findById(name).orElseGet(() -> new AppSetting(name, value));
        setting.setValue(value);
        settings.save(setting);
    }

    private static BigDecimal parseFee(String value) {
        try {
            return new BigDecimal(value.strip());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }
}
