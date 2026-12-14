package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.TeacherSubscriptionService;
import com.furkanilematematik.service.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Öğretmenin üyelik sayfası: aylık ücret açıksa havale bilgisi ve "Ödedim" bildirimi. Yönetici ödemez. */
@Controller
@RequestMapping("/ogretmen/uyelik")
public class TeacherSubscriptionController {

    private final TeacherSubscriptionService subscriptions;
    private final UserService userService;

    public TeacherSubscriptionController(TeacherSubscriptionService subscriptions, UserService userService) {
        this.subscriptions = subscriptions;
        this.userService = userService;
    }

    @GetMapping
    public String page(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User teacher = userService.get(me.getId());
        if (teacher.isAdmin()) {
            return "redirect:/yonetim/uyelikler";
        }
        boolean enabled = subscriptions.isFeeEnabled();
        model.addAttribute("feeEnabled", enabled);
        if (enabled) {
            model.addAttribute("feeLabel", subscriptions.feeLabel());
            model.addAttribute("periodLabel", subscriptions.currentPeriodLabel());
            model.addAttribute("status", subscriptions.statusOf(teacher, subscriptions.currentPeriod()));
            model.addAttribute("payee", subscriptions.payee().filter(p -> p.getIban() != null).orElse(null));
            model.addAttribute("transferDescription", subscriptions.transferDescription(teacher));
        }
        model.addAttribute("history", subscriptions.history(teacher.getId()));
        return "teacher/subscription";
    }

    @PostMapping("/odedim")
    public String report(@AuthenticationPrincipal AppUserDetails me,
                         @RequestParam(name = "receipt", required = false) MultipartFile receipt,
                         RedirectAttributes redirect) {
        try {
            subscriptions.report(me.getId(), receipt);
            redirect.addFlashAttribute("basari", "Bildirimin yöneticiye gitti. Onaylanınca burada “Ödedi” görünecek.");
        } catch (DataIntegrityViolationException e) {
            // İki kez gönderildiyse ilki zaten kaydedildi
            redirect.addFlashAttribute("hata", "Bu ayın ödemesini zaten bildirdin.");
        }
        return "redirect:/ogretmen/uyelik";
    }

    @PostMapping("/{id}/geri-al")
    public String cancel(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                         RedirectAttributes redirect) {
        subscriptions.cancelReport(id, me.getId());
        redirect.addFlashAttribute("basari", "Ödeme bildirimin geri alındı.");
        return "redirect:/ogretmen/uyelik";
    }
}
