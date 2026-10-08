package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.ParentLink;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.ParentLinkRepository;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

/**
 * Veli hesabı: öğrencinin veli davet kodu, veli–çocuk bağlantısı ve KVKK onayı. Veli bağlanırken onay verir;
 * reşit olmayan öğrencide yapay zeka ilk veli onayıyla açılır.
 */
@Service
public class ParentService {

    private final UserRepository users;
    private final ParentLinkRepository links;
    private final NotificationService notifications;
    private final ApplicationEventPublisher events;

    public ParentService(UserRepository users, ParentLinkRepository links, NotificationService notifications,
                         ApplicationEventPublisher events) {
        this.users = users;
        this.links = links;
        this.notifications = notifications;
        this.events = events;
    }

    /** Öğrencinin veli davet kodu; yoksa üretir. */
    @Transactional
    public String inviteCodeFor(Long studentId) {
        User student = users.findById(studentId)
                .filter(User::isStudent)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (student.getParentInviteCode() == null) {
            student.setParentInviteCode(InviteCodes.generate(users::existsByParentInviteCode));
        }
        return student.getParentInviteCode();
    }

    /** Veliyi koddaki öğrenciye bağlar; bağlanmak onay vermek demektir. Bağlanan öğrenciyi döner. */
    @Transactional
    public User link(Long parentId, String code) {
        User parent = users.findById(parentId).filter(User::isParent)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        User student = users.findByParentInviteCodeAndRole(InviteCodes.normalize(code), Role.STUDENT)
                .orElseThrow(() -> new BusinessException("Bu veli davet kodu geçersiz. Çocuğunun ekranındaki kodu kontrol et."));
        if (links.existsByParentIdAndStudentId(parentId, student.getId())) {
            throw new BusinessException(student.getFullName() + " zaten hesabına bağlı.");
        }
        Instant now = Instant.now();
        links.save(new ParentLink(parent, student, now));

        boolean aiUnlocked = !student.isAiAllowed();
        if (student.getParentConsentAt() == null) {
            student.setParentConsentAt(now);
        }
        notifications.notify(student.getId(), NotificationType.CONSENT_GIVEN, "Velin bağlandı",
                aiUnlocked ? "Velin onay verdi; yapay zeka özellikleri artık açık."
                        : parent.getFullName() + " artık ders programını ve özetlerini görebilir.",
                "/ogrenci");
        for (User teacher : users.findTeachersOf(student.getId())) {
            notifications.notify(teacher.getId(), NotificationType.CONSENT_GIVEN,
                    student.getFullName() + " için veli bağlandı",
                    parent.getFullName() + " veli olarak bağlandı ve onay verdi.",
                    "/ogretmen/ogrenciler/" + student.getId());
        }
        if (aiUnlocked) {
            events.publishEvent(new ConsentGivenEvent(student.getId()));
        }
        return student;
    }

    public List<User> children(Long parentId) {
        return links.findByParentIdOrderByStudentFullNameAsc(parentId).stream().map(ParentLink::getStudent).toList();
    }

    /** Velinin bu çocuğa erişimi yoksa 404. */
    public User requireChild(Long parentId, Long studentId) {
        if (!links.existsByParentIdAndStudentId(parentId, studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return users.findById(studentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<User> parentsOf(Long studentId) {
        return links.findByStudentIdOrderByCreatedAtAsc(studentId).stream().map(ParentLink::getParent).toList();
    }

    public boolean isParentOf(Long parentId, Long studentId) {
        return links.existsByParentIdAndStudentId(parentId, studentId);
    }
}
