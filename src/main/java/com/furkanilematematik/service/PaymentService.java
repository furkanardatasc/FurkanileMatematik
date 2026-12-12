package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Payment;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.PaymentRepository;
import com.furkanilematematik.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Ödemeler. Öğretmen aldığı ödemeyi doğrudan girer; veli "ödeme yaptım" diye bildirir (isteğe bağlı dekontla),
 * öğretmen onaylayınca bakiyeye işlenir. Ay sonunda borcu olan velilere hatırlatma gider.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    /** Bir veli aynı anda en fazla bu kadar onay bekleyen bildirim yapabilir. */
    private static final int MAX_PENDING = 5;

    private final PaymentRepository payments;
    private final UserRepository users;
    private final ParentService parents;
    private final LessonSessionService lessons;
    private final NotificationService notifications;
    private final FileStorageService storage;

    public PaymentService(PaymentRepository payments, UserRepository users, ParentService parents,
                          LessonSessionService lessons, NotificationService notifications, FileStorageService storage) {
        this.payments = payments;
        this.users = users;
        this.parents = parents;
        this.lessons = lessons;
        this.notifications = notifications;
        this.storage = storage;
    }

    // ---------- Öğretmen: doğrudan kayıt ----------

    @Transactional
    public Payment addPayment(Long teacherId, Long studentId, BigDecimal amount, LocalDate paidOn, String note) {
        requireLinked(teacherId, studentId);
        Payment payment = payments.save(new Payment(users.getReferenceById(teacherId),
                users.getReferenceById(studentId), validAmount(amount), validDate(paidOn), clean(note)));
        notifyRecorded(payment, "Ödeme kaydedildi");
        return payment;
    }

    @Transactional
    public void deletePayment(Long paymentId, Long teacherId) {
        Payment payment = teacherPayment(paymentId, teacherId);
        payments.delete(payment);
        storage.deleteQuietly(payment.getReceiptPath());
    }

    // ---------- Veli: ödeme bildirimi ----------

    @Transactional
    public Payment report(Long parentId, Long teacherId, Long studentId, BigDecimal amount, LocalDate paidOn,
                          Payment.Method method, String note, MultipartFile receipt) {
        parents.requireChild(parentId, studentId);
        requireLinked(teacherId, studentId);
        if (payments.countByReportedByIdAndStatus(parentId, Payment.Status.PENDING) >= MAX_PENDING) {
            throw new BusinessException("Onay bekleyen çok fazla bildirimin var. Öğretmenin onaylamasını bekle.");
        }
        BigDecimal value = validAmount(amount);
        LocalDate date = validDate(paidOn);
        String receiptPath = receipt == null || receipt.isEmpty() ? null : storage.storeReceipt(receipt);
        User parent = users.getReferenceById(parentId);
        User student = users.getReferenceById(studentId);
        Payment payment = payments.save(Payment.reported(users.getReferenceById(teacherId), student, parent, value,
                date, method == null ? Payment.Method.TRANSFER : method, clean(note), receiptPath));

        notifications.notify(teacherId, NotificationType.PAYMENT_REPORTED, "Ödeme bildirimi · " + student.getFullName(),
                parent.getFullName() + " " + payment.getAmountLabel() + " ödediğini bildirdi ("
                        + payment.getMethod().getLabel() + ", "
                        + payment.getPaidOnLabel() + "). Onaylarsan bakiyeye işlenir.",
                "/ogretmen/ogrenciler/" + studentId + "#odeme");
        return payment;
    }

    /** Veli, öğretmen henüz onaylamadıysa bildirimini geri çekebilir. */
    @Transactional
    public Long cancelReport(Long paymentId, Long parentId) {
        Payment payment = payments.findById(paymentId)
                .filter(p -> p.isPending() && p.getReportedBy() != null && p.getReportedBy().getId().equals(parentId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Long studentId = payment.getStudent().getId();
        payments.delete(payment);
        storage.deleteQuietly(payment.getReceiptPath());
        return studentId;
    }

    // ---------- Öğretmen: onay / ret ----------

    @Transactional
    public Payment confirm(Long paymentId, Long teacherId) {
        Payment payment = pendingPayment(paymentId, teacherId);
        payment.confirm();
        notifyRecorded(payment, "Ödemeniz onaylandı");
        return payment;
    }

    @Transactional
    public Payment reject(Long paymentId, Long teacherId, String reason) {
        Payment payment = pendingPayment(paymentId, teacherId);
        payment.reject(clean(reason));
        Long studentId = payment.getStudent().getId();
        String body = payment.getAmountLabel() + " (" + payment.getPaidOnLabel() + ") bildirimi onaylanmadı."
                + (payment.getRejectReason() != null ? " Not: " + payment.getRejectReason() : "");
        notifications.notify(payment.getReportedBy().getId(), NotificationType.PAYMENT_REJECTED,
                "Ödeme bildirimi onaylanmadı", body, "/veli/cocuk/" + studentId + "#odeme");
        return payment;
    }

    public long pendingCountFor(Long teacherId) {
        return payments.countByTeacherIdAndStatus(teacherId, Payment.Status.PENDING);
    }

    /** Dekontu sadece ödemenin öğretmeni ve öğrencinin velileri görebilir. */
    public String receiptFor(Long paymentId, Long viewerId) {
        Payment payment = payments.findById(paymentId)
                .filter(Payment::hasReceipt)
                .filter(p -> p.getTeacher().getId().equals(viewerId)
                        || parents.isParentOf(viewerId, p.getStudent().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return payment.getReceiptPath();
    }

    // ---------- Öğretmenin ödeme bilgileri ----------

    @Transactional
    public void updateSettings(Long teacherId, String iban, String holder, boolean reminders) {
        User teacher = users.findById(teacherId).orElseThrow();
        teacher.setIban(normalizeIban(iban));
        teacher.setIbanHolder(clean(holder, 100));
        teacher.setPaymentReminders(reminders);
    }

    /** Boşlukları atar, büyük harfe çevirir ve IBAN kontrol hanesini doğrular. Boşsa null. */
    static String normalizeIban(String iban) {
        if (iban == null || iban.isBlank()) {
            return null;
        }
        String value = iban.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z]{2}\\d{2}[A-Z0-9]{10,30}") || (value.startsWith("TR") && value.length() != 26)) {
            throw new BusinessException("IBAN geçerli görünmüyor. TR ile başlayan 26 karakteri kontrol et.");
        }
        StringBuilder digits = new StringBuilder();
        for (char c : (value.substring(4) + value.substring(0, 4)).toCharArray()) {
            digits.append(Character.isDigit(c) ? String.valueOf(c) : String.valueOf(c - 'A' + 10));
        }
        if (!new BigInteger(digits.toString()).mod(BigInteger.valueOf(97)).equals(BigInteger.ONE)) {
            throw new BusinessException("IBAN'da bir hata var (kontrol hanesi tutmuyor). Rakamları tekrar kontrol et.");
        }
        return value;
    }

    // ---------- Ay sonu hatırlatması ----------

    @Scheduled(cron = "${app.payment-reminder.cron}", zone = "Europe/Istanbul")
    @Transactional
    public void sendMonthEndReminders() {
        int sent = 0;
        for (User teacher : users.findByRoleAndStatusOrderByCreatedAtAsc(Role.TEACHER, UserStatus.ACTIVE)) {
            if (!teacher.isPaymentReminders()) {
                continue;
            }
            lessons.syncForTeacher(teacher.getId());
            for (User student : users.findStudentsOf(teacher.getId())) {
                LessonAccount account = lessons.account(teacher.getId(), student.getId());
                if (!account.isInDebtAfterPending()) {
                    continue;
                }
                notifications.notifyParents(student.getId(), null, NotificationType.PAYMENT_DUE,
                        "Ders ücreti hatırlatması",
                        student.getFullName() + " · " + teacher.getFullName() + ": ödenecek " + account.getBalanceLabel()
                                + ". Ödeme yaptıysanız uygulamadan bildirebilirsiniz.",
                        "/veli/cocuk/" + student.getId() + "#odeme");
                sent++;
            }
        }
        if (sent > 0) {
            log.info("{} öğrencinin velisine ödeme hatırlatması gönderildi", sent);
        }
    }

    // ---------- Yardımcılar ----------

    private void notifyRecorded(Payment payment, String title) {
        Long teacherId = payment.getTeacher().getId();
        Long studentId = payment.getStudent().getId();
        LessonAccount account = lessons.account(teacherId, studentId);
        String remaining = account.isInDebt() ? "Kalan: " + account.getBalanceLabel()
                : account.isInCredit() ? "Fazla ödeme: " + account.getBalanceLabel() : "Hesap kapandı.";
        notifications.notifyParents(studentId, null, NotificationType.PAYMENT_RECORDED, title,
                payment.getStudent().getFullName() + " için " + payment.getAmountLabel() + " ödeme kaydedildi. " + remaining,
                "/veli/cocuk/" + studentId + "#odeme");
    }

    private Payment teacherPayment(Long paymentId, Long teacherId) {
        return payments.findById(paymentId)
                .filter(p -> p.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Payment pendingPayment(Long paymentId, Long teacherId) {
        Payment payment = teacherPayment(paymentId, teacherId);
        if (!payment.isPending()) {
            throw new BusinessException("Bu bildirim zaten sonuçlandırılmış.");
        }
        return payment;
    }

    private void requireLinked(Long teacherId, Long studentId) {
        if (!users.isLinked(teacherId, studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private static BigDecimal validAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("Ödeme tutarı sıfırdan büyük olmalı.");
        }
        if (amount.compareTo(new BigDecimal("1000000")) >= 0) {
            throw new BusinessException("Ödeme tutarı çok büyük.");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static LocalDate validDate(LocalDate paidOn) {
        LocalDate today = LocalDate.now(TimeLabels.ZONE);
        LocalDate date = paidOn != null ? paidOn : today;
        if (date.isAfter(today)) {
            throw new BusinessException("Ödeme tarihi ileri bir tarih olamaz.");
        }
        if (date.isBefore(today.minusYears(1))) {
            throw new BusinessException("Ödeme tarihi bir yıldan eski olamaz.");
        }
        return date;
    }

    private static String clean(String text) {
        return clean(text, 300);
    }

    private static String clean(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (value.length() > max) {
            throw new BusinessException("Metin çok uzun (en fazla " + max + " karakter).");
        }
        return value;
    }
}
