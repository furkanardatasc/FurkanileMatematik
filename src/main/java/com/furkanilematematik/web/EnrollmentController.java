package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.EnrollmentService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Öğrenciyi listeden çıkarma (öğretmen) ve öğretmenden ayrılma (öğrenci). */
@Controller
public class EnrollmentController {

    private final EnrollmentService enrollment;

    public EnrollmentController(EnrollmentService enrollment) {
        this.enrollment = enrollment;
    }

    @PostMapping("/ogretmen/ogrenciler/{id}/cikar")
    public String removeStudent(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId,
                                RedirectAttributes redirect) {
        User student = enrollment.removeStudent(me.getId(), studentId);
        redirect.addFlashAttribute("basari", student.getFullName() + " öğrenci listenden çıkarıldı.");
        return "redirect:/ogretmen/ogrenciler";
    }

    @PostMapping("/ogrenci/ogretmenlerim/{id}/ayril")
    public String leaveTeacher(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long teacherId,
                               RedirectAttributes redirect) {
        User teacher = enrollment.leaveTeacher(me.getId(), teacherId);
        redirect.addFlashAttribute("basari", teacher.getFullName() + " artık öğretmenin değil.");
        return "redirect:/ogrenci/ogretmenlerim";
    }
}
