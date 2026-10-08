package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Yönetici: yeni öğretmen hesaplarını onaylar. */
@Controller
@RequestMapping("/yonetim")
public class AdminController {

    private final UserService userService;

    public AdminController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String teachers(Model model) {
        model.addAttribute("pending", userService.teachersWithStatus(UserStatus.PENDING));
        model.addAttribute("active", userService.teachersWithStatus(UserStatus.ACTIVE));
        return "admin/teachers";
    }

    @PostMapping("/ogretmen/{id}/onayla")
    public String approve(@PathVariable("id") Long id, RedirectAttributes redirect) {
        User teacher = userService.approveTeacher(id);
        redirect.addFlashAttribute("basari", teacher.getFullName() + " onaylandı.");
        return "redirect:/yonetim";
    }

    @PostMapping("/ogretmen/{id}/reddet")
    public String reject(@PathVariable("id") Long id, RedirectAttributes redirect) {
        User teacher = userService.rejectTeacher(id);
        redirect.addFlashAttribute("basari", teacher.getFullName() + " başvurusu silindi.");
        return "redirect:/yonetim";
    }
}
