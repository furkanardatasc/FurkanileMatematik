package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.AccountService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Hesabım: şifre değiştirme ve geçici şifreyle açılan hesabın ilk kurulumu. */
@Controller
@RequestMapping("/hesap")
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public String account() {
        return "account/account";
    }

    @PostMapping("/sifre")
    public String changePassword(@AuthenticationPrincipal AppUserDetails me,
                                 @RequestParam(name = "current") String current,
                                 @RequestParam(name = "password") String password,
                                 @RequestParam(name = "repeat") String repeat, RedirectAttributes redirect) {
        accounts.changePassword(me.getId(), current, password, repeat);
        redirect.addFlashAttribute("basari", "Şifren değiştirildi. Diğer cihazlarda tekrar giriş yapman gerekebilir.");
        return "redirect:/hesap";
    }

    /** Geçici şifreyle ilk giriş: kendi şifresini belirler (bu yapılmadan başka sayfa açılmaz). */
    @GetMapping("/kur")
    public String setup(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User user = accounts.get(me.getId());
        if (!user.isMustChangePassword()) {
            return "redirect:/";
        }
        model.addAttribute("needsPrivacy", user.getPrivacyAcceptedAt() == null);
        return "account/setup";
    }

    @PostMapping("/kur")
    public String completeSetup(@AuthenticationPrincipal AppUserDetails me,
                                @RequestParam(name = "password") String password,
                                @RequestParam(name = "repeat") String repeat,
                                @RequestParam(name = "privacyAccepted", defaultValue = "false") boolean privacyAccepted,
                                @RequestParam(name = "adult", defaultValue = "false") boolean adult,
                                RedirectAttributes redirect) {
        accounts.completeSetup(me.getId(), password, repeat, privacyAccepted, adult);
        redirect.addFlashAttribute("basari", "Hoş geldin! Şifren kaydedildi.");
        return "redirect:/";
    }
}
