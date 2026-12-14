package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Öğretmenin aylık üyelik ödemesi. Öğretmen havale yapıp "Ödedim" der (isteğe bağlı dekontla),
 * yönetici onaylar ya da reddeder. Online ödeme yok.
 */
@Entity
@Table(name = "teacher_subscription_payments")
public class TeacherSubscriptionPayment {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("tr-TR"));

    public enum Status { PENDING, CONFIRMED, REJECTED }

    public enum Method {
        TRANSFER("Havale / EFT"), CARD("Kart");

        private final String label;

        Method(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    /** Ödenen ay, "2026-12" biçiminde. */
    @Column(nullable = false, length = 7)
    private String period;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Method method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.PENDING;

    @Column(name = "receipt_path")
    private String receiptPath;

    @Column(name = "reported_at", nullable = false, updatable = false)
    private Instant reportedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "reject_reason", length = 300)
    private String rejectReason;

    protected TeacherSubscriptionPayment() {
    }

    /** Öğretmenin bildirdiği, yönetici onayı bekleyen ödeme. */
    public static TeacherSubscriptionPayment reported(User teacher, YearMonth period, BigDecimal amount, Method method,
                                                      String receiptPath, Instant now) {
        TeacherSubscriptionPayment payment = new TeacherSubscriptionPayment();
        payment.teacher = teacher;
        payment.period = period.toString();
        payment.amount = amount;
        payment.method = method;
        payment.receiptPath = receiptPath;
        payment.reportedAt = now;
        return payment;
    }

    public void confirm() {
        status = Status.CONFIRMED;
        decidedAt = Instant.now();
        rejectReason = null;
    }

    public void reject(String reason) {
        status = Status.REJECTED;
        decidedAt = Instant.now();
        rejectReason = reason;
    }

    public boolean isPending() {
        return status == Status.PENDING;
    }

    public boolean isConfirmed() {
        return status == Status.CONFIRMED;
    }

    public boolean isRejected() {
        return status == Status.REJECTED;
    }

    public boolean hasReceipt() {
        return receiptPath != null;
    }

    public YearMonth getYearMonth() {
        return YearMonth.parse(period);
    }

    /** "Aralık 2026" */
    public String getPeriodLabel() {
        return MONTH.format(getYearMonth());
    }

    public String getAmountLabel() {
        return Money.format(amount);
    }

    public String getReportedAtLabel() {
        return TimeLabels.full(reportedAt);
    }

    public Long getId() {
        return id;
    }

    public User getTeacher() {
        return teacher;
    }

    public String getPeriod() {
        return period;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Method getMethod() {
        return method;
    }

    public Status getStatus() {
        return status;
    }

    public String getReceiptPath() {
        return receiptPath;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getRejectReason() {
        return rejectReason;
    }
}
