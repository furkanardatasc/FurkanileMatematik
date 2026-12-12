package com.furkanilematematik.service;

import com.furkanilematematik.domain.AvailabilityRule;
import com.furkanilematematik.domain.LessonChange;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.domain.WeeklyLessonStatus;
import com.furkanilematematik.repository.AvailabilityRuleRepository;
import com.furkanilematematik.repository.LessonChangeRepository;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.repository.WeeklyLessonRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Haftalık sabit özel dersler. Öğrenci öğretmenin müsait saatlerinden haftalık bir saat ister ve öğretmen
 * onaylar, ya da öğretmen saati doğrudan atar. Belirli bir haftayı sadece öğretmen iptal eder ya da taşır.
 */
@Service
public class CalendarService {

    /** Yaklaşan dersler listesinde kaç hafta ileri gösterilir. */
    public static final int WEEKS_AHEAD = 4;
    private static final int MAX_NOTE_LENGTH = 500;
    private static final List<WeeklyLessonStatus> BLOCKING = List.of(WeeklyLessonStatus.REQUESTED, WeeklyLessonStatus.ACTIVE);
    private static final List<WeeklyLessonStatus> ACTIVE = List.of(WeeklyLessonStatus.ACTIVE);
    private static final List<WeeklyLessonStatus> REQUESTED = List.of(WeeklyLessonStatus.REQUESTED);

    private final UserRepository users;
    private final AvailabilityRuleRepository rules;
    private final WeeklyLessonRepository lessons;
    private final LessonChangeRepository changes;
    private final NotificationService notifications;

    public CalendarService(UserRepository users, AvailabilityRuleRepository rules,
                           WeeklyLessonRepository lessons, LessonChangeRepository changes,
                           NotificationService notifications) {
        this.notifications = notifications;
        this.users = users;
        this.rules = rules;
        this.lessons = lessons;
        this.changes = changes;
    }

    // ---------- Boş haftalık saatler ----------

    /** Öğretmenin müsait saatleri, ders süresine bölünmüş ve dolu haftalık derslerden arındırılmış hâli. */
    public List<WeekdaySlots> freeWeeklySlots(User teacher) {
        if (!teacher.isGivesLessons()) {
            return List.of();
        }
        int length = teacher.getLessonMinutes();
        List<WeeklyLesson> busy = lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(teacher.getId(), BLOCKING);

        Map<Integer, Map<LocalTime, WeeklySlot>> byDay = new TreeMap<>();
        for (AvailabilityRule rule : rules.findByTeacherIdOrderByDayOfWeekAscStartTimeAsc(teacher.getId())) {
            int windowEnd = minuteOfDay(rule.getEndTime());
            for (int minute = minuteOfDay(rule.getStartTime()); minute + length <= windowEnd; minute += length) {
                LocalTime start = LocalTime.ofSecondOfDay(minute * 60L);
                LocalTime end = LocalTime.ofSecondOfDay((minute + length) * 60L);
                int day = rule.getDayOfWeek();
                if (busy.stream().noneMatch(l -> l.overlaps(day, start, end))) {
                    byDay.computeIfAbsent(day, d -> new TreeMap<>()).putIfAbsent(start, new WeeklySlot(day, start, end));
                }
            }
        }
        return byDay.entrySet().stream()
                .map(e -> new WeekdaySlots(e.getKey(), new ArrayList<>(e.getValue().values())))
                .toList();
    }

    public WeeklySlot findFreeWeeklySlot(User teacher, int dayOfWeek, LocalTime start) {
        return freeWeeklySlots(teacher).stream()
                .flatMap(day -> day.getSlots().stream())
                .filter(slot -> slot.getDayOfWeek() == dayOfWeek && slot.getStart().equals(start))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Bu saat artık müsait değil. Lütfen başka bir saat seç."));
    }

    private static int minuteOfDay(LocalTime time) {
        return time.toSecondOfDay() / 60;
    }

    // ---------- Öğrenci ----------

    public List<User> lessonTeachersOf(Long studentId) {
        return users.findLessonTeachersOf(studentId);
    }

    /** Öğrencinin onaylı ve onay bekleyen haftalık dersleri. */
    public List<WeeklyLesson> studentLessons(Long studentId) {
        return lessons.findByStudentIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(studentId, BLOCKING);
    }

    @Transactional
    public WeeklyLesson requestWeekly(Long studentId, Long teacherId, int dayOfWeek, LocalTime start, String note) {
        if (!users.isLinked(teacherId, studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        // Öğretmen satırını kilitle: aynı saate aynı anda gelen iki talepten sadece biri geçer
        User teacher = lockTeacher(teacherId);
        WeeklySlot slot = findFreeWeeklySlot(teacher, dayOfWeek, start);
        WeeklyLesson lesson = lessons.save(new WeeklyLesson(teacher, users.getReferenceById(studentId),
                slot.getDayOfWeek(), slot.getStart(), slot.getEnd(), WeeklyLessonStatus.REQUESTED, cleanNote(note)));
        notifications.notify(teacherId, NotificationType.LESSON_REQUEST, "Haftalık ders talebi",
                lesson.getStudent().getFullName() + ": " + lesson.getScheduleLabel(), "/ogretmen/takvim");
        return lesson;
    }

    /** Öğrenci henüz onaylanmamış talebini geri çeker. */
    @Transactional
    public void withdrawRequest(Long studentId, Long lessonId) {
        WeeklyLesson lesson = lessons.findById(lessonId)
                .filter(l -> l.getStudent().getId().equals(studentId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!lesson.isRequested()) {
            throw new BusinessException("Onaylanmış dersi sadece öğretmenin değiştirebilir.");
        }
        lessons.delete(lesson);
    }

    // ---------- Öğretmen: haftalık program ----------

    public List<WeeklyLesson> pendingRequests(Long teacherId) {
        return lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(teacherId, REQUESTED);
    }

    public List<WeeklyLesson> activeLessons(Long teacherId) {
        return lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(teacherId, ACTIVE);
    }

    public long pendingRequestCount(Long teacherId) {
        return lessons.countByTeacherIdAndStatus(teacherId, WeeklyLessonStatus.REQUESTED);
    }

    @Transactional
    public WeeklyLesson approve(Long lessonId, Long teacherId) {
        lockTeacher(teacherId);
        WeeklyLesson lesson = teacherLesson(lessonId, teacherId);
        if (!lesson.isRequested()) {
            throw new BusinessException("Bu talep zaten değerlendirilmiş.");
        }
        requireNoOverlap(teacherId, lesson.getDayOfWeek(), lesson.getStartTime(), lesson.getEndTime(), lesson.getId());
        lesson.activate();
        notifyStudent(lesson, NotificationType.LESSON_APPROVED, "Haftalık dersin onaylandı", lesson.getScheduleLabel());
        return lesson;
    }

    @Transactional
    public WeeklyLesson reject(Long lessonId, Long teacherId) {
        WeeklyLesson lesson = teacherLesson(lessonId, teacherId);
        if (!lesson.isRequested()) {
            throw new BusinessException("Bu talep zaten değerlendirilmiş.");
        }
        lesson.setStatus(WeeklyLessonStatus.REJECTED);
        notifyStudent(lesson, NotificationType.LESSON_REJECTED, "Ders talebin onaylanmadı",
                lesson.getScheduleLabel() + " saati uygun değil. Başka bir saat seçebilirsin.");
        return lesson;
    }

    /** WhatsApp'tan anlaşıldıysa: öğretmen öğrenciye haftalık saati doğrudan atar. */
    @Transactional
    public WeeklyLesson assign(Long teacherId, Long studentId, int dayOfWeek, LocalTime start) {
        if (!users.isLinked(teacherId, studentId)) {
            throw new BusinessException("Bu öğrenci sana bağlı değil.");
        }
        if (dayOfWeek < 1 || dayOfWeek > 7 || start == null) {
            throw new BusinessException("Gün ve saat seç.");
        }
        User teacher = lockTeacher(teacherId);
        int endMinute = minuteOfDay(start) + teacher.getLessonMinutes();
        if (endMinute >= 24 * 60) {
            throw new BusinessException("Ders gece yarısından önce bitmeli.");
        }
        LocalTime end = LocalTime.ofSecondOfDay(endMinute * 60L);
        requireNoOverlap(teacherId, dayOfWeek, start, end, null);
        WeeklyLesson lesson = lessons.save(new WeeklyLesson(teacher, users.getReferenceById(studentId), dayOfWeek,
                start, end, WeeklyLessonStatus.ACTIVE, null));
        notifyStudent(lesson, NotificationType.LESSON_ASSIGNED, "Ders programına eklendin", lesson.getScheduleLabel());
        return lesson;
    }

    /** Haftalık dersi tamamen bitirir (ör. öğrenci dersi bıraktı). */
    @Transactional
    public WeeklyLesson end(Long lessonId, Long teacherId) {
        WeeklyLesson lesson = teacherLesson(lessonId, teacherId);
        if (!lesson.isActive()) {
            throw new BusinessException("Bu ders zaten aktif değil.");
        }
        lesson.end();
        notifyStudent(lesson, NotificationType.LESSON_ENDED, "Haftalık dersin sona erdi", lesson.getScheduleLabel());
        return lesson;
    }

    /** Öğrenci ile öğretmen ayrıldı: aradaki haftalık dersler biter, bekleyen talepler reddedilir (bildirimsiz). */
    @Transactional
    public void endAllBetween(Long teacherId, Long studentId) {
        for (WeeklyLesson lesson : lessons.findByTeacherIdAndStatusIn(teacherId, BLOCKING)) {
            if (!lesson.getStudent().getId().equals(studentId)) {
                continue;
            }
            if (lesson.isActive()) {
                lesson.end();
            } else {
                lesson.setStatus(WeeklyLessonStatus.REJECTED);
            }
        }
    }

    private void notifyStudent(WeeklyLesson lesson, NotificationType type, String title, String body) {
        Long studentId = lesson.getStudent().getId();
        notifications.notify(studentId, type, title, body, "/ogrenci/takvim");
        // Ders programını etkileyen her değişiklik veliye de gider (reddedilen talepler hariç)
        if (type != NotificationType.LESSON_REJECTED) {
            notifications.notifyParents(studentId, null, type, lesson.getStudent().getFullName() + ": " + title, body,
                    "/veli/cocuk/" + studentId + "#dersler");
        }
    }

    /** "13 Ekim Salı 18:00" */
    private static String occurrenceLabel(LocalDate date, LocalTime time) {
        return TimeLabels.day(date) + " " + TimeLabels.hour(time);
    }

    private void requireNoOverlap(Long teacherId, int day, LocalTime start, LocalTime end, Long ignoreLessonId) {
        lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(teacherId, ACTIVE).stream()
                .filter(l -> !l.getId().equals(ignoreLessonId))
                .filter(l -> l.overlaps(day, start, end))
                .findFirst()
                .ifPresent(l -> {
                    throw new BusinessException("Bu saat " + l.getStudent().getFullName() + " ile çakışıyor ("
                            + l.getScheduleLabel() + ").");
                });
    }

    // ---------- Yaklaşan dersler ve haftalık değişiklikler ----------

    public List<LessonOccurrence> upcomingForTeacher(Long teacherId) {
        return occurrences(lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(teacherId, ACTIVE));
    }

    public List<LessonOccurrence> upcomingForStudent(Long studentId) {
        return occurrences(lessons.findByStudentIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(studentId, ACTIVE));
    }

    List<LessonOccurrence> occurrences(List<WeeklyLesson> active) {
        if (active.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(TimeLabels.ZONE);
        LocalDate lastDay = today.plusWeeks(WEEKS_AHEAD).minusDays(1);
        Map<String, LessonChange> changeByKey = changes
                .findByWeeklyLessonIdInAndLessonDateBetween(active.stream().map(WeeklyLesson::getId).toList(), today, lastDay)
                .stream()
                .collect(Collectors.toMap(c -> key(c.getWeeklyLesson().getId(), c.getLessonDate()), Function.identity()));

        Instant now = Instant.now();
        List<LessonOccurrence> result = new ArrayList<>();
        for (WeeklyLesson lesson : active) {
            LocalDate date = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(lesson.getDayOfWeek())));
            for (; !date.isAfter(lastDay); date = date.plusWeeks(1)) {
                Instant start = date.atTime(lesson.getStartTime()).atZone(TimeLabels.ZONE).toInstant();
                Instant end = date.atTime(lesson.getEndTime()).atZone(TimeLabels.ZONE).toInstant();
                LessonOccurrence occurrence = new LessonOccurrence(lesson, date, start, end,
                        changeByKey.get(key(lesson.getId(), date)));
                if (occurrence.getEnd().isAfter(now)) {
                    result.add(occurrence);
                }
            }
        }
        result.sort(Comparator.comparing(LessonOccurrence::getStart));
        return result;
    }

    private static String key(Long lessonId, LocalDate date) {
        return lessonId + "@" + date;
    }

    /** Sadece o haftanın dersini iptal eder; sonraki haftalar aynen devam eder. */
    @Transactional
    public void cancelWeek(Long teacherId, Long lessonId, LocalDate date) {
        WeeklyLesson lesson = activeTeacherLesson(lessonId, teacherId);
        requireLessonDate(lesson, date);
        changes.findByWeeklyLessonIdAndLessonDate(lessonId, date).ifPresent(changes::delete);
        changes.flush();
        changes.save(LessonChange.cancelled(lesson, date));
        notifyStudent(lesson, NotificationType.LESSON_CANCELLED, "Bu haftaki dersin iptal edildi",
                occurrenceLabel(date, lesson.getStartTime()) + " dersi yapılmayacak. Sonraki haftalar devam ediyor.");
    }

    /** Sadece o haftanın dersini başka bir gün/saate taşır. */
    @Transactional
    public void moveWeek(Long teacherId, Long lessonId, LocalDate date, LocalDate newDate, LocalTime newStart) {
        WeeklyLesson lesson = activeTeacherLesson(lessonId, teacherId);
        requireLessonDate(lesson, date);
        if (newDate == null || newStart == null) {
            throw new BusinessException("Yeni gün ve saati seç.");
        }
        Duration length = Duration.between(lesson.getStartTime(), lesson.getEndTime());
        Instant start = newDate.atTime(newStart).atZone(TimeLabels.ZONE).toInstant();
        if (!start.isAfter(Instant.now())) {
            throw new BusinessException("Yeni zaman ileri bir tarih olmalı.");
        }
        changes.findByWeeklyLessonIdAndLessonDate(lessonId, date).ifPresent(changes::delete);
        changes.flush();
        changes.save(LessonChange.moved(lesson, date, start, start.plus(length)));
        notifyStudent(lesson, NotificationType.LESSON_MOVED, "Dersin taşındı",
                occurrenceLabel(date, lesson.getStartTime()) + " dersi " + occurrenceLabel(newDate, newStart)
                        + " saatine alındı.");
    }

    /** Haftalık değişikliği geri alır: ders o hafta da normal saatinde yapılır. */
    @Transactional
    public void restoreWeek(Long teacherId, Long lessonId, LocalDate date) {
        activeTeacherLesson(lessonId, teacherId);
        changes.findByWeeklyLessonIdAndLessonDate(lessonId, date).ifPresent(changes::delete);
    }

    private static void requireLessonDate(WeeklyLesson lesson, LocalDate date) {
        if (date == null || date.getDayOfWeek().getValue() != lesson.getDayOfWeek()
                || date.isBefore(LocalDate.now(TimeLabels.ZONE))) {
            throw new BusinessException("Geçersiz ders haftası.");
        }
    }

    // ---------- Öğretmen: müsaitlik ayarları ----------

    @Transactional
    public void updateSettings(Long teacherId, boolean givesLessons, int lessonMinutes) {
        if (lessonMinutes < 15 || lessonMinutes > 240) {
            throw new BusinessException("Ders süresi 15 ile 240 dakika arasında olmalı.");
        }
        User teacher = users.findById(teacherId).orElseThrow();
        teacher.setGivesLessons(givesLessons);
        teacher.setLessonMinutes(lessonMinutes);
    }

    public List<AvailabilityRule> weeklyRules(Long teacherId) {
        return rules.findByTeacherIdOrderByDayOfWeekAscStartTimeAsc(teacherId);
    }

    @Transactional
    public void addWeeklyRule(Long teacherId, int dayOfWeek, LocalTime start, LocalTime end) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new BusinessException("Geçersiz gün.");
        }
        if (start == null || end == null || !start.isBefore(end)) {
            throw new BusinessException("Bitiş saati başlangıç saatinden sonra olmalı.");
        }
        rules.save(new AvailabilityRule(users.getReferenceById(teacherId), dayOfWeek, start, end));
    }

    @Transactional
    public void deleteWeeklyRule(Long teacherId, Long ruleId) {
        AvailabilityRule rule = rules.findById(ruleId)
                .filter(r -> r.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        rules.delete(rule);
    }

    /** Gün seçimi için: 1 → "Pazartesi" ... */
    public static Map<Integer, String> dayOptions() {
        Map<Integer, String> days = new TreeMap<>();
        for (int day = 1; day <= 7; day++) {
            days.put(day, TimeLabels.dayName(day));
        }
        return days;
    }

    // ---------- Yardımcılar ----------

    private User lockTeacher(Long teacherId) {
        return users.findByIdForUpdate(teacherId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private WeeklyLesson teacherLesson(Long lessonId, Long teacherId) {
        return lessons.findById(lessonId)
                .filter(l -> l.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private WeeklyLesson activeTeacherLesson(Long lessonId, Long teacherId) {
        WeeklyLesson lesson = teacherLesson(lessonId, teacherId);
        if (!lesson.isActive()) {
            throw new BusinessException("Bu ders aktif değil.");
        }
        return lesson;
    }

    private static String cleanNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String clean = note.strip();
        if (clean.length() > MAX_NOTE_LENGTH) {
            throw new BusinessException("Not en fazla " + MAX_NOTE_LENGTH + " karakter olabilir.");
        }
        return clean;
    }
}
