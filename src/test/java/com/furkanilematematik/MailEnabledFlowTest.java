package com.furkanilematematik;

import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.MailService;
import com.furkanilematematik.service.UserService;
import com.furkanilematematik.web.RegisterForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * E-posta açıkken (gönderici sahte, gerçekte e-posta gitmez): yeni kayıt doğrulama sayfasına yönlendirilir,
 * "Şifremi unuttum" her e-posta için aynı cevabı verir. Her test sonunda veritabanı değişiklikleri geri alınır.
 */
@SpringBootTest
@Transactional
class MailEnabledFlowTest {

    @MockitoBean
    private MailService mail;

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserService userService;
    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(mail.isEnabled()).thenReturn(true);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void newAccountMustVerifyBeforeUsingTheSite() throws Exception {
        User user = register("yeni-kayit@example.test");
        assertThat(user.isEmailVerificationPending()).isTrue();
        Long codes = jdbc.queryForObject("select count(*) from email_codes where user_id = ? and purpose = 'VERIFY_EMAIL'",
                Long.class, user.getId());
        assertThat(codes).isEqualTo(1);

        AppUserDetails principal = new AppUserDetails(user);
        mvc.perform(get("/ogrenci").with(user(principal)))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/dogrula"));

        String html = mvc.perform(get("/dogrula").with(user(principal))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("E-postanı doğrula", "yeni-kayit@example.test", "Kodu tekrar gönder");

        // Yanlış kod: sayfaya hata mesajıyla dönülür
        mvc.perform(post("/dogrula").param("code", "abc").with(user(principal)).with(csrf()))
                .andExpect(redirectedUrl("/dogrula"))
                .andExpect(flash().attributeExists("hata"));
        // Hemen tekrar kod istemek: 60 saniye beklenmeli
        mvc.perform(post("/dogrula/tekrar-gonder").with(user(principal)).with(csrf()))
                .andExpect(redirectedUrl("/dogrula"))
                .andExpect(flash().attributeExists("hata"));
    }

    @Test
    void forgotPasswordGivesTheSameAnswerForUnknownEmails() throws Exception {
        String form = mvc.perform(get("/sifremi-unuttum")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(form).contains("name=\"email\"", "Kod gönder");

        register("unutkan@example.test");
        for (String email : new String[]{"unutkan@example.test", "hic-yok@example.test"}) {
            mvc.perform(post("/sifremi-unuttum").param("email", email).with(csrf()))
                    .andExpect(redirectedUrl("/sifremi-unuttum/kod"))
                    .andExpect(flash().attribute("basari",
                            "Bu e-postayla bir hesap varsa 6 haneli bir kod gönderdik. "
                                    + "Gelen kutunu (ve gereksiz klasörünü) kontrol et."));
        }
        Long resetCodes = jdbc.queryForObject("select count(*) from email_codes c join users u on u.id = c.user_id "
                + "where u.email = 'unutkan@example.test' and c.purpose = 'RESET_PASSWORD'", Long.class);
        assertThat(resetCodes).isEqualTo(1);

        String codePage = mvc.perform(get("/sifremi-unuttum/kod")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(codePage).contains("Yeni şifre belirle");

        String wrong = mvc.perform(post("/sifremi-unuttum/kod").with(csrf())
                        .param("email", "hic-yok@example.test").param("code", "123456")
                        .param("password", "yeni-sifre-1").param("repeat", "yeni-sifre-1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(wrong).contains("Kod yanlış ya da süresi dolmuş");
    }

    private User register(String email) {
        RegisterForm form = new RegisterForm();
        form.setFullName("Deneme Öğrenci");
        form.setEmail(email);
        form.setPassword("deneme-sifre-1");
        form.setRole(Role.STUDENT);
        form.setGradeLevel(9);
        form.setPrivacyAccepted(true);
        return userService.register(form);
    }
}
