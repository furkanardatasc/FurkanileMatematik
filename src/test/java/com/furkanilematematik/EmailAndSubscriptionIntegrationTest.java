package com.furkanilematematik;

import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.MailService;
import com.furkanilematematik.service.TeacherSubscriptionService;
import com.furkanilematematik.service.UserService;
import com.furkanilematematik.web.RegisterForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** E-posta ayarlanmamışken uygulama açılır, mevcut hesaplar doğrulanmış sayılır, üyelik ücreti kapalı başlar. */
@SpringBootTest(properties = "spring.mail.username=")
class EmailAndSubscriptionIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MailService mail;
    @Autowired
    private UserService userService;
    @Autowired
    private TeacherSubscriptionService subscriptions;
    @Autowired
    private UserRepository users;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void mailIsDisabledWhenUsernameIsEmpty() {
        assertThat(mail.isEnabled()).isFalse();
        assertThat(mail.send("biri@example.test", "Deneme", "Deneme")).isFalse();
    }

    @Test
    void usersFromBeforeTheMigrationAreVerified() {
        Long unverifiedOldUsers = jdbc.queryForObject("""
                select count(*) from users u
                where u.email_verified_at is null
                  and u.created_at < (select installed_on from flyway_schema_history where version = '11')""", Long.class);
        assertThat(unverifiedOldUsers).isZero();
    }

    @Test
    void subscriptionSettingsExist() {
        Long count = jdbc.queryForObject("select count(*) from app_settings where name in "
                + "('teacher_fee_enabled', 'teacher_monthly_fee')", Long.class);
        assertThat(count).isEqualTo(2);
        assertThat(subscriptions.monthlyFee()).isNotNull();
    }

    @Test
    @Transactional
    void registrationWithMailDisabledIsVerifiedImmediately() {
        RegisterForm form = new RegisterForm();
        form.setFullName("Deneme Öğrenci");
        form.setEmail("dogrulama-testi@example.test");
        form.setPassword("deneme-sifre-1");
        form.setRole(Role.STUDENT);
        form.setGradeLevel(9);
        form.setPrivacyAccepted(true);

        User user = userService.register(form);

        assertThat(user.getEmailVerifiedAt()).isNotNull();
        assertThat(user.isEmailVerificationPending()).isFalse();
        // @Transactional: test bitince kayıt geri alınır
    }

    @Test
    @Transactional
    void teacherSubscriptionPageShowsFreeThenPaymentOptions() throws Exception {
        User teacher = newUser(Role.TEACHER, false);

        String free = page("/ogretmen/uyelik", teacher);
        assertThat(free).contains("Şu an ücretsiz kullanıyorsun.").doesNotContain("Kartla öde");

        subscriptions.updateSettings(true, new BigDecimal("250"));
        String paid = page("/ogretmen/uyelik", teacher);
        assertThat(paid).contains("250 ₺", "Ödemedi", "Havale/EFT ile öde", "Kartla ödeme yakında açılacak");
        // Kart bölümü hiçbir bilgi göndermez: adlandırılmış alan ve form yok
        String cardPart = paid.substring(paid.indexOf("card-soon"), paid.indexOf("</fieldset>"));
        assertThat(cardPart).doesNotContain("name=").doesNotContain("<form");
        // @Transactional: ayar değişikliği test bitince geri alınır
    }

    @Test
    @Transactional
    void adminSeesSubscriptionsPage() throws Exception {
        User admin = newUser(Role.TEACHER, true);
        newUser(Role.TEACHER, false);
        String html = page("/yonetim/uyelikler", admin);
        assertThat(html).contains("Öğretmenlerden ücret al", "Öğretmen üyelikleri");
        // Yönetici kendi üyelik sayfasına değil yönetime gider
        mvc.perform(get("/ogretmen/uyelik").with(user(new AppUserDetails(admin))))
                .andExpect(status().is3xxRedirection());
    }

    private String page(String url, User viewer) throws Exception {
        return mvc.perform(get(url).with(user(new AppUserDetails(viewer)))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private User newUser(Role role, boolean admin) {
        User user = new User();
        user.setFullName("Deneme Öğretmen");
        user.setEmail("uyelik-" + System.nanoTime() + "@example.test");
        user.setPasswordHash("x");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setAdmin(admin);
        user.setEmailVerifiedAt(Instant.now());
        return users.save(user);
    }

    @Test
    void loginPageLinksToForgotPassword() throws Exception {
        String html = mvc.perform(get("/giris")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("/sifremi-unuttum").contains("Şifremi unuttum");
    }

    @Test
    void forgotPasswordAsksToWriteTheTeacherWhenMailIsOff() throws Exception {
        String html = mvc.perform(get("/sifremi-unuttum")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("öğretmenine yaz").doesNotContain("name=\"email\"");
        // Kod sayfası e-posta kapalıyken açılmaz
        mvc.perform(get("/sifremi-unuttum/kod")).andExpect(status().is3xxRedirection());
    }
}
