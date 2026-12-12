package com.furkanilematematik.web;

import com.furkanilematematik.domain.QuestionStatus;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.LessonAccount;
import com.furkanilematematik.service.LessonSessionService;
import com.furkanilematematik.service.QuestionService;
import com.furkanilematematik.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@Controller
@RequestMapping("/ogretmen")
public class TeacherController {

    /** Sekme değeri: "TUMU" tüm sorular, boş ise bekleyenler. */
    private static final String ALL = "TUMU";

    private final UserService userService;
    private final QuestionService questionService;
    private final LessonSessionService lessons;

    public TeacherController(UserService userService, QuestionService questionService, LessonSessionService lessons) {
        this.userService = userService;
        this.questionService = questionService;
        this.lessons = lessons;
    }

    @GetMapping
    public String inbox(@AuthenticationPrincipal AppUserDetails me,
                        @RequestParam(name = "durum", required = false) String tab, Model model) {
        QuestionStatus status = ALL.equals(tab) ? null : parseStatus(tab);
        model.addAttribute("questions", questionService.teacherQuestions(me.getId(), status));
        model.addAttribute("counts", questionService.teacherCounts(me.getId()));
        model.addAttribute("statuses", QuestionStatus.values());
        model.addAttribute("status", status);
        return "teacher/home";
    }

    @GetMapping("/ogrenciler")
    public String students(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User teacher = userService.get(me.getId());
        lessons.syncForTeacher(me.getId());
        List<StudentRow> rows = userService.studentsOf(me.getId()).stream()
                .map(s -> new StudentRow(s,
                        questionService.countFor(me.getId(), s.getId()),
                        questionService.countFor(me.getId(), s.getId(), QuestionStatus.WAITING),
                        lessons.account(me.getId(), s.getId())))
                .toList();
        model.addAttribute("teacher", teacher);
        model.addAttribute("pendingPayments", rows.stream().mapToLong(StudentRow::getPendingPayments).sum());
        String joinLink = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/kayit").queryParam("kod", teacher.getInviteCode()).toUriString();
        model.addAttribute("rows", rows);
        model.addAttribute("inviteCode", teacher.getInviteCode());
        model.addAttribute("joinLink", joinLink);
        return "teacher/students";
    }

    @PostMapping("/davet-kodu")
    public String regenerateCode(@AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        String code = userService.regenerateInviteCode(me.getId());
        redirect.addFlashAttribute("basari", "Yeni davet kodun: " + code + ". Eski kod artık çalışmaz.");
        return "redirect:/ogretmen/ogrenciler";
    }

    private static QuestionStatus parseStatus(String tab) {
        try {
            return tab == null || tab.isBlank() ? QuestionStatus.WAITING : QuestionStatus.valueOf(tab);
        } catch (IllegalArgumentException e) {
            return QuestionStatus.WAITING;
        }
    }

    public static class StudentRow {
        private final User student;
        private final long total;
        private final long waiting;
        private final LessonAccount account;

        StudentRow(User student, long total, long waiting, LessonAccount account) {
            this.student = student;
            this.total = total;
            this.waiting = waiting;
            this.account = account;
        }

        /** Borç etiketi ve onay bekleyen ödeme bildirimi (sadece öğretmen görür). */
        public LessonAccount getAccount() {
            return account;
        }

        public long getPendingPayments() {
            return account.getPendingPayments().size();
        }

        public User getStudent() {
            return student;
        }

        public long getTotal() {
            return total;
        }

        public long getWaiting() {
            return waiting;
        }
    }
}
