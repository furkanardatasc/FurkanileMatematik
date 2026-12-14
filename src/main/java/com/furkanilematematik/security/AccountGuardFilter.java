package com.furkanilematematik.security;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.service.MailService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Her istekte hesabın güncel durumuna bakar:
 * <ul>
 *     <li>Yönetici hesabı dondurduysa ya da sildiyse açık oturum ("beni hatırla" dahil) hemen kapanır.</li>
 *     <li>Geçici şifreyle açılmış hesap, şifresini belirleyene kadar sadece kurulum sayfasını açabilir.</li>
 *     <li>E-postasını henüz doğrulamamış hesap (e-posta açıksa) sadece doğrulama sayfasını açabilir.</li>
 * </ul>
 */
public class AccountGuardFilter extends OncePerRequestFilter {

    static final String SETUP_PATH = "/hesap/kur";
    static final String VERIFY_PATH = "/dogrula";
    private static final List<String> ALWAYS_ALLOWED = List.of("/cikis", "/gizlilik", "/css/", "/js/",
            "/img/", "/manifest.webmanifest", "/sw.js", "/error");

    private final UserRepository users;
    private final MailService mail;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();
    private final CookieClearingLogoutHandler clearCookies = new CookieClearingLogoutHandler("JSESSIONID", "remember-me");

    public AccountGuardFilter(UserRepository users, MailService mail) {
        this.users = users;
        this.mail = mail;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserDetails principal) {
            Optional<User> user = users.findById(principal.getId());
            if (user.isEmpty() || user.get().isDisabled()) {
                logout.logout(request, response, auth);
                clearCookies.logout(request, response, auth);
                response.sendRedirect(request.getContextPath() + "/giris?donduruldu");
                return;
            }
            if (user.get().isMustChangePassword() && !isAllowed(request, SETUP_PATH)) {
                response.sendRedirect(request.getContextPath() + SETUP_PATH);
                return;
            }
            if (user.get().isEmailVerificationPending() && mail.isEnabled() && !isAllowed(request, VERIFY_PATH)) {
                response.sendRedirect(request.getContextPath() + VERIFY_PATH);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean isAllowed(HttpServletRequest request, String page) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.equals(page) || path.startsWith(page + "/")) {
            return true;
        }
        return ALWAYS_ALLOWED.stream().anyMatch(p -> p.endsWith("/") ? path.startsWith(p) : path.equals(p));
    }
}
