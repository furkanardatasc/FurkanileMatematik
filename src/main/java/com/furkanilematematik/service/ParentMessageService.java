package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.ParentMessage;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.ParentLinkRepository;
import com.furkanilematematik.repository.ParentMessageRepository;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Öğretmen ile bir öğrencinin velileri arasındaki tek sohbet. Öğrenci bu sohbeti görmez. */
@Service
public class ParentMessageService {

    private static final int MAX_LENGTH = 2000;

    private final ParentMessageRepository messages;
    private final ParentLinkRepository parentLinks;
    private final UserRepository users;
    private final NotificationService notifications;

    public ParentMessageService(ParentMessageRepository messages, ParentLinkRepository parentLinks, UserRepository users,
                                NotificationService notifications) {
        this.messages = messages;
        this.parentLinks = parentLinks;
        this.users = users;
        this.notifications = notifications;
    }

    /** Sohbeti görebilir mi? Öğretmen: öğrenci ona bağlı. Veli: çocuğu ve öğretmen çocuğa bağlı. */
    public void requireAccess(Long userId, Long teacherId, Long studentId) {
        boolean teacherOfStudent = users.isLinked(teacherId, studentId);
        boolean allowed = teacherOfStudent
                && (userId.equals(teacherId) || parentLinks.existsByParentIdAndStudentId(userId, studentId));
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public List<ParentMessage> thread(Long userId, Long teacherId, Long studentId) {
        requireAccess(userId, teacherId, studentId);
        return messages.findByTeacherIdAndStudentIdOrderByCreatedAtAsc(teacherId, studentId);
    }

    @Transactional
    public void post(Long authorId, Long teacherId, Long studentId, String body) {
        requireAccess(authorId, teacherId, studentId);
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) {
            throw new BusinessException("Mesaj boş olamaz.");
        }
        if (text.length() > MAX_LENGTH) {
            throw new BusinessException("Mesaj en fazla " + MAX_LENGTH + " karakter olabilir.");
        }
        User author = users.findById(authorId).orElseThrow();
        User student = users.findById(studentId).orElseThrow();
        messages.save(new ParentMessage(users.getReferenceById(teacherId), student, author, text));

        String parentLink = "/veli/cocuk/" + studentId + "/mesajlar?ogretmen=" + teacherId;
        if (author.isTeacher()) {
            notifications.notifyParents(studentId, null, NotificationType.PARENT_MESSAGE,
                    author.getFullName() + " (" + student.getFullName() + ")", text, parentLink);
        } else {
            notifications.notify(teacherId, NotificationType.PARENT_MESSAGE,
                    author.getFullName() + " · " + student.getFullName() + " velisi", text,
                    "/ogretmen/ogrenciler/" + studentId + "/veli-mesajlari");
            // Diğer veli de (ör. anne yazdıysa baba) görsün
            notifications.notifyParents(studentId, authorId, NotificationType.PARENT_MESSAGE,
                    author.getFullName() + " yazdı (" + student.getFullName() + ")", text, parentLink);
        }
    }
}
