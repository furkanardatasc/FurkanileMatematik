package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Öğretmen–öğrenci bağını koparır: öğretmen öğrenciyi listesinden çıkarır ya da öğrenci öğretmeninden ayrılır.
 * Hesaplar silinmez; eski sorular ve ödemeler kayıtlı kalır, haftalık dersler biter. İstenirse davet koduyla
 * yeniden bağlanılabilir.
 */
@Service
public class EnrollmentService {

    private final UserRepository users;
    private final CalendarService calendar;
    private final NotificationService notifications;

    public EnrollmentService(UserRepository users, CalendarService calendar, NotificationService notifications) {
        this.users = users;
        this.calendar = calendar;
        this.notifications = notifications;
    }

    @Transactional
    public User removeStudent(Long teacherId, Long studentId) {
        Link link = unlink(teacherId, studentId);
        notifications.notify(studentId, NotificationType.LINK_REMOVED,
                link.teacher().getFullName() + " seni öğrenci listesinden çıkardı",
                "Eski soruların sende kalır. Tekrar bağlanmak için öğretmeninden yeni davet kodu iste.",
                "/ogrenci/ogretmenlerim");
        return link.student();
    }

    @Transactional
    public User leaveTeacher(Long studentId, Long teacherId) {
        Link link = unlink(teacherId, studentId);
        notifications.notify(teacherId, NotificationType.LINK_REMOVED,
                link.student().getFullName() + " senden ayrıldı",
                "Haftalık dersleri bitirildi. Eski soruları ve ödemeleri kayıtlı kalır.", "/ogretmen/ogrenciler");
        return link.teacher();
    }

    private Link unlink(Long teacherId, Long studentId) {
        if (!users.isLinked(teacherId, studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        User teacher = users.findById(teacherId).orElseThrow();
        User student = users.findById(studentId).orElseThrow();
        student.getTeachers().removeIf(t -> t.getId().equals(teacherId));
        calendar.endAllBetween(teacherId, studentId);
        return new Link(teacher, student);
    }

    private record Link(User teacher, User student) {
    }
}
