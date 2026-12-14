package com.furkanilematematik.web;

import com.furkanilematematik.domain.GradeLevels;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.TeacherSubscriptionPayment;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.AccountService;
import com.furkanilematematik.service.ParentService;
import com.furkanilematematik.service.TeacherSubscriptionService;
import com.furkanilematematik.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Yönetim paneli (sadece yönetici): öğretmen başvurularını onaylar, öğrenci/öğretmen hesabı açar
 * (kullanıcı adı + geçici şifre), öğrencilere öğretmen atar, şifre sıfırlar, hesap dondurur, öğretmen üyelik
 * ücretini açıp kapatır ve üyelik ödemelerini onaylar.
 */
@Controller
@RequestMapping("/yonetim")
public class AdminController {

    private final UserService userService;
    private final AccountService accounts;
    private final ParentService parents;
    private final TeacherSubscriptionService subscriptions;

    public AdminController(UserService userService, AccountService accounts, ParentService parents,
                           TeacherSubscriptionService subscriptions) {
        this.userService = userService;
        this.accounts = accounts;
        this.parents = parents;
        this.subscriptions = subscriptions;
    }

    // ---------- Öğretmenler ----------

    @GetMapping
    public String teachers(Model model) {
        model.addAttribute("pending", userService.teachersWithStatus(UserStatus.PENDING));
        model.addAttribute("active", userService.teachersWithStatus(UserStatus.ACTIVE));
        model.addAttribute("disabled", userService.teachersWithStatus(UserStatus.DISABLED));
        model.addAttribute("tab", "ogretmenler");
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

    // ---------- Öğrenciler ve veliler ----------

    @GetMapping("/ogrenciler")
    public String students(Model model) {
        model.addAttribute("students", accounts.students());
        model.addAttribute("parents", accounts.parents());
        model.addAttribute("tab", "ogrenciler");
        return "admin/students";
    }

    // ---------- Yeni hesap ----------

    @GetMapping("/yeni")
    public String newAccount(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("teachers", accounts.activeTeachers());
        model.addAttribute("grades", GradeLevels.OPTIONS);
        model.addAttribute("meId", me.getId());
        model.addAttribute("tab", "yeni");
        return "admin/new-account";
    }

    @PostMapping("/yeni")
    public String create(@AuthenticationPrincipal AppUserDetails me,
                         @RequestParam(name = "role", defaultValue = "STUDENT") Role role,
                         @RequestParam(name = "fullName") String fullName,
                         @RequestParam(name = "username", required = false) String username,
                         @RequestParam(name = "gradeLevel", required = false) Integer gradeLevel,
                         @RequestParam(name = "adult", defaultValue = "false") boolean adult,
                         @RequestParam(name = "teacherIds", required = false) List<Long> teacherIds,
                         RedirectAttributes redirect) {
        AccountService.Credentials credentials = accounts.create(me.getId(), role, fullName, username, gradeLevel,
                adult, teacherIds);
        showCredentials(redirect, credentials, credentials.user().getFullName() + " hesabı açıldı.");
        return "redirect:/yonetim/kullanici/" + credentials.user().getId();
    }

    // ---------- Tek kullanıcı ----------

    @GetMapping("/kullanici/{id}")
    public String user(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id, Model model) {
        User user = accounts.get(id);
        model.addAttribute("user", user);
        model.addAttribute("meId", me.getId());
        if (user.isStudent()) {
            model.addAttribute("teachers", accounts.activeTeachers());
            model.addAttribute("parents", parents.parentsOf(id));
            model.addAttribute("parentInviteLink", TeacherStudentController.inviteLink(parents.inviteCodeFor(id)));
        } else if (user.isParent()) {
            model.addAttribute("children", parents.children(id));
        } else if (user.isTeacher()) {
            model.addAttribute("students", userService.studentsOf(id));
        }
        model.addAttribute("tab", user.isTeacher() ? "ogretmenler" : "ogrenciler");
        return "admin/user";
    }

    @PostMapping("/kullanici/{id}/ogretmenler")
    public String assign(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                         @RequestParam(name = "teacherIds", required = false) List<Long> teacherIds,
                         RedirectAttributes redirect) {
        accounts.assignTeachers(me.getId(), id, teacherIds);
        redirect.addFlashAttribute("basari", "Öğretmenler güncellendi.");
        return "redirect:/yonetim/kullanici/" + id;
    }

    @PostMapping("/kullanici/{id}/sifre-sifirla")
    public String resetPassword(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                                RedirectAttributes redirect) {
        AccountService.Credentials credentials = accounts.resetPassword(me.getId(), id);
        showCredentials(redirect, credentials, "Yeni geçici şifre oluşturuldu. Eski şifre artık çalışmaz.");
        return "redirect:/yonetim/kullanici/" + id;
    }

    @PostMapping("/kullanici/{id}/dondur")
    public String disable(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                          @RequestParam(name = "disabled") boolean disabled, RedirectAttributes redirect) {
        User user = accounts.setDisabled(me.getId(), id, disabled);
        redirect.addFlashAttribute("basari", user.getFullName() + (disabled
                ? " hesabı donduruldu; giriş yapamaz." : " hesabı tekrar açıldı."));
        return "redirect:/yonetim/kullanici/" + id;
    }

    // ---------- Öğretmen üyelikleri ----------

    @GetMapping("/uyelikler")
    public String subscriptions(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("feeEnabled", subscriptions.isFeeEnabled());
        model.addAttribute("monthlyFee", subscriptions.monthlyFee());
        model.addAttribute("feeLabel", subscriptions.feeLabel());
        model.addAttribute("periodLabel", subscriptions.currentPeriodLabel());
        model.addAttribute("rows", subscriptions.overview(subscriptions.currentPeriod()));
        model.addAttribute("pendingReports", subscriptions.pendingReports());
        model.addAttribute("admin", accounts.get(me.getId()));
        model.addAttribute("tab", "uyelikler");
        return "admin/subscriptions";
    }

    @PostMapping("/uyelikler/ayarlar")
    public String subscriptionSettings(@RequestParam(name = "enabled", defaultValue = "false") boolean enabled,
                                       @RequestParam(name = "fee", required = false) BigDecimal fee,
                                       RedirectAttributes redirect) {
        subscriptions.updateSettings(enabled, fee);
        redirect.addFlashAttribute("basari", enabled
                ? "Öğretmenlerden aylık " + subscriptions.feeLabel() + " ücret alınıyor."
                : "Ücret alma kapalı. Öğretmenler ücretsiz kullanıyor.");
        return "redirect:/yonetim/uyelikler";
    }

    @PostMapping("/uyelikler/{id}/onayla")
    public String confirmSubscription(@PathVariable("id") Long id, RedirectAttributes redirect) {
        TeacherSubscriptionPayment payment = subscriptions.confirm(id);
        redirect.addFlashAttribute("basari", payment.getTeacher().getFullName() + " · " + payment.getPeriodLabel()
                + " ödemesi onaylandı.");
        return "redirect:/yonetim/uyelikler";
    }

    @PostMapping("/uyelikler/{id}/reddet")
    public String rejectSubscription(@PathVariable("id") Long id,
                                     @RequestParam(name = "reason", required = false) String reason,
                                     RedirectAttributes redirect) {
        TeacherSubscriptionPayment payment = subscriptions.reject(id, reason);
        redirect.addFlashAttribute("basari", payment.getTeacher().getFullName() + " · " + payment.getPeriodLabel()
                + " bildirimi reddedildi.");
        return "redirect:/yonetim/uyelikler";
    }

    /** Geçici şifre sadece bu yönlendirmede bir kez gösterilir. */
    private static void showCredentials(RedirectAttributes redirect, AccountService.Credentials credentials,
                                        String message) {
        String address = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
        redirect.addFlashAttribute("basari", message);
        redirect.addFlashAttribute("credentialsLogin", credentials.login());
        redirect.addFlashAttribute("credentialsPassword", credentials.temporaryPassword());
        redirect.addFlashAttribute("credentialsText", "FurkanileMatematik\nAdres: " + address
                + "\nKullanıcı adı: " + credentials.login() + "\nGeçici şifre: " + credentials.temporaryPassword()
                + "\n(İlk girişte kendi şifreni belirleyeceksin.)");
    }
}
