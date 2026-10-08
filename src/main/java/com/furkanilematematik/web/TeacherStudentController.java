package com.furkanilematematik.web;

import com.furkanilematematik.domain.LessonSession;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.LessonSessionService;
import com.furkanilematematik.service.ParentMessageService;
import com.furkanilematematik.service.ParentService;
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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Öğretmen: tek öğrencinin sayfası (analiz, veli, dersler, ödeme), ders notu ve veli mesajları. */
@Controller
@RequestMapping("/ogretmen")
public class TeacherStudentController {

    private final UserService userService;
    private final ReviewService reviews;
    private final ParentService parents;
    private final LessonSessionService lessons;
    private final ParentMessageService messages;

    public TeacherStudentController(UserService userService, ReviewService reviews, ParentService parents,
                                    LessonSessionService lessons, ParentMessageService messages) {
        this.userService = userService;
        this.reviews = reviews;
        this.parents = parents;
        this.lessons = lessons;
        this.messages = messages;
    }

    @GetMapping("/ogrenciler/{id}")
    public String student(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId, Model model) {
        User student = myStudent(me.getId(), studentId);
        lessons.syncForTeacher(me.getId());
        String parentCode = parents.inviteCodeFor(studentId);
        model.addAttribute("student", student);
        model.addAttribute("overview", reviews.overview(studentId));
        model.addAttribute("advice", reviews.advice(studentId).orElse(null));
        model.addAttribute("parents", parents.parentsOf(studentId));
        model.addAttribute("parentInviteCode", parentCode);
        model.addAttribute("parentInviteLink", inviteLink(parentCode));
        model.addAttribute("account", lessons.account(me.getId(), studentId));
        return "teacher/student-detail";
    }

    @PostMapping("/ogrenciler/{id}/ucret")
    public String setFee(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                         @RequestParam(name = "amount") BigDecimal amount, RedirectAttributes redirect) {
        lessons.setFee(me.getId(), studentId, amount);
        redirect.addFlashAttribute("basari", "Ders ücreti kaydedildi.");
        return "redirect:/ogretmen/ogrenciler/" + studentId + "#odeme";
    }

    @PostMapping("/ogrenciler/{id}/odeme")
    public String addPayment(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                             @RequestParam(name = "amount") BigDecimal amount,
                             @RequestParam(name = "paidOn", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidOn,
                             @RequestParam(name = "note", required = false) String note, RedirectAttributes redirect) {
        lessons.addPayment(me.getId(), studentId, amount, paidOn, note);
        redirect.addFlashAttribute("basari", "Ödeme kaydedildi. Veliye bildirim gitti.");
        return "redirect:/ogretmen/ogrenciler/" + studentId + "#odeme";
    }

    @PostMapping("/odemeler/{id}/sil")
    public String deletePayment(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long paymentId,
                                @RequestParam(name = "studentId") Long studentId) {
        lessons.deletePayment(paymentId, me.getId());
        return "redirect:/ogretmen/ogrenciler/" + studentId + "#odeme";
    }

    // ---------- Ders notu ----------

    @GetMapping("/dersler/oturum/{id}")
    public String sessionForm(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long sessionId, Model model) {
        model.addAttribute("session", lessons.teacherSession(sessionId, me.getId()));
        return "teacher/session";
    }

    @PostMapping("/dersler/oturum/{id}")
    public String saveSession(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long sessionId,
                              @RequestParam(name = "summary", required = false) String summary,
                              @RequestParam(name = "homework", required = false) String homework,
                              @RequestParam(name = "absent", defaultValue = "false") boolean absent,
                              RedirectAttributes redirect) {
        LessonSession session = lessons.saveNote(sessionId, me.getId(), summary, homework, absent);
        redirect.addFlashAttribute("basari", "Ders notu kaydedildi. Öğrenci ve velisi görebilir.");
        return "redirect:/ogretmen/ogrenciler/" + session.getStudent().getId() + "#dersler";
    }

    // ---------- Veli mesajları ----------

    @GetMapping("/ogrenciler/{id}/veli-mesajlari")
    public String thread(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId, Model model) {
        User student = myStudent(me.getId(), studentId);
        model.addAttribute("messages", messages.thread(me.getId(), me.getId(), studentId));
        model.addAttribute("student", student);
        model.addAttribute("teacher", userService.get(me.getId()));
        model.addAttribute("parents", parents.parentsOf(studentId));
        model.addAttribute("postUrl", "/ogretmen/ogrenciler/" + studentId + "/veli-mesajlari");
        model.addAttribute("backUrl", "/ogretmen/ogrenciler/" + studentId);
        return "messages";
    }

    @PostMapping("/ogrenciler/{id}/veli-mesajlari")
    public String post(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                       @RequestParam(name = "body") String body) {
        messages.post(me.getId(), me.getId(), studentId, body);
        return "redirect:/ogretmen/ogrenciler/" + studentId + "/veli-mesajlari#son";
    }

    private User myStudent(Long teacherId, Long studentId) {
        return userService.studentsOf(teacherId).stream()
                .filter(s -> s.getId().equals(studentId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    static String inviteLink(String parentCode) {
        return ServletUriComponentsBuilder.fromCurrentContextPath().path("/kayit")
                .queryParam("veli", parentCode).toUriString();
    }
}
