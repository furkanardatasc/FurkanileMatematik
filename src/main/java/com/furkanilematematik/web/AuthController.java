package com.furkanilematematik.web;

import com.furkanilematematik.domain.GradeLevels;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.UserService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/giris")
    public String login() {
        return "login";
    }

    /** KVKK aydınlatma metni (giriş yapmadan da okunabilir). */
    @GetMapping("/gizlilik")
    public String privacy() {
        return "privacy";
    }

    /** Öğretmenin paylaştığı link: /kayit?kod=ABC123 → kod hazır dolu gelir. */
    @GetMapping("/kayit")
    public String registerForm(@RequestParam(name = "kod", required = false) String code, Model model) {
        RegisterForm form = new RegisterForm();
        form.setInviteCode(code);
        model.addAttribute("form", form);
        return showRegister(model);
    }

    @PostMapping("/kayit")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult binding,
                           Model model, RedirectAttributes redirect) {
        if (form.getRole() == Role.STUDENT && form.getGradeLevel() == null) {
            binding.rejectValue("gradeLevel", "required", "Sınıfını seç.");
        }
        if (binding.hasErrors()) {
            return showRegister(model);
        }
        try {
            User user = userService.register(form);
            String message = user.isPending()
                    ? "Hesabın oluşturuldu. Yönetici onayından sonra öğrencilerini ekleyebilirsin."
                    : "Hesabın oluşturuldu. Şimdi giriş yapabilirsin.";
            redirect.addFlashAttribute("basari", message);
            redirect.addFlashAttribute("email", user.getEmail());
            return "redirect:/giris";
        } catch (BusinessException e) {
            model.addAttribute("hata", e.getMessage());
            return showRegister(model);
        }
    }

    private String showRegister(Model model) {
        model.addAttribute("grades", GradeLevels.OPTIONS);
        return "register";
    }
}
