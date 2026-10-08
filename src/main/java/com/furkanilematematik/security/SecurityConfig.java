package com.furkanilematematik.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static final String DEV_REMEMBER_ME_KEY = "dev-only-change-me";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            AppUserDetailsService userDetailsService,
                                            @Value("${app.remember-me-key}") String rememberMeKey,
                                            Environment environment) throws Exception {
        // Sunucuda varsayılan anahtarla çalışmak "beni hatırla" çerezlerini taklit edilebilir yapar
        if (environment.matchesProfiles("prod") && (rememberMeKey.isBlank() || DEV_REMEMBER_ME_KEY.equals(rememberMeKey))) {
            throw new IllegalStateException("REMEMBER_ME_KEY ayarlanmamış. .env dosyasına uzun rastgele bir değer yaz.");
        }
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/giris", "/kayit", "/gizlilik", "/css/**", "/js/**", "/img/**",
                                "/manifest.webmanifest", "/sw.js", "/error").permitAll()
                        .requestMatchers("/yonetim/**").hasRole("ADMIN")
                        .requestMatchers("/ogretmen/**").hasRole("TEACHER")
                        .requestMatchers("/ogrenci/**").hasRole("STUDENT")
                        .requestMatchers("/veli/**").hasRole("PARENT")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/giris")
                        .loginProcessingUrl("/giris")
                        .defaultSuccessUrl("/", true)
                        .failureUrl("/giris?hata")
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
                        .tokenValiditySeconds(30 * 24 * 60 * 60));
        return http.build();
    }
}
