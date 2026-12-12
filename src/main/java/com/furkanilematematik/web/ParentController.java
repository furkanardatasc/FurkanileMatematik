package com.furkanilematematik.web;

import com.furkanilematematik.domain.Payment;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.CalendarService;
import com.furkanilematematik.service.LessonSessionService;
import com.furkanilematematik.service.ParentDashboardService;
import com.furkanilematematik.service.ParentMessageService;
import com.furkanilematematik.service.ParentService;
import com.furkanilematematik.service.PaymentService;
import com.furkanilematematik.service.ReviewService;
import com.furkanilematematik.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Veli paneli: çocuklarının ders programı, çalışma özeti, ders notları, ödeme durumu ve öğretmenle mesajlaşma. */
@Controller
@RequestMapping("/veli")
public class ParentController {

    private final ParentService parents;
    private final ParentDashboardService dashboard;
    private final LessonSessionService lessons;
    private final CalendarService calendar;
    private final ReviewService reviews;
    private final ParentMessageService messages;
    private final UserService userService;
    private final PaymentService payments;

    public ParentController(ParentService parents, ParentDashboardService dashboard, LessonSessionService lessons,
                            CalendarService calendar, ReviewService reviews, ParentMessageService messages,
                            UserService userService, PaymentService payments) {
        this.parents = parents;
        this.dashboard = dashboard;
        this.lessons = lessons;
        this.calendar = calendar;
        this.reviews = reviews;
        this.messages = messages;
        this.userService = userService;
        this.payments = payments;
    }

    /** Tek çocuk varsa doğrudan onun sayfası, yoksa çocuk listesi. */
    @GetMapping
    public String home(@AuthenticationPrincipal AppUserDetails me, Model model) {
        List<User> children = parents.children(me.getId());
        if (children.size() == 1) {
            return "redirect:/veli/cocuk/" + children.get(0).getId();
        }
        model.addAttribute("children", children);
        return "parent/home";
    }

    @PostMapping("/cocuk-ekle")
    public String addChild(@AuthenticationPrincipal AppUserDetails me, @RequestParam(name = "code") String code,
                           RedirectAttributes redirect) {
        User child = parents.link(me.getId(), code);
        redirect.addFlashAttribute("basari", child.getFullName() + " hesabına bağlandı.");
        return "redirect:/veli/cocuk/" + child.getId();
    }

    @GetMapping("/cocuk/{id}")
    public String child(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId, Model model) {
        User child = parents.requireChild(me.getId(), studentId);
        lessons.syncForStudent(studentId);
        List<User> teachers = userService.teachersOf(studentId);
        model.addAttribute("child", child);
        model.addAttribute("children", parents.children(me.getId()));
        model.addAttribute("teachers", teachers);
        model.addAttribute("week", dashboard.weekStats(studentId));
        model.addAttribute("weeklyLessons", calendar.studentLessons(studentId));
        model.addAttribute("upcoming", calendar.upcomingForStudent(studentId));
        model.addAttribute("sessions", lessons.recentForStudent(studentId));
        model.addAttribute("progress", dashboard.questionProgress(studentId));
        model.addAttribute("overview", reviews.overview(studentId));
        model.addAttribute("accounts", teachers.stream().map(t -> lessons.account(t.getId(), studentId)).toList());
        model.addAttribute("paymentMethods", Payment.Method.values());
        model.addAttribute("today", LocalDate.now(TimeLabels.ZONE));
        return "parent/child";
    }

    @PostMapping("/cocuk/{id}/odeme-bildir")
    public String reportPayment(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                                @RequestParam(name = "ogretmen") Long teacherId,
                                @RequestParam(name = "amount") BigDecimal amount,
                                @RequestParam(name = "paidOn", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidOn,
                                @RequestParam(name = "method", required = false) Payment.Method method,
                                @RequestParam(name = "note", required = false) String note,
                                @RequestParam(name = "receipt", required = false) MultipartFile receipt,
                                RedirectAttributes redirect) {
        payments.report(me.getId(), teacherId, studentId, amount, paidOn, method, note, receipt);
        redirect.addFlashAttribute("basari", "Ödeme bildirimin öğretmene iletildi. Onaylayınca bakiyeye işlenir.");
        return "redirect:/veli/cocuk/" + studentId + "#odeme";
    }

    @PostMapping("/odemeler/{id}/geri-al")
    public String cancelReport(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long paymentId,
                               RedirectAttributes redirect) {
        Long studentId = payments.cancelReport(paymentId, me.getId());
        redirect.addFlashAttribute("basari", "Ödeme bildirimi geri alındı.");
        return "redirect:/veli/cocuk/" + studentId + "#odeme";
    }

    @GetMapping("/cocuk/{id}/mesajlar")
    public String thread(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                         @RequestParam(name = "ogretmen") Long teacherId, Model model) {
        User child = parents.requireChild(me.getId(), studentId);
        User teacher = userService.teachersOf(studentId).stream()
                .filter(t -> t.getId().equals(teacherId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("messages", messages.thread(me.getId(), teacherId, studentId));
        model.addAttribute("student", child);
        model.addAttribute("teacher", teacher);
        model.addAttribute("postUrl", "/veli/cocuk/" + studentId + "/mesajlar?ogretmen=" + teacherId);
        model.addAttribute("backUrl", "/veli/cocuk/" + studentId);
        return "messages";
    }

    @PostMapping("/cocuk/{id}/mesajlar")
    public String post(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                       @RequestParam(name = "ogretmen") Long teacherId, @RequestParam(name = "body") String body) {
        messages.post(me.getId(), teacherId, studentId, body);
        return "redirect:/veli/cocuk/" + studentId + "/mesajlar?ogretmen=" + teacherId + "#son";
    }
}
