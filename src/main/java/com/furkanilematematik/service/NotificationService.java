package com.furkanilematematik.service;

import com.furkanilematematik.domain.Notification;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.ParentLink;
import com.furkanilematematik.repository.ParentLinkRepository;
import com.furkanilematematik.push.WebPushService;
import com.furkanilematematik.repository.NotificationRepository;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bildirimler: uygulama içinde 🔔 listesine yazılır ve kullanıcının izin verdiği cihazlara telefon bildirimi
 * olarak gider. Telefon bildirimi, kayıt kesinleştikten sonra arka planda gönderilir.
 */
@Service
public class NotificationService {

    private static final int MAX_BODY = 300;

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final WebPushService webPush;
    private final JsonMapper json;
    private final ParentLinkRepository parentLinks;

    public NotificationService(NotificationRepository notifications, UserRepository users,
                               ApplicationEventPublisher events, WebPushService webPush, JsonMapper json,
                               ParentLinkRepository parentLinks) {
        this.notifications = notifications;
        this.users = users;
        this.events = events;
        this.webPush = webPush;
        this.json = json;
        this.parentLinks = parentLinks;
    }

    /** Push gönderimi için olay: bildirim kaydı kesinleşince gönderilir. */
    public record Created(Long notificationId, Long userId, String title, String body, String type) {
    }

    @Transactional
    public void notify(Long userId, NotificationType type, String title, String body, String link) {
        String shortBody = body == null ? null : shorten(body.replaceAll("\\s+", " ").strip());
        if (notifications.existsByUserIdAndTypeAndLinkAndTitleAndBodyAndReadAtIsNull(userId, type, link, title, shortBody)) {
            return; // aynısı zaten okunmamış bekliyor
        }
        Notification notification = notifications.save(
                new Notification(users.getReferenceById(userId), type, title, shortBody, link));
        events.publishEvent(new Created(notification.getId(), userId, title, shortBody, type.name()));
    }

    /**
     * Öğrencinin bütün velilerine bildirir.
     *
     * @param exceptUserId bildirimi tetikleyen veli (kendine bildirim gitmesin), yoksa null
     */
    @Transactional
    public void notifyParents(Long studentId, Long exceptUserId, NotificationType type, String title, String body,
                              String link) {
        for (ParentLink parentLink : parentLinks.findByStudentIdOrderByCreatedAtAsc(studentId)) {
            Long parentId = parentLink.getParent().getId();
            if (!parentId.equals(exceptUserId)) {
                notify(parentId, type, title, body, link);
            }
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void sendPush(Created created) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", created.title());
        payload.put("body", created.body() == null ? "" : created.body());
        // Tıklayınca önce bildirimi okundu yapan adrese gider, oradan asıl sayfaya yönlenir
        payload.put("url", "/bildirimler/" + created.notificationId());
        payload.put("tag", created.type() + "-" + created.notificationId());
        webPush.sendToUser(created.userId(), json.writeValueAsString(payload));
    }

    public List<Notification> recent(Long userId) {
        return notifications.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    public long unreadCount(Long userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    /** Bildirimi okundu yapar ve gidilecek sayfayı döner. */
    @Transactional
    public String open(Long notificationId, Long userId) {
        Notification notification = notifications.findById(notificationId)
                .filter(n -> n.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        notification.markRead();
        return notification.getLink();
    }

    @Transactional
    public void markAllRead(Long userId) {
        notifications.markAllRead(userId, Instant.now());
    }

    private static String shorten(String text) {
        return text.length() <= MAX_BODY ? text : text.substring(0, MAX_BODY - 1) + "…";
    }
}
