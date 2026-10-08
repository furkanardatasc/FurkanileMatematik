package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.CalendarService;
import com.furkanilematematik.service.LessonSessionService;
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

import java.time.LocalTime;
import java.util.List;

@Controller
@RequestMapping("/ogrenci")
public class StudentCalendarController {

    private final CalendarService calendar;
    private final LessonSessionService lessons;

    public StudentCalendarController(CalendarService calendar, LessonSessionService lessons) {
        this.lessons = lessons;
        this.calendar = calendar;
    }

    /** Sadece özel ders veren öğretmenlerin takvimi görünür. */
    @GetMapping("/takvim")
    public String calendar(@AuthenticationPrincipal AppUserDetails me,
                           @RequestParam(name = "ogretmen", required = false) Long teacherId, Model model) {
        List<User> teachers = calendar.lessonTeachersOf(me.getId());
        User selected = teachers.stream()
                .filter(t -> t.getId().equals(teacherId))
                .findFirst()
                .orElse(teachers.isEmpty() ? null : teachers.get(0));
        model.addAttribute("teachers", teachers);
        model.addAttribute("selected", selected);
        model.addAttribute("freeDays", selected == null ? List.of() : calendar.freeWeeklySlots(selected));
        model.addAttribute("lessons", calendar.studentLessons(me.getId()));
        model.addAttribute("upcoming", calendar.upcomingForStudent(me.getId()));
        lessons.syncForStudent(me.getId());
        model.addAttribute("sessions", lessons.recentForStudent(me.getId()));
        return "student/calendar";
    }

    @GetMapping("/takvim/talep")
    public String requestForm(@AuthenticationPrincipal AppUserDetails me,
                              @RequestParam(name = "ogretmen") Long teacherId,
                              @RequestParam(name = "gun") int dayOfWeek,
                              @RequestParam(name = "saat") @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                              Model model) {
        User teacher = lessonTeacher(me.getId(), teacherId);
        model.addAttribute("teacher", teacher);
        model.addAttribute("slot", calendar.findFreeWeeklySlot(teacher, dayOfWeek, start));
        return "student/lesson-request";
    }

    @PostMapping("/takvim/talep")
    public String request(@AuthenticationPrincipal AppUserDetails me,
                          @RequestParam(name = "teacherId") Long teacherId,
                          @RequestParam(name = "gun") int dayOfWeek,
                          @RequestParam(name = "saat") @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                          @RequestParam(name = "note", required = false) String note, RedirectAttributes redirect) {
        lessonTeacher(me.getId(), teacherId);
        WeeklyLesson lesson = calendar.requestWeekly(me.getId(), teacherId, dayOfWeek, start, note);
        redirect.addFlashAttribute("basari", "Haftalık ders talebin gönderildi: " + lesson.getScheduleLabel()
                + ". Öğretmenin onaylayınca her hafta bu saatte dersin olacak.");
        return "redirect:/ogrenci/takvim?ogretmen=" + teacherId;
    }

    @PostMapping("/dersler/{id}/geri-cek")
    public String withdraw(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                           RedirectAttributes redirect) {
        calendar.withdrawRequest(me.getId(), id);
        redirect.addFlashAttribute("basari", "Talebin geri çekildi.");
        return "redirect:/ogrenci/takvim";
    }

    private User lessonTeacher(Long studentId, Long teacherId) {
        return calendar.lessonTeachersOf(studentId).stream()
                .filter(t -> t.getId().equals(teacherId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
