package com.furkanilematematik.web;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.security.SessionRefresher;
import com.furkanilematematik.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.Map;

@Controller
public class HomeController {

    private final UserService userService;
    private final SessionRefresher sessionRefresher;

    public HomeController(UserService userService, SessionRefresher sessionRefresher) {
        this.userService = userService;
        this.sessionRefresher = sessionRefresher;
    }

    /** Giriş sonrası herkes buraya gelir ve rolüne göre yönlendirilir. */
    @GetMapping("/")
    public String home(@AuthenticationPrincipal AppUserDetails principal,
                       HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
        // Buraya mesajla gelindiyse ("hata"/"basari") mesaj bir sonraki sayfaya da taşınsın
        Map<String, ?> flash = RequestContextUtils.getInputFlashMap(request);
        if (flash != null) {
            flash.forEach(redirect::addFlashAttribute);
        }
        User me = userService.get(principal.getId());
        if (principal.isStale(me)) {
            sessionRefresher.refresh(me, request, response);
        }
        if (me.isStudent()) {
            return "redirect:/ogrenci";
        }
        if (me.isParent()) {
            return "redirect:/veli";
        }
        return me.isPending() ? "redirect:/onay-bekliyor" : "redirect:/ogretmen";
    }

    @GetMapping("/onay-bekliyor")
    public String pending() {
        return "pending";
    }
}
