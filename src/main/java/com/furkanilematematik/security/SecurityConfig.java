package com.furkanilematematik.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.service.MailService;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static final String DEV_REMEMBER_ME_KEY = "dev-only-change-me";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            AppUserDetailsService userDetailsService, UserRepository users,
                                            MailService mail,
                                            @Value("${app.remember-me-key}") String rememberMeKey,
                                            Environment environment) throws Exception {
        // Sunucuda varsayılan anahtarla çalışmak "beni hatırla" çerezlerini taklit edilebilir yapar
        if (environment.matchesProfiles("prod") && (rememberMeKey.isBlank() || DEV_REMEMBER_ME_KEY.equals(rememberMeKey))) {
            throw new IllegalStateException("REMEMBER_ME_KEY ayarlanmamış. .env dosyasına uzun rastgele bir değer yaz.");
        }
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/giris", "/kayit", "/gizlilik", "/sifremi-unuttum", "/sifremi-unuttum/**",
                                "/css/**", "/js/**", "/img/**", "/manifest.webmanifest", "/sw.js", "/.well-known/**", "/error").permitAll()
                        .requestMatchers("/yonetim/**").hasRole("ADMIN")
                        .requestMatchers("/ogretmen/**").hasRole("TEACHER")
                        .requestMatchers("/ogrenci/**").hasRole("STUDENT")
                        .requestMatchers("/veli/**").hasRole("PARENT")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/giris")
                        .loginProcessingUrl("/giris")
                        .defaultSuccessUrl("/", true)
                        .failureHandler((request, response, e) -> response.sendRedirect(request.getContextPath()
                                + (e instanceof DisabledException ? "/giris?donduruldu" : "/giris?hata")))
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/cikis")
                        .logoutSuccessUrl("/giris?cikis")
                        .deleteCookies("JSESSIONID", "remember-me"))
                // Öğrenciler telefondan her seferinde giriş yapmak zorunda kalmasın
                .rememberMe(rememberMe -> rememberMe
                        .key(rememberMeKey)
                        .userDetailsService(userDetailsService)
                        .rememberMeParameter("beni-hatirla")
                        .tokenValiditySeconds(30 * 24 * 60 * 60))
                // Dondurulan hesabın oturumunu kapatır, geçici şifreli hesabı şifre belirlemeye,
                // e-postası doğrulanmamış hesabı doğrulama sayfasına yönlendirir
                .addFilterAfter(new AccountGuardFilter(users, mail), RememberMeAuthenticationFilter.class);
        return http.build();
    }
}
