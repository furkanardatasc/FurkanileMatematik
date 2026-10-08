package com.furkanilematematik.web;

import com.furkanilematematik.domain.QuestionStatus;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.QuestionService;
import com.furkanilematematik.service.ReviewService;
import com.furkanilematematik.service.UserService;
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

import java.util.List;

@Controller
@RequestMapping("/ogretmen")
public class TeacherController {

    /** Sekme değeri: "TUMU" tüm sorular, boş ise bekleyenler. */
    private static final String ALL = "TUMU";

    private final UserService userService;
    private final QuestionService questionService;
    private final ReviewService reviews;

    public TeacherController(UserService userService, QuestionService questionService, ReviewService reviews) {
        this.userService = userService;
        this.questionService = questionService;
        this.reviews = reviews;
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
        List<StudentRow> rows = userService.studentsOf(me.getId()).stream()
                .map(s -> new StudentRow(s,
                        questionService.countFor(me.getId(), s.getId()),
                        questionService.countFor(me.getId(), s.getId(), QuestionStatus.WAITING)))
                .toList();
        String joinLink = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/kayit").queryParam("kod", teacher.getInviteCode()).toUriString();
        model.addAttribute("rows", rows);
        model.addAttribute("inviteCode", teacher.getInviteCode());
        model.addAttribute("joinLink", joinLink);
        return "teacher/students";
    }

    /** Öğrencinin zayıf konuları ve son testleri. */
    @GetMapping("/ogrenciler/{id}")
    public String student(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId, Model model) {
        User student = userService.studentsOf(me.getId()).stream()
                .filter(s -> s.getId().equals(studentId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("student", student);
        model.addAttribute("overview", reviews.overview(studentId));
        model.addAttribute("advice", reviews.advice(studentId).orElse(null));
        return "teacher/student-detail";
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

        StudentRow(User student, long total, long waiting) {
            this.student = student;
            this.total = total;
            this.waiting = waiting;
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
