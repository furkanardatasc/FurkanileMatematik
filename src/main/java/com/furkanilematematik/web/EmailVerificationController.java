package com.furkanilematematik.web;

import com.furkanilematematik.domain.EmailCode;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.EmailCodeService;
import com.furkanilematematik.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Kayıttan sonra e-postaya gelen 6 haneli kodla e-posta doğrulama. Doğrulanana kadar başka sayfa açılmaz. */
@Controller
@RequestMapping("/dogrula")
public class EmailVerificationController {

    private final EmailCodeService emailCodes;
    private final UserService userService;

    public EmailVerificationController(EmailCodeService emailCodes, UserService userService) {
        this.emailCodes = emailCodes;
        this.userService = userService;
    }

    @GetMapping
    public String page(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User user = userService.get(me.getId());
        if (!user.isEmailVerificationPending()) {
            return "redirect:/";
        }
        if (!emailCodes.isMailEnabled()) {
            // E-posta kapatıldıysa kimse bu sayfada takılı kalmasın
            emailCodes.markVerified(user.getId());
            return "redirect:/";
        }
        model.addAttribute("resendWait", emailCodes.resendWaitSeconds(user.getId(), EmailCode.Purpose.VERIFY_EMAIL));
        return "account/verify";
    }

    @PostMapping
    public String verify(@AuthenticationPrincipal AppUserDetails me,
                         @RequestParam(name = "code", defaultValue = "") String code, RedirectAttributes redirect) {
        try {
            emailCodes.verifyEmail(me.getId(), code);
        } catch (BusinessException e) {
            redirect.addFlashAttribute("hata", e.getMessage());
            return "redirect:/dogrula";
        }
        redirect.addFlashAttribute("basari", "E-postan doğrulandı. Hoş geldin!");
        return "redirect:/";
    }

    @PostMapping("/tekrar-gonder")
    public String resend(@AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            emailCodes.resendVerification(me.getId());
            redirect.addFlashAttribute("basari", "Yeni kodu gönderdik. Gelen kutunu (ve gereksiz klasörünü) kontrol et.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("hata", e.getMessage());
        }
        return "redirect:/dogrula";
    }
}
