package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.CalendarService;
import com.furkanilematematik.service.LessonSessionService;
import com.furkanilematematik.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalTime;

@Controller
@RequestMapping("/ogretmen")
public class TeacherCalendarController {

    private final CalendarService calendar;
    private final UserService userService;
    private final LessonSessionService lessons;

    public TeacherCalendarController(CalendarService calendar, UserService userService, LessonSessionService lessons) {
        this.lessons = lessons;
        this.calendar = calendar;
        this.userService = userService;
    }

    @GetMapping("/takvim")
    public String calendar(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User teacher = userService.get(me.getId());
        model.addAttribute("teacher", teacher);
        lessons.syncForTeacher(me.getId());
        model.addAttribute("pendingNotes", lessons.pendingNotes(me.getId()));
        model.addAttribute("requests", calendar.pendingRequests(me.getId()));
        model.addAttribute("activeLessons", calendar.activeLessons(me.getId()));
        model.addAttribute("upcoming", calendar.upcomingForTeacher(me.getId()));
        model.addAttribute("rules", calendar.weeklyRules(me.getId()));
        model.addAttribute("preview", calendar.freeWeeklySlots(teacher));
        model.addAttribute("students", userService.studentsOf(me.getId()));
        model.addAttribute("days", CalendarService.dayOptions());
        return "teacher/calendar";
    }

    @PostMapping("/takvim/ayarlar")
    public String settings(@AuthenticationPrincipal AppUserDetails me,
                           @RequestParam(name = "givesLessons", defaultValue = "false") boolean givesLessons,
                           @RequestParam(name = "lessonMinutes") int lessonMinutes, RedirectAttributes redirect) {
        calendar.updateSettings(me.getId(), givesLessons, lessonMinutes);
        redirect.addFlashAttribute("basari", givesLessons
                ? "Ayarlar kaydedildi. Öğrencilerin takvimini görebilir."
                : "Ayarlar kaydedildi. Takvim öğrencilerine gizlendi.");
        return "redirect:/ogretmen/takvim";
    }

    @PostMapping("/takvim/haftalik")
    public String addRule(@AuthenticationPrincipal AppUserDetails me,
                          @RequestParam(name = "dayOfWeek") int dayOfWeek,
                          @RequestParam(name = "start") @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                          @RequestParam(name = "end") @DateTimeFormat(pattern = "HH:mm") LocalTime end) {
        calendar.addWeeklyRule(me.getId(), dayOfWeek, start, end);
        return "redirect:/ogretmen/takvim#musaitlik";
    }

    @PostMapping("/takvim/haftalik/{id}/sil")
    public String deleteRule(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id) {
        calendar.deleteWeeklyRule(me.getId(), id);
        return "redirect:/ogretmen/takvim#musaitlik";
    }

    // ---------- Haftalık dersler ----------

    @PostMapping("/dersler/ata")
    public String assign(@AuthenticationPrincipal AppUserDetails me,
                         @RequestParam(name = "studentId") Long studentId,
                         @RequestParam(name = "dayOfWeek") int dayOfWeek,
                         @RequestParam(name = "start") @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                         RedirectAttributes redirect) {
        WeeklyLesson lesson = calendar.assign(me.getId(), studentId, dayOfWeek, start);
        redirect.addFlashAttribute("basari", lesson.getStudent().getFullName() + ": " + lesson.getScheduleLabel());
        return "redirect:/ogretmen/takvim";
    }

    @PostMapping("/dersler/{id}/onayla")
    public String approve(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                          RedirectAttributes redirect) {
        WeeklyLesson lesson = calendar.approve(id, me.getId());
        redirect.addFlashAttribute("basari", lesson.getStudent().getFullName() + " ile haftalık ders onaylandı: "
                + lesson.getScheduleLabel());
        return "redirect:/ogretmen/takvim";
    }

    @PostMapping("/dersler/{id}/reddet")
    public String reject(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                         RedirectAttributes redirect) {
        calendar.reject(id, me.getId());
        redirect.addFlashAttribute("basari", "Talep reddedildi, saat tekrar boşa çıktı.");
        return "redirect:/ogretmen/takvim";
    }

    @PostMapping("/dersler/{id}/bitir")
    public String end(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                      RedirectAttributes redirect) {
        WeeklyLesson lesson = calendar.end(id, me.getId());
        redirect.addFlashAttribute("basari", lesson.getStudent().getFullName() + " ile haftalık ders sona erdi.");
        return "redirect:/ogretmen/takvim";
    }

    // ---------- Tek haftalık değişiklikler ----------

    @PostMapping("/dersler/{id}/hafta/iptal")
    public String cancelWeek(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                             @RequestParam(name = "date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                             RedirectAttributes redirect) {
        calendar.cancelWeek(me.getId(), id, date);
        redirect.addFlashAttribute("basari", "Sadece bu haftanın dersi iptal edildi. Sonraki haftalar devam ediyor.");
        return "redirect:/ogretmen/takvim#yaklasan";
    }

    @PostMapping("/dersler/{id}/hafta/tasi")
    public String moveWeek(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                           @RequestParam(name = "date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                           @RequestParam(name = "newDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate newDate,
                           @RequestParam(name = "newStart") @DateTimeFormat(pattern = "HH:mm") LocalTime newStart,
                           RedirectAttributes redirect) {
        calendar.moveWeek(me.getId(), id, date, newDate, newStart);
        redirect.addFlashAttribute("basari", "Bu haftanın dersi taşındı. Sonraki haftalar normal saatinde.");
        return "redirect:/ogretmen/takvim#yaklasan";
    }

    @PostMapping("/dersler/{id}/hafta/geri-al")
    public String restoreWeek(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                              @RequestParam(name = "date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        calendar.restoreWeek(me.getId(), id, date);
        return "redirect:/ogretmen/takvim#yaklasan";
    }
}
