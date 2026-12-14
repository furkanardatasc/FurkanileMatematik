package com.furkanilematematik.web;

import com.furkanilematematik.domain.GradeLevels;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.SessionRefresher;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.EmailCodeService;
import com.furkanilematematik.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Locale;

@Controller
public class AuthController {

    private final UserService userService;
    private final EmailCodeService emailCodes;
    private final SessionRefresher sessionRefresher;

    public AuthController(UserService userService, EmailCodeService emailCodes, SessionRefresher sessionRefresher) {
        this.userService = userService;
        this.emailCodes = emailCodes;
        this.sessionRefresher = sessionRefresher;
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

    /**
     * Öğretmenin paylaştığı link: /kayit?kod=ABC123 → öğrenci kaydı, kod hazır dolu.
     * Öğrencinin velisine gönderdiği link: /kayit?veli=XYZ789 → veli kaydı, kod hazır dolu.
     */
    @GetMapping("/kayit")
    public String registerForm(@RequestParam(name = "kod", required = false) String code,
                               @RequestParam(name = "veli", required = false) String parentCode, Model model) {
        RegisterForm form = new RegisterForm();
        form.setInviteCode(code);
        if (parentCode != null) {
            form.setRole(Role.PARENT);
            form.setParentCode(parentCode);
        }
        model.addAttribute("form", form);
        return showRegister(model);
    }

    @PostMapping("/kayit")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult binding,
                           Model model, RedirectAttributes redirect,
                           HttpServletRequest request, HttpServletResponse response) {
        if (form.getRole() == Role.STUDENT && form.getGradeLevel() == null) {
            binding.rejectValue("gradeLevel", "required", "Sınıfını seç.");
        }
        if (form.getRole() == Role.PARENT) {
            if (form.getParentCode() == null || form.getParentCode().isBlank()) {
                binding.rejectValue("parentCode", "required", "Çocuğunun veli davet kodunu yaz.");
            }
            if (!form.isParentConsent()) {
                binding.rejectValue("parentConsent", "required", "Devam etmek için onay vermelisin.");
            }
        }
        if (binding.hasErrors()) {
            return showRegister(model);
        }
        try {
            User user = userService.register(form);
            if (user.isEmailVerificationPending()) {
                // Kod e-postaya gitti: şifreyi az önce yazdı, tekrar sormadan oturum aç ve doğrulama sayfasına götür
                request.getSession(true);
                request.changeSessionId();
                sessionRefresher.refresh(user, request, response);
                redirect.addFlashAttribute("basari", "Hesabın oluşturuldu. " + user.getEmail()
                        + " adresine 6 haneli bir kod gönderdik.");
                return "redirect:/dogrula";
            }
            String message = user.isPending()
                    ? "Hesabın oluşturuldu. Yönetici onayından sonra öğrencilerini ekleyebilirsin."
                    : "Hesabın oluşturuldu. Şimdi giriş yapabilirsin.";
            redirect.addFlashAttribute("basari", message);
            redirect.addFlashAttribute("email", user.getEmail());
            return "redirect:/giris";
        } catch (BusinessException e) {
            model.addAttribute("hata", e.getMessage());
            return showRegister(model);
        } catch (DataIntegrityViolationException e) {
            // Aynı anda iki kez gönderilirse (çift tıklama) ikinci istek buraya düşer: hesap zaten açılmıştır
            redirect.addFlashAttribute("basari", "Bu e-posta ile hesap zaten açılmış. Giriş yapabilirsin.");
            redirect.addFlashAttribute("email", form.getEmail().trim().toLowerCase(Locale.ROOT));
            return "redirect:/giris";
        }
    }

    // ---------- Şifremi unuttum ----------

    @GetMapping("/sifremi-unuttum")
    public String forgotPassword(Model model) {
        model.addAttribute("mailEnabled", emailCodes.isMailEnabled());
        return "forgot-password";
    }

    /** Hesap olsun olmasın aynı mesaj gösterilir: hangi e-postanın kayıtlı olduğu buradan anlaşılmasın. */
    @PostMapping("/sifremi-unuttum")
    public String sendResetCode(@RequestParam(name = "email", defaultValue = "") String email,
                                Model model, RedirectAttributes redirect) {
        if (!emailCodes.isMailEnabled()) {
            return "redirect:/sifremi-unuttum";
        }
        String address = email.strip().toLowerCase(Locale.ROOT);
        if (address.isEmpty() || address.length() > 255 || !address.contains("@")) {
            model.addAttribute("mailEnabled", true);
            model.addAttribute("hata", "Kayıt olurken kullandığın e-posta adresini yaz.");
            model.addAttribute("email", email);
            return "forgot-password";
        }
        emailCodes.requestPasswordReset(address);
        redirect.addFlashAttribute("basari", "Bu e-postayla bir hesap varsa 6 haneli bir kod gönderdik. "
                + "Gelen kutunu (ve gereksiz klasörünü) kontrol et.");
        redirect.addFlashAttribute("email", address);
        return "redirect:/sifremi-unuttum/kod";
    }

    @GetMapping("/sifremi-unuttum/kod")
    public String resetForm() {
        if (!emailCodes.isMailEnabled()) {
            return "redirect:/sifremi-unuttum";
        }
        return "reset-password";
    }

    @PostMapping("/sifremi-unuttum/kod")
    public String resetPassword(@RequestParam(name = "email", defaultValue = "") String email,
                                @RequestParam(name = "code", defaultValue = "") String code,
                                @RequestParam(name = "password", defaultValue = "") String password,
                                @RequestParam(name = "repeat", defaultValue = "") String repeat,
                                Model model, RedirectAttributes redirect) {
        if (!emailCodes.isMailEnabled()) {
            return "redirect:/sifremi-unuttum";
        }
        String address = email.strip().toLowerCase(Locale.ROOT);
        try {
            emailCodes.resetPassword(address, code, password, repeat);
        } catch (BusinessException e) {
            model.addAttribute("hata", e.getMessage());
            model.addAttribute("email", address);
            return "reset-password";
        }
        redirect.addFlashAttribute("basari", "Şifren yenilendi. Yeni şifrenle giriş yapabilirsin.");
        redirect.addFlashAttribute("email", address);
        return "redirect:/giris";
    }

    private String showRegister(Model model) {
        model.addAttribute("grades", GradeLevels.OPTIONS);
        return "register";
    }
}
