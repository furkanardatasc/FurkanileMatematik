package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.CalendarService;
import com.furkanilematematik.service.GeneratedQuestionService;
import com.furkanilematematik.service.NotificationService;
import com.furkanilematematik.service.ReviewService;
import com.furkanilematematik.service.TeacherSubscriptionService;
import com.furkanilematematik.service.VideoLessonService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.net.URI;

@ControllerAdvice
public class WebAdvice {

    private final UserRepository users;
    private final CalendarService calendar;
    private final GeneratedQuestionService generatedQuestions;
    private final ReviewService reviews;
    private final NotificationService notifications;
    private final VideoLessonService videoLessons;
    private final TeacherSubscriptionService subscriptions;

    public WebAdvice(UserRepository users, CalendarService calendar, GeneratedQuestionService generatedQuestions,
                     ReviewService reviews, NotificationService notifications, VideoLessonService videoLessons,
                     TeacherSubscriptionService subscriptions) {
        this.users = users;
        this.calendar = calendar;
        this.generatedQuestions = generatedQuestions;
        this.reviews = reviews;
        this.notifications = notifications;
        this.videoLessons = videoLessons;
        this.subscriptions = subscriptions;
    }

    /**
     * Menü bilgileri: giriş yapmış kullanıcı ("me"), öğrenciye takvim menüsü gösterilsin mi,
     * öğretmenin bekleyen ders talebi sayısı.
     */
    @ModelAttribute
    public void navigation(@AuthenticationPrincipal AppUserDetails principal, Model model) {
        User me = principal == null ? null : users.findById(principal.getId()).orElse(null);
        model.addAttribute("me", me);
        if (me == null) {
            return;
        }
        model.addAttribute("unreadNotificationCount", notifications.unreadCount(me.getId()));
        if (me.isStudent()) {
            // Öğretmen görüntülü dersi başlattıysa her sayfanın üstünde "Katıl" bandı
            videoLessons.activeFor(me.getId()).stream().findFirst()
                    .ifPresent(lesson -> model.addAttribute("waitingVideoLesson", lesson));
            // Haftalık dersi olan öğrenci, öğretmen yeni talep almayı kapatsa da takvimini görür
            model.addAttribute("showCalendar", !calendar.lessonTeachersOf(me.getId()).isEmpty()
                    || !calendar.studentLessons(me.getId()).isEmpty());
            model.addAttribute("dueReviewCount", reviews.dueCount(me.getId()));
            return;
        }
        if (me.isParent()) {
            return;
        }
        if (me.isGivesLessons()) {
            model.addAttribute("pendingLessonCount", calendar.pendingRequestCount(me.getId()));
        }
        if (!me.isPending()) {
            model.addAttribute("pendingGeneratedCount", generatedQuestions.pendingCount(me.getId()));
            // Üyelik ücreti açıksa ve bu ay ödenmediyse (ayın 7'sinden sonra) üstte hatırlatma; kilitlemez
            model.addAttribute("subscriptionReminder", subscriptions.isReminderDue(me));
        }
    }

    /** Form hatalarında kullanıcıyı geldiği sayfaya mesajla geri gönderir. */
    @ExceptionHandler(BusinessException.class)
    public String businessError(BusinessException e, HttpServletRequest request) {
        return redirectBack(request, e.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String uploadTooLarge(HttpServletRequest request) {
        return redirectBack(request, "Dosya çok büyük. En fazla 10 MB olabilir.");
    }

    private static String redirectBack(HttpServletRequest request, String message) {
        RequestContextUtils.getOutputFlashMap(request).put("hata", message);
        return "redirect:" + sameSiteReferer(request);
    }

    /** Sadece kendi sitemizdeki yolu kullan; başka siteye yönlendirme yapma. */
    private static String sameSiteReferer(HttpServletRequest request) {
        String referer = request.getHeader("Referer");
        if (referer == null) {
            return "/";
        }
        try {
            URI uri = URI.create(referer);
            String path = uri.getRawPath();
            if (path == null || !path.startsWith("/") || path.startsWith("//")) {
                return "/";
            }
            return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
        } catch (IllegalArgumentException e) {
            return "/";
        }
    }
}
