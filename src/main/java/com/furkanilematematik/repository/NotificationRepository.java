package com.furkanilematematik.repository;

import com.furkanilematematik.domain.Notification;
import com.furkanilematematik.domain.NotificationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndReadAtIsNull(Long userId);

    /** Aynı bildirim zaten okunmamış bekliyorsa tekrar gönderilmez (ör. üç benzer soru art arda onaylanınca). */
    boolean existsByUserIdAndTypeAndLinkAndTitleAndBodyAndReadAtIsNull(Long userId, NotificationType type, String link,
                                                                     String title, String body);

    /** Bir sayfaya (ör. "/sorular/12") ve onun bölümlerine ("/sorular/12#son") giden bildirimleri siler. */
    @Modifying
    @Query("delete from Notification n where n.link = :link or n.link like concat(:link, '#%')")
    int deleteByLinkTo(@Param("link") String link);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);
}
