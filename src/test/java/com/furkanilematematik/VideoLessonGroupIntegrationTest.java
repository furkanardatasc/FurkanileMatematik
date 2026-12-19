package com.furkanilematematik;

import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.domain.VideoLesson;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.VideoLessonService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Grup canlı dersi: sadece seçilen öğrenciler girer, ders sürerken öğrenci eklenir, tek öğrencili ders aynı kalır. */
@SpringBootTest
@Transactional
class VideoLessonGroupIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private VideoLessonService lessons;
    @Autowired
    private UserRepository users;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private MockMvc mvc;
    private User teacher;
    private User ali;
    private User ayse;
    private User can;
    private User otherTeachersStudent;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        teacher = newUser(Role.TEACHER, "Grup Öğretmen", null);
        ali = newUser(Role.STUDENT, "Ali Grup", teacher);
        ayse = newUser(Role.STUDENT, "Ayşe Grup", teacher);
        can = newUser(Role.STUDENT, "Can Grup", teacher);
        otherTeachersStudent = newUser(Role.STUDENT, "Başka Öğrenci", newUser(Role.TEACHER, "Başka Öğretmen", null));
    }

    @Test
    void onlySelectedStudentsCanJoin() {
        VideoLesson lesson = lessons.start(teacher.getId(), List.of(ali.getId(), ayse.getId()));

        assertThat(lesson.isGroup()).isTrue();
        assertThat(lessons.join(ali.getId(), lesson.getCode())).isSameAs(lesson);
        assertThat(lessons.join(ayse.getId(), lesson.getCode())).isSameAs(lesson);
        assertThat(lessons.join(teacher.getId(), lesson.getCode())).isSameAs(lesson);
        // Kodu bilmek yetmez: seçilmeyen öğrenci (aynı öğretmenin öğrencisi bile olsa) giremez
        assertThatThrownBy(() -> lessons.join(can.getId(), lesson.getCode())).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> lessons.join(otherTeachersStudent.getId(), lesson.getCode()))
                .isInstanceOf(BusinessException.class);

        // Her seçilen öğrenciye bildirim gider ve ders kendi sayfasında görünür
        assertThat(videoNotifications(ali)).isEqualTo(1);
        assertThat(videoNotifications(ayse)).isEqualTo(1);
        assertThat(videoNotifications(can)).isZero();
        assertThat(lessons.activeFor(ayse.getId())).containsExactly(lesson);
        assertThat(lessons.activeFor(can.getId())).isEmpty();
    }

    @Test
    void cannotStartWithSomeoneElsesStudentOrNobody() {
        assertThatThrownBy(() -> lessons.start(teacher.getId(), List.of(ali.getId(), otherTeachersStudent.getId())))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> lessons.start(teacher.getId(), List.of())).isInstanceOf(BusinessException.class);
    }

    @Test
    void studentCanBeAddedMidLesson() throws Exception {
        VideoLesson lesson = lessons.start(teacher.getId(), ali.getId());
        assertThat(lesson.isGroup()).isFalse();
        assertThatThrownBy(() -> lessons.join(can.getId(), lesson.getCode())).isInstanceOf(BusinessException.class);

        // Tahta önceden açılmış olsun (bellekte Can yok); eklenince Can tahtaya da girebilmeli
        mvc.perform(get("/goruntulu/" + lesson.getCode() + "/tahta/durum").with(as(ali))).andExpect(status().isOk());
        mvc.perform(get("/goruntulu/" + lesson.getCode() + "/tahta/durum").with(as(can)))
                .andExpect(status().is4xxClientError());
        // Öğrenci başkasını ekleyemez
        mvc.perform(post("/goruntulu/" + lesson.getCode() + "/tahta/ogrenci-ekle").with(as(ali)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"studentId\":" + can.getId() + "}"))
                .andExpect(status().isBadRequest());
        // Başka öğretmenin öğrencisi eklenemez
        mvc.perform(post("/goruntulu/" + lesson.getCode() + "/tahta/ogrenci-ekle").with(as(teacher)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentId\":" + otherTeachersStudent.getId() + "}"))
                .andExpect(status().isNotFound());

        mvc.perform(post("/goruntulu/" + lesson.getCode() + "/tahta/ogrenci-ekle").with(as(teacher)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"studentId\":" + can.getId() + "}"))
                .andExpect(status().isOk());

        assertThat(lessons.join(can.getId(), lesson.getCode()).isGroup()).isTrue();
        assertThat(videoNotifications(can)).isEqualTo(1);
        String state = mvc.perform(get("/goruntulu/" + lesson.getCode() + "/tahta/durum").with(as(can)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(state).contains("Can Grup", "Ali Grup");
        assertThat(jdbc.queryForObject("select count(*) from video_lesson_students where lesson_id = ?",
                Long.class, lesson.getId())).isEqualTo(2);
    }

    @Test
    void startingAgainReusesTheOpenLessonAndAddsNewStudents() {
        VideoLesson first = lessons.start(teacher.getId(), ali.getId());
        VideoLesson again = lessons.start(teacher.getId(), List.of(ali.getId(), ayse.getId()));
        assertThat(again.getId()).isEqualTo(first.getId());
        assertThat(again.getStudents()).extracting(User::getId).containsExactlyInAnyOrder(ali.getId(), ayse.getId());
    }

    @Test
    void groupStartFromCanlıDersPage() throws Exception {
        String index = page("/goruntulu", teacher);
        assertThat(index).contains("Ders başlat", "Ali Grup", "Ayşe Grup", "name=\"studentIds\"");

        mvc.perform(post("/ogretmen/goruntulu").with(as(teacher)).with(csrf())
                        .param("studentIds", ali.getId().toString(), ayse.getId().toString()))
                .andExpect(redirectedUrlPattern("/goruntulu/*"));
        VideoLesson lesson = lessons.activeFor(teacher.getId()).get(0);
        assertThat(lesson.getStudentNames()).isEqualTo("Ali Grup, Ayşe Grup");

        String room = page("/goruntulu/" + lesson.getCode(), teacher);
        assertThat(room).contains("Ali Grup, Ayşe Grup", "Öğrenciler de yazıp çizebilsin", "Derse öğrenci ekle",
                "Can Grup");
        String studentRoom = page("/goruntulu/" + lesson.getCode(), ayse);
        assertThat(studentRoom).contains("Grup Öğretmen").doesNotContain("Derse öğrenci ekle");

        // Grup dersi bitince öğretmen canlı ders sayfasına döner
        mvc.perform(post("/goruntulu/" + lesson.getCode() + "/bitir").with(as(teacher)).with(csrf()))
                .andExpect(redirectedUrl("/goruntulu"));
    }

    @Test
    void singleStudentLessonLooksLikeBefore() throws Exception {
        mvc.perform(post("/ogretmen/ogrenciler/" + ali.getId() + "/goruntulu").with(as(teacher)).with(csrf()))
                .andExpect(redirectedUrlPattern("/goruntulu/*"));
        VideoLesson lesson = lessons.activeFor(teacher.getId()).get(0);
        assertThat(lesson.isGroup()).isFalse();
        assertThat(lesson.getStudent().getId()).isEqualTo(ali.getId());

        String room = page("/goruntulu/" + lesson.getCode(), teacher);
        assertThat(room).contains("<strong id=\"live-title\">Ali Grup</strong>", "Öğrenci de yazıp çizebilsin",
                "öğrenci bu kodla tekrar giremez").doesNotContain("Öğrenciler de yazıp çizebilsin");
        assertThat(page("/ogretmen/ogrenciler/" + ali.getId(), teacher)).contains("Derse dön");

        mvc.perform(post("/goruntulu/" + lesson.getCode() + "/bitir").with(as(teacher)).with(csrf()))
                .andExpect(redirectedUrl("/ogretmen/ogrenciler/" + ali.getId()));
    }

    @Test
    void everyLessonHasItsStudentsInTheJoinTable() {
        lessons.start(teacher.getId(), ali.getId());
        entityManager.flush();
        // V13 eski dersleri taşıdı; yeni dersler de ilk öğrenciyi tabloya yazar
        Long missing = jdbc.queryForObject("""
                select count(*) from video_lessons v
                where not exists (select 1 from video_lesson_students s
                                  where s.lesson_id = v.id and s.student_id = v.student_id)""", Long.class);
        assertThat(missing).isZero();
        assertThat(jdbc.queryForObject("select success from flyway_schema_history where version = '13'",
                Boolean.class)).isTrue();
    }

    private long videoNotifications(User user) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'VIDEO_LESSON'",
                Long.class, user.getId());
    }

    private String page(String url, User viewer) throws Exception {
        return mvc.perform(get(url).with(as(viewer))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor as(User user) {
        return user(new AppUserDetails(user));
    }

    private User newUser(Role role, String name, User teacherOf) {
        User user = new User();
        user.setFullName(name);
        user.setEmail("grup-" + System.nanoTime() + "@example.test");
        user.setPasswordHash("x");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerifiedAt(Instant.now());
        if (role == Role.STUDENT) {
            user.setGradeLevel(8);
        }
        if (teacherOf != null) {
            user.getTeachers().add(teacherOf);
        }
        return users.saveAndFlush(user);
    }
}
