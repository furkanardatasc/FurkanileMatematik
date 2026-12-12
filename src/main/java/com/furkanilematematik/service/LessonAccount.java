package com.furkanilematematik.service;

import com.furkanilematematik.domain.LessonSession;
import com.furkanilematematik.domain.Money;
import com.furkanilematematik.domain.Payment;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Bir öğretmen–öğrenci çifti için yapılan dersler, ödemeler ve bakiye. */
public class LessonAccount {

    private static final DateTimeFormatter LAST_PAID = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("tr-TR"));

    private final User teacher;
    private final User student;
    private final BigDecimal fee;
    private final List<LessonSession> sessions;
    private final List<Payment> payments;

    LessonAccount(User teacher, User student, BigDecimal fee, List<LessonSession> sessions, List<Payment> payments) {
        this.teacher = teacher;
        this.student = student;
        this.fee = fee;
        this.sessions = sessions;
        this.payments = payments;
    }

    public BigDecimal getCharged() {
        return sessions.stream().map(LessonSession::getChargedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Sadece onaylanmış ödemeler bakiyeye işlenir. */
    public BigDecimal getPaid() {
        return payments.stream().filter(Payment::isConfirmed).map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Pozitifse ödenmesi gereken tutar, negatifse fazla ödeme (alacak). */
    public BigDecimal getBalance() {
        return getCharged().subtract(getPaid());
    }

    public boolean isInDebt() {
        return getBalance().signum() > 0;
    }

    public boolean isInCredit() {
        return getBalance().signum() < 0;
    }

    public long getDoneCount() {
        return sessions.stream().filter(LessonSession::isDone).count();
    }

    public long getAbsentCount() {
        return sessions.stream().filter(LessonSession::isAbsent).count();
    }

    /** Ücret girilmeden yapılmış dersler (bakiyeye yansımaz). */
    public long getUnpricedCount() {
        return sessions.stream().filter(s -> s.isDone() && s.getFee() == null).count();
    }

    public long getThisMonthCount() {
        LocalDate firstOfMonth = LocalDate.now(TimeLabels.ZONE).withDayOfMonth(1);
        return sessions.stream()
                .filter(LessonSession::isDone)
                .filter(s -> !s.getLessonDate().isBefore(firstOfMonth))
                .count();
    }

    public String getChargedLabel() {
        return Money.format(getCharged());
    }

    public String getPaidLabel() {
        return Money.format(getPaid());
    }

    public String getBalanceLabel() {
        return Money.format(getBalance().abs());
    }

    public String getFeeLabel() {
        return Money.format(fee);
    }

    public User getTeacher() {
        return teacher;
    }

    public User getStudent() {
        return student;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public List<LessonSession> getSessions() {
        return sessions;
    }

    /** Onaylanmış ve reddedilmiş ödemeler (geçmiş). */
    public List<Payment> getPayments() {
        return payments.stream().filter(p -> !p.isPending()).toList();
    }

    /** Velinin bildirdiği, öğretmen onayı bekleyen ödemeler. */
    public List<Payment> getPendingPayments() {
        return payments.stream().filter(Payment::isPending).toList();
    }

    public BigDecimal getPendingTotal() {
        return getPendingPayments().stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public String getPendingTotalLabel() {
        return Money.format(getPendingTotal());
    }

    /** Bekleyen bildirimler onaylanınca da borç kalıyor mu (hatırlatma için). */
    public boolean isInDebtAfterPending() {
        return getBalance().subtract(getPendingTotal()).signum() > 0;
    }

    /** En son onaylanan ödemenin tarihi. */
    public String getLastPaidLabel() {
        return payments.stream().filter(Payment::isConfirmed).map(Payment::getPaidOn)
                .max(LocalDate::compareTo).map(d -> d.format(LAST_PAID)).orElse(null);
    }
}
