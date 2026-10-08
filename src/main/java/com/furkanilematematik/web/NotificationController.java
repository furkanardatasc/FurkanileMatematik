package com.furkanilematematik.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.furkanilematematik.push.WebPushService;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/** 🔔 Bildirim listesi ve telefon bildirimi aboneliği. */
@Controller
@RequestMapping("/bildirimler")
public class NotificationController {

    private final NotificationService notifications;
    private final WebPushService webPush;

    public NotificationController(NotificationService notifications, WebPushService webPush) {
        this.notifications = notifications;
        this.webPush = webPush;
    }

    @GetMapping
    public String list(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("notifications", notifications.recent(me.getId()));
        model.addAttribute("vapidPublicKey", webPush.publicKey());
        return "notifications";
    }

    /** Bildirime tıklanınca: okundu yap ve ilgili sayfaya git. */
    @GetMapping("/{id}")
    public String open(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id) {
        return "redirect:" + notifications.open(id, me.getId());
    }

    @PostMapping("/okundu")
    public String markAllRead(@AuthenticationPrincipal AppUserDetails me) {
        notifications.markAllRead(me.getId());
        return "redirect:/bildirimler";
    }

    // ---------- Telefon bildirimi (tarayıcının PushSubscription nesnesi JSON olarak gelir) ----------

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SubscriptionRequest(String endpoint, Keys keys) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Keys(String p256dh, String auth) {
        }
    }

    @PostMapping("/push")
    public ResponseEntity<Void> subscribe(@AuthenticationPrincipal AppUserDetails me,
                                          @RequestBody SubscriptionRequest request) {
        if (request.endpoint() == null || request.keys() == null) {
            return ResponseEntity.badRequest().build();
        }
        try {
            webPush.subscribe(me.getId(), request.endpoint(), request.keys().p256dh(), request.keys().auth());
        } catch (BusinessException e) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/push/iptal")
    public ResponseEntity<Void> unsubscribe(@AuthenticationPrincipal AppUserDetails me,
                                            @RequestBody SubscriptionRequest request) {
        if (request.endpoint() != null) {
            webPush.unsubscribe(me.getId(), request.endpoint());
        }
        return ResponseEntity.noContent().build();
    }
}
