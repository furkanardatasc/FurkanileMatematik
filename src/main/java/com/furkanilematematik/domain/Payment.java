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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Ödeme kaydı (online ödeme yok, sadece takip). Öğretmenin girdiği ödeme doğrudan onaylıdır; velinin bildirdiği
 * ödeme öğretmen onaylayana kadar bakiyeye işlenmez.
 */
@Entity
@Table(name = "payments")
public class Payment {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr-TR"));

    public enum Status { PENDING, CONFIRMED, REJECTED }

    public enum Method {
        TRANSFER("Havale / EFT"), CASH("Nakit"), OTHER("Diğer");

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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    @Column(length = 300)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.CONFIRMED;

    /** Velinin bildirdiği ödemede veli; öğretmenin girdiğinde boş. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_by")
    private User reportedBy;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Method method;

    /** Velinin eklediği dekont (fotoğraf ya da PDF). */
    @Column(name = "receipt_path")
    private String receiptPath;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "reject_reason", length = 300)
    private String rejectReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Payment() {
    }

    public Payment(User teacher, User student, BigDecimal amount, LocalDate paidOn, String note) {
        this.teacher = teacher;
        this.student = student;
        this.amount = amount;
        this.paidOn = paidOn;
        this.note = note;
    }

    /** Velinin bildirdiği, öğretmen onayı bekleyen ödeme. */
    public static Payment reported(User teacher, User student, User parent, BigDecimal amount, LocalDate paidOn,
                                   Method method, String note, String receiptPath) {
        Payment payment = new Payment(teacher, student, amount, paidOn, note);
        payment.status = Status.PENDING;
        payment.reportedBy = parent;
        payment.method = method;
        payment.receiptPath = receiptPath;
        return payment;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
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

    public String getAmountLabel() {
        return Money.format(amount);
    }

    public String getPaidOnLabel() {
        return DATE.format(paidOn);
    }

    public Long getId() {
        return id;
    }

    public User getTeacher() {
        return teacher;
    }

    public User getStudent() {
        return student;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public String getNote() {
        return note;
    }

    public Status getStatus() {
        return status;
    }

    public User getReportedBy() {
        return reportedBy;
    }

    public Method getMethod() {
        return method;
    }

    public String getReceiptPath() {
        return receiptPath;
    }

    public String getRejectReason() {
        return rejectReason;
    }
}
