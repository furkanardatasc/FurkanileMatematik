package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.VideoLesson;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.repository.VideoLessonRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;

/**
 * Görüntülü ders: öğretmen bir öğrencisiyle dersi başlatır, 6 haneli kod üretilir ve öğrenciye bildirim gider.
 * Kodu bilmek tek başına yetmez: derse sadece o dersin öğretmeni ve öğrencisi girebilir.
 */
@Service
public class VideoLessonService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ROOM_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";

    private final VideoLessonRepository lessons;
    private final UserRepository users;
    private final NotificationService notifications;

    public VideoLessonService(VideoLessonRepository lessons, UserRepository users, NotificationService notifications) {
        this.lessons = lessons;
        this.users = users;
        this.notifications = notifications;
    }

    /** Aynı öğrenciyle açık bir ders varsa onu döner (öğrenciye tekrar bildirim gider). */
    @Transactional
    public VideoLesson start(Long teacherId, Long studentId) {
        if (!users.isLinked(teacherId, studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        User student = users.findById(studentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (student.isDisabled()) {
            throw new BusinessException("Bu öğrencinin hesabı dondurulmuş.");
        }
        Instant now = Instant.now();
        lessons.endStale(now.minus(VideoLesson.MAX_LENGTH), now);
        VideoLesson lesson = lessons
                .findFirstByTeacherIdAndStudentIdAndEndedAtIsNullAndStartedAtAfterOrderByStartedAtDesc(
                        teacherId, studentId, now.minus(VideoLesson.MAX_LENGTH))
                .orElseGet(() -> lessons.save(new VideoLesson(users.getReferenceById(teacherId), student,
                        newCode(), newRoom())));
        User teacher = users.getReferenceById(teacherId);
        notifications.notify(studentId, NotificationType.VIDEO_LESSON, "Görüntülü ders başladı",
                teacher.getFullName() + " seni derse çağırıyor. Dokun ve katıl (kod: " + lesson.getCodeLabel() + ").",
                "/goruntulu/" + lesson.getCode());
        return lesson;
    }

    /** Kodla katılım: kod geçerli ve kişi bu dersin öğretmeni ya da öğrencisi olmalı. */
    public VideoLesson join(Long userId, String rawCode) {
        String code = normalizeCode(rawCode);
        return lessons.findByCodeAndEndedAtIsNull(code)
                .filter(VideoLesson::isActive)
                .filter(l -> l.isParticipant(userId))
                .orElseThrow(() -> new BusinessException("Bu kodla açık bir ders bulunamadı. Kodu kontrol et ya da "
                        + "öğretmeninin dersi başlatmasını bekle."));
    }

    @Transactional
    public VideoLesson end(Long teacherId, String code) {
        VideoLesson lesson = join(teacherId, code);
        if (!lesson.isTeacher(teacherId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        lesson.end();
        return lesson;
    }

    public List<VideoLesson> activeFor(Long userId) {
        return lessons.findActiveFor(userId, Instant.now().minus(VideoLesson.MAX_LENGTH));
    }

    static String normalizeCode(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.length() != 6) {
            throw new BusinessException("Ders kodu 6 rakam olmalı.");
        }
        return digits;
    }

    private String newCode() {
        String code;
        do {
            code = String.format("%06d", RANDOM.nextInt(1_000_000));
        } while (lessons.existsByCodeAndEndedAtIsNull(code));
        return code;
    }

    /** Jitsi oda adı: 24 rastgele karakter (tahmin edilemez). */
    private static String newRoom() {
        StringBuilder sb = new StringBuilder("ders-");
        for (int i = 0; i < 24; i++) {
            sb.append(ROOM_ALPHABET.charAt(RANDOM.nextInt(ROOM_ALPHABET.length())));
        }
        return sb.toString();
    }
}
