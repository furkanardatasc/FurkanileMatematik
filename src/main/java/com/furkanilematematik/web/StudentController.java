package com.furkanilematematik.web;

import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.QuestionStatus;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.TopicRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.LessonSessionService;
import com.furkanilematematik.service.ParentService;
import com.furkanilematematik.service.QuestionService;
import com.furkanilematematik.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/ogrenci")
public class StudentController {

    private final UserService userService;
    private final QuestionService questionService;
    private final TopicRepository topics;
    private final ParentService parents;
    private final LessonSessionService lessons;

    public StudentController(UserService userService, QuestionService questionService, TopicRepository topics,
                             ParentService parents, LessonSessionService lessons) {
        this.parents = parents;
        this.lessons = lessons;
        this.userService = userService;
        this.questionService = questionService;
        this.topics = topics;
    }

    @GetMapping
    public String home(@AuthenticationPrincipal AppUserDetails me,
                       @RequestParam(name = "durum", required = false) QuestionStatus status, Model model) {
        model.addAttribute("questions", questionService.studentQuestions(me.getId(), status));
        model.addAttribute("counts", questionService.studentCounts(me.getId()));
        model.addAttribute("statuses", QuestionStatus.values());
        model.addAttribute("status", status);
        model.addAttribute("hasTeacher", !userService.teachersOf(me.getId()).isEmpty());
        lessons.syncForStudent(me.getId());
        model.addAttribute("homework", lessons.latestHomework(me.getId()).orElse(null));
        addParentInvite(me.getId(), model);
        return "student/home";
    }

    @GetMapping("/soru-gonder")
    public String newQuestion(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User student = userService.get(me.getId());
        model.addAttribute("teachers", userService.teachersOf(me.getId()));
        model.addAttribute("topics", student.getGradeLevel() == null
                ? List.of()
                : topics.findByGradeLevelOrderBySortOrderAscNameAsc(student.getGradeLevel()));
        return "student/new-question";
    }

    @PostMapping("/soru-gonder")
    public String sendQuestion(@AuthenticationPrincipal AppUserDetails me,
                               @RequestParam(name = "teacherId", required = false) Long teacherId,
                               @RequestParam(name = "topicId", required = false) Long topicId,
                               @RequestParam(name = "note", required = false) String note,
                               @RequestParam(name = "image", required = false) MultipartFile image,
                               RedirectAttributes redirect) {
        Question question = questionService.create(me.getId(), teacherId, topicId, note, image);
        redirect.addFlashAttribute("basari", "Sorun öğretmenine gönderildi.");
        return "redirect:/sorular/" + question.getId();
    }

    @GetMapping("/ogretmenlerim")
    public String teachers(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("teachers", userService.teachersOf(me.getId()));
        model.addAttribute("parents", parents.parentsOf(me.getId()));
        addParentInvite(me.getId(), model);
        return "student/teachers";
    }

    @PostMapping("/ogretmenlerim")
    public String joinTeacher(@AuthenticationPrincipal AppUserDetails me,
                              @RequestParam(name = "code") String code, RedirectAttributes redirect) {
        User teacher = userService.joinTeacher(me.getId(), code);
        redirect.addFlashAttribute("basari", teacher.getFullName() + " artık öğretmenin. Soru gönderebilirsin.");
        return "redirect:/ogrenci/ogretmenlerim";
    }

    /** Velini davet et: kod ve link (veli onayı yoksa ana sayfada da gösterilir). */
    private void addParentInvite(Long studentId, Model model) {
        String code = parents.inviteCodeFor(studentId);
        model.addAttribute("parentInviteCode", code);
        model.addAttribute("parentInviteLink", TeacherStudentController.inviteLink(code));
    }
}
