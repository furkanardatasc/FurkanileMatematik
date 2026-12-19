package com.furkanilematematik;

import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.QuestionRepository;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.FileStorageService;
import com.furkanilematematik.service.QuestionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Soru silme: kim silebilir, bağlı kayıtlar ve fotoğraflar gerçekten siliniyor mu.
 * İşlem gerçekten kaydedilir (dosyalar kayıttan sonra silinir); test sonunda oluşturulan her şey temizlenir.
 */
@SpringBootTest
class QuestionDeletionIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private QuestionService questionService;
    @Autowired
    private QuestionRepository questions;
    @Autowired
    private UserRepository users;
    @Autowired
    private FileStorageService storage;
    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;
    private final List<User> created = new ArrayList<>();
    private final List<String> files = new ArrayList<>();
    private User teacher;
    private User student;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        teacher = newUser(Role.TEACHER, false, null);
        student = newUser(Role.STUDENT, false, teacher);
    }

    @AfterEach
    void cleanUp() {
        for (User user : created) {
            jdbc.update("delete from questions where teacher_id = ? or student_id = ?", user.getId(), user.getId());
        }
        for (User user : created) {
            jdbc.update("delete from users where id = ?", user.getId());
        }
        files.forEach(storage::deleteQuietly);
    }

    @Test
    void whoCanDelete() {
        User otherTeacher = newUser(Role.TEACHER, false, null);
        User otherStudent = newUser(Role.STUDENT, false, otherTeacher);
        User admin = newUser(Role.TEACHER, true, null);

        // Başka öğretmen ve başka öğrenci: soru yokmuş gibi (404)
        Question q = newQuestion();
        assertThat(canDelete(q.getId(), otherTeacher)).isFalse();
        assertThatThrownBy(() -> questionService.delete(q.getId(), otherTeacher.getId()))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> questionService.delete(q.getId(), otherStudent.getId()))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(questions.existsById(q.getId())).isTrue();

        // Öğrenci: öğretmen cevap yazmadan silebilir (öğrencinin kendi mesajı engel değil)
        questionService.reply(q.getId(), student.getId(), "Bunu anlamadım", null);
        assertThat(canDelete(q.getId(), student)).isTrue();
        assertThat(questionService.delete(q.getId(), student.getId())).isTrue();
        assertThat(questions.existsById(q.getId())).isFalse();

        // Öğrenci: öğretmen cevap yazdıktan sonra silemez
        Question answered = newQuestion();
        questionService.reply(answered.getId(), teacher.getId(), "Çözüm burada", null);
        assertThat(canDelete(answered.getId(), student)).isFalse();
        assertThatThrownBy(() -> questionService.delete(answered.getId(), student.getId()))
                .isInstanceOf(BusinessException.class);
        assertThat(questions.existsById(answered.getId())).isTrue();

        // Sorunun öğretmeni cevaplı soruyu da silebilir
        assertThat(canDelete(answered.getId(), teacher)).isTrue();
        assertThat(questionService.delete(answered.getId(), teacher.getId())).isFalse();
        assertThat(questions.existsById(answered.getId())).isFalse();

        // Yönetici her soruyu silebilir
        Question forAdmin = newQuestion();
        assertThat(canDelete(forAdmin.getId(), admin)).isTrue();
        assertThat(questionService.delete(forAdmin.getId(), admin.getId())).isFalse();
        assertThat(questions.existsById(forAdmin.getId())).isFalse();
    }

    @Test
    void deletesEverythingThatDependsOnTheQuestionAndItsPhotos() {
        Question q = newQuestion();
        Question kept = newQuestion();
        questionService.reply(q.getId(), teacher.getId(), "Çözüm", photo());
        String replyPhoto = jdbc.queryForObject("select image_path from question_replies where question_id = ? "
                + "and image_path is not null", String.class, q.getId());
        files.add(replyPhoto);
        jdbc.update("update questions set ai_status = 'DONE', ai_transcription = 'x + 1 = 2', ai_solution = 'x = 1' "
                + "where id = ?", q.getId());

        // Benzer soru ve tekrar kartı
        Long generated = jdbc.queryForObject("insert into generated_questions (source_question_id, body, answer, status) "
                + "values (?, 'Benzer', '3', 'APPROVED') returning id", Long.class, q.getId());
        Long generatedCard = jdbc.queryForObject("insert into review_items (student_id, generated_question_id) "
                + "values (?, ?) returning id", Long.class, student.getId(), generated);
        Long card = reviewCard(q);
        Long keptCard = reviewCard(kept);

        // Test 1: silinen soru + benzeri + kalan soru. Test 2: sadece silinen soru
        Long mixedTest = newTest(q.getId(), card, generatedCard, keptCard);
        Long onlyDeleted = newTest(null, card);

        // Bildirimler: soruya gidenler silinir, başka sayfaya giden kalır
        Long otherNotification = jdbc.queryForObject("insert into notifications (user_id, type, title, link) "
                + "values (?, 'NEW_QUESTION', 'Başka', ?) returning id", Long.class, teacher.getId(),
                "/sorular/" + q.getId() + "0");
        assertThat(notificationsFor(q)).isPositive();
        assertThat(Files.exists(storage.resolve(q.getImagePath()))).isTrue();
        assertThat(Files.exists(storage.resolve(replyPhoto))).isTrue();

        questionService.delete(q.getId(), teacher.getId());

        assertThat(questions.existsById(q.getId())).isFalse();
        assertThat(count("select count(*) from question_replies where question_id = ?", q.getId())).isZero();
        assertThat(count("select count(*) from generated_questions where source_question_id = ?", q.getId())).isZero();
        assertThat(count("select count(*) from review_items where id in (?, ?)", card, generatedCard)).isZero();
        assertThat(notificationsFor(q)).isZero();
        assertThat(count("select count(*) from notifications where id = ?", otherNotification)).isEqualTo(1);

        // Karışık test kalır: tek soru, 1. sırada; sadece silinen sorudan oluşan test silinir
        assertThat(count("select count(*) from practice_tests where id = ?", onlyDeleted)).isZero();
        assertThat(jdbc.queryForObject("select total_count from practice_tests where id = ?", Integer.class, mixedTest))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select source_question_id from practice_tests where id = ?", Long.class,
                mixedTest)).isNull();
        assertThat(jdbc.queryForList("select position from practice_test_items where test_id = ?", Integer.class,
                mixedTest)).containsExactly(1);

        // Fotoğraflar diskten silindi, diğer soru yerinde
        assertThat(Files.exists(storage.resolve(q.getImagePath()))).isFalse();
        assertThat(Files.exists(storage.resolve(replyPhoto))).isFalse();
        assertThat(questions.existsById(kept.getId())).isTrue();
        assertThat(Files.exists(storage.resolve(kept.getImagePath()))).isTrue();
    }

    @Test
    void deleteButtonAndRedirects() throws Exception {
        Question q = newQuestion();
        assertThat(page("/sorular/" + q.getId(), student)).contains("Soruyu sil",
                "Bu soru ve fotoğrafları kalıcı olarak silinecek. Emin misin?");
        assertThat(page("/sorular/" + q.getId(), teacher)).contains("Soruyu sil");

        mvc.perform(post("/sorular/" + q.getId() + "/sil").with(user(new AppUserDetails(student))))
                .andExpect(status().isForbidden()); // CSRF olmadan olmaz
        mvc.perform(post("/sorular/" + q.getId() + "/sil").with(user(new AppUserDetails(student))).with(csrf()))
                .andExpect(redirectedUrl("/ogrenci")).andExpect(flash().attribute("basari", "Soru silindi."));
        assertThat(questions.existsById(q.getId())).isFalse();

        Question answered = newQuestion();
        questionService.reply(answered.getId(), teacher.getId(), "Çözüm", null);
        assertThat(page("/sorular/" + answered.getId(), student)).doesNotContain("Soruyu sil");
        mvc.perform(post("/sorular/" + answered.getId() + "/sil").with(user(new AppUserDetails(teacher))).with(csrf()))
                .andExpect(redirectedUrl("/ogretmen")).andExpect(flash().attribute("basari", "Soru silindi."));
        assertThat(questions.existsById(answered.getId())).isFalse();
    }

    // ---------- Yardımcılar ----------

    private boolean canDelete(Long questionId, User user) {
        return questionService.canDelete(questions.findById(questionId).orElseThrow(), user.getId());
    }

    private Question newQuestion() {
        Question question = questionService.create(student.getId(), teacher.getId(), null, "Deneme sorusu", photo());
        files.add(question.getImagePath());
        return question;
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("image", "soru.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G'});
    }

    private Long reviewCard(Question question) {
        return jdbc.queryForObject("select id from review_items where question_id = ?", Long.class, question.getId());
    }

    private Long newTest(Long sourceQuestionId, Long... cards) {
        Long testId = jdbc.queryForObject("insert into practice_tests (student_id, title, status, total_count, "
                        + "source_question_id) values (?, 'Deneme testi', 'IN_PROGRESS', ?, ?) returning id", Long.class,
                student.getId(), cards.length, sourceQuestionId);
        for (int i = 0; i < cards.length; i++) {
            jdbc.update("insert into practice_test_items (test_id, position, review_item_id) values (?, ?, ?)",
                    testId, i + 1, cards[i]);
        }
        return testId;
    }

    private long notificationsFor(Question question) {
        return count("select count(*) from notifications where link = ? or link like ?",
                "/sorular/" + question.getId(), "/sorular/" + question.getId() + "#%");
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private String page(String url, User viewer) throws Exception {
        return mvc.perform(get(url).with(user(new AppUserDetails(viewer)))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private User newUser(Role role, boolean admin, User teacherOf) {
        User user = new User();
        user.setFullName(role == Role.STUDENT ? "Silme Öğrenci" : "Silme Öğretmen");
        user.setEmail("silme-" + System.nanoTime() + "@example.test");
        user.setPasswordHash("x");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setAdmin(admin);
        user.setEmailVerifiedAt(Instant.now());
        if (role == Role.STUDENT) {
            user.setGradeLevel(8);
        }
        if (teacherOf != null) {
            user.getTeachers().add(teacherOf);
        }
        User saved = users.save(user);
        created.add(saved);
        return saved;
    }
}
