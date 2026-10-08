package com.furkanilematematik.service;

import com.furkanilematematik.domain.LessonChange;
import com.furkanilematematik.domain.LessonFee;
import com.furkanilematematik.domain.LessonSession;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Payment;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.domain.WeeklyLessonStatus;
import com.furkanilematematik.repository.LessonChangeRepository;
import com.furkanilematematik.repository.LessonFeeRepository;
import com.furkanilematematik.repository.LessonSessionRepository;
import com.furkanilematematik.repository.PaymentRepository;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.repository.WeeklyLessonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Yapılan dersler ve ödemeler. Haftalık programdaki her ders, saati geçince "yapıldı" olarak kaydedilir
 * (iptal edilen haftalar hariç, taşınanlar yeni saatiyle). Öğretmen not/ödev yazar, "gelmedi" işaretler,
 * ders ücretini ve ödemeleri girer; bakiye bunlardan hesaplanır.
 */
@Service
public class LessonSessionService {

    private static final Logger log = LoggerFactory.getLogger(LessonSessionService.class);
    /** Geriye en fazla bu kadar gün bakılır (uygulama ilk açıldığında çok eski haftalar taranmasın). */
    private static final int SYNC_DAYS_BACK = 120;
    private static final List<WeeklyLessonStatus> COUNTED = List.of(WeeklyLessonStatus.ACTIVE, WeeklyLessonStatus.ENDED);
    private static final int MAX_NOTE = 2000;

    private final WeeklyLessonRepository weeklyLessons;
    private final LessonChangeRepository changes;
    private final LessonSessionRepository sessions;
    private final LessonFeeRepository fees;
    private final PaymentRepository payments;
    private final UserRepository users;
    private final NotificationService notifications;

    public LessonSessionService(WeeklyLessonRepository weeklyLessons, LessonChangeRepository changes,
                                LessonSessionRepository sessions, LessonFeeRepository fees, PaymentRepository payments,
                                UserRepository users, NotificationService notifications) {
        this.weeklyLessons = weeklyLessons;
        this.changes = changes;
        this.sessions = sessions;
        this.fees = fees;
        this.payments = payments;
        this.users = users;
        this.notifications = notifications;
    }

    // ---------- Geçmiş dersleri kaydetme ----------

    @Scheduled(cron = "0 5 * * * *", zone = "Europe/Istanbul")
    @Transactional
    public void syncAllHourly() {
        syncAll();
    }

    @Transactional
    public void syncAll() {
        sync(weeklyLessons.findByStatusIn(COUNTED));
    }

    @Transactional
    public void syncForTeacher(Long teacherId) {
        sync(weeklyLessons.findByTeacherIdAndStatusIn(teacherId, COUNTED));
    }

    @Transactional
    public void syncForStudent(Long studentId) {
        sync(weeklyLessons.findByStudentIdAndStatusIn(studentId, COUNTED));
    }

    /** Aynı anda iki istek aynı dersi iki kez kaydetmesin diye tek sıra. */
    synchronized void sync(List<WeeklyLesson> lessons) {
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(TimeLabels.ZONE);
        int created = 0;
        for (WeeklyLesson lesson : lessons) {
            if (lesson.getActiveFrom() == null) {
                continue;
            }
            LocalDate from = max(lesson.getActiveFrom().atZone(TimeLabels.ZONE).toLocalDate(), today.minusDays(SYNC_DAYS_BACK));
            LocalDate to = lesson.getEndedAt() == null ? today
                    : min(lesson.getEndedAt().atZone(TimeLabels.ZONE).toLocalDate(), today);
            if (from.isAfter(to)) {
                continue;
            }
            Set<LocalDate> existing = new HashSet<>(sessions.findLessonDates(lesson.getId()));
            Map<LocalDate, LessonChange> changeByDate = changes
                    .findByWeeklyLessonIdInAndLessonDateBetween(List.of(lesson.getId()), from, to).stream()
                    .collect(Collectors.toMap(LessonChange::getLessonDate, Function.identity()));
            BigDecimal fee = currentFee(lesson.getTeacher().getId(), lesson.getStudent().getId());

            for (LocalDate date = from.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(lesson.getDayOfWeek())));
                 !date.isAfter(to); date = date.plusWeeks(1)) {
                if (existing.contains(date)) {
                    continue;
                }
                LessonChange change = changeByDate.get(date);
                if (change != null && change.isCancelled()) {
                    continue;
                }
                Instant plannedStart = date.atTime(lesson.getStartTime()).atZone(TimeLabels.ZONE).toInstant();
                Instant plannedEnd = date.atTime(lesson.getEndTime()).atZone(TimeLabels.ZONE).toInstant();
                Instant start = change != null ? change.getNewStartsAt() : plannedStart;
                Instant end = change != null ? change.getNewEndsAt() : plannedEnd;
                boolean beforeActive = plannedStart.isBefore(lesson.getActiveFrom());
                boolean afterEnd = lesson.getEndedAt() != null && plannedStart.isAfter(lesson.getEndedAt());
                if (end.isAfter(now) || beforeActive || afterEnd) {
                    continue; // henüz bitmedi ya da ders o tarihte geçerli değildi
                }
                sessions.save(new LessonSession(lesson, date, start, end, fee));
                created++;
            }
        }
        if (created > 0) {
            log.info("{} yapılmış ders kaydedildi", created);
        }
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    // ---------- Ders notu, ödev, yoklama ----------

    public LessonSession teacherSession(Long sessionId, Long teacherId) {
        return sessions.findById(sessionId)
                .filter(s -> s.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** Öğretmenin son 2 haftada not yazmadığı dersler. */
    public List<LessonSession> pendingNotes(Long teacherId) {
        return sessions.findByTeacherIdAndNoteAddedAtIsNullAndStatusAndStartsAtAfterOrderByStartsAtDesc(
                teacherId, LessonSession.Status.DONE, Instant.now().minus(Duration.ofDays(14)));
    }

    @Transactional
    public LessonSession saveNote(Long sessionId, Long teacherId, String summary, String homework, boolean absent) {
        LessonSession session = teacherSession(sessionId, teacherId);
        session.setStatus(absent ? LessonSession.Status.ABSENT : LessonSession.Status.DONE);
        boolean firstNote = session.writeNote(clean(summary), clean(homework));
        if (firstNote) {
            Long studentId = session.getStudent().getId();
            String body = session.getHomework() != null ? "Ödev: " + session.getHomework() : session.getSummary();
            notifications.notify(studentId, NotificationType.LESSON_NOTE, "Ders notu · " + session.getDayLabel(),
                    body, "/ogrenci/takvim#notlar");
            notifications.notifyParents(studentId, null, NotificationType.LESSON_NOTE,
                    session.getStudent().getFullName() + " · ders notu", body, "/veli/cocuk/" + studentId + "#notlar");
        }
        return session;
    }

    public List<LessonSession> recentForStudent(Long studentId) {
        return sessions.findTop20ByStudentIdOrderByStartsAtDesc(studentId);
    }

    public Optional<LessonSession> latestHomework(Long studentId) {
        return sessions.findFirstByStudentIdAndHomeworkIsNotNullOrderByStartsAtDesc(studentId)
                .filter(s -> s.getStartsAt().isAfter(Instant.now().minus(Duration.ofDays(14))));
    }

    // ---------- Ücret ve ödemeler ----------

    public BigDecimal currentFee(Long teacherId, Long studentId) {
        return fees.findById(new LessonFee.Key(teacherId, studentId)).map(LessonFee::getAmount).orElse(null);
    }

    /** Ders ücretini ayarlar; ücretsiz kalmış geçmiş derslere de bu ücreti uygular. */
    @Transactional
    public void setFee(Long teacherId, Long studentId, BigDecimal amount) {
        requireLinked(teacherId, studentId);
        if (amount == null || amount.signum() < 0) {
            throw new BusinessException("Geçerli bir ders ücreti yaz.");
        }
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        fees.findById(new LessonFee.Key(teacherId, studentId)).ifPresentOrElse(
                fee -> fee.setAmount(value),
                () -> fees.save(new LessonFee(teacherId, studentId, value)));
        sessions.fillMissingFees(teacherId, studentId, value);
    }

    @Transactional
    public Payment addPayment(Long teacherId, Long studentId, BigDecimal amount, LocalDate paidOn, String note) {
        requireLinked(teacherId, studentId);
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("Ödeme tutarı sıfırdan büyük olmalı.");
        }
        LocalDate date = paidOn != null ? paidOn : LocalDate.now(TimeLabels.ZONE);
        if (date.isAfter(LocalDate.now(TimeLabels.ZONE))) {
            throw new BusinessException("Ödeme tarihi ileri bir tarih olamaz.");
        }
        User student = users.getReferenceById(studentId);
        Payment payment = payments.save(new Payment(users.getReferenceById(teacherId), student,
                amount.setScale(2, RoundingMode.HALF_UP), date, clean(note, 300)));
        LessonAccount account = account(teacherId, studentId);
        String remaining = account.isInDebt() ? "Kalan: " + account.getBalanceLabel()
                : account.isInCredit() ? "Fazla ödeme: " + account.getBalanceLabel() : "Hesap kapandı.";
        notifications.notifyParents(studentId, null, NotificationType.PAYMENT_RECORDED, "Ödeme kaydedildi",
                student.getFullName() + " için " + payment.getAmountLabel() + " ödeme kaydedildi. " + remaining,
                "/veli/cocuk/" + studentId + "#odeme");
        return payment;
    }

    @Transactional
    public void deletePayment(Long paymentId, Long teacherId) {
        Payment payment = payments.findById(paymentId)
                .filter(p -> p.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        payments.delete(payment);
    }

    public LessonAccount account(Long teacherId, Long studentId) {
        return new LessonAccount(users.getReferenceById(teacherId), users.getReferenceById(studentId),
                currentFee(teacherId, studentId),
                sessions.findByTeacherIdAndStudentIdOrderByStartsAtDesc(teacherId, studentId),
                payments.findByTeacherIdAndStudentIdOrderByPaidOnDescIdDesc(teacherId, studentId));
    }

    private void requireLinked(Long teacherId, Long studentId) {
        if (!users.isLinked(teacherId, studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private static String clean(String text) {
        return clean(text, MAX_NOTE);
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
