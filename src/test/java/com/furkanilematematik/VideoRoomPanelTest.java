package com.furkanilematematik;

import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.domain.VideoLesson;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.VideoLessonService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Görüntü açıkken öğretmenin ses paneli: tek öğrencide eskisi gibi tek düğme, grupta herkes için düğmeler. */
@SpringBootTest(properties = {"app.video.domain=meet.example.test", "app.video.jaas.app-id=",
        "app.video.jaas.key-id=", "app.video.jaas.private-key=", "app.video.jwt-secret="})
@Transactional
class VideoRoomPanelTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private VideoLessonService lessons;
    @Autowired
    private UserRepository users;

    private MockMvc mvc;
    private User teacher;
    private User ali;
    private User ayse;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        teacher = newUser(Role.TEACHER, "Panel Öğretmen", null);
        ali = newUser(Role.STUDENT, "Ali Panel", teacher);
        ayse = newUser(Role.STUDENT, "Ayşe Panel", teacher);
    }

    @Test
    void singleStudentPanelIsUnchanged() throws Exception {
        VideoLesson lesson = lessons.start(teacher.getId(), ali.getId());
        String html = page("/goruntulu/" + lesson.getCode(), teacher);
        assertThat(html).contains("<button type=\"button\" class=\"btn\" id=\"student-voice\">🔇 Öğrenciyi sessize al</button>",
                "Öğrencinin mikrofonu hep açık", "id=\"hand-list\"", "id=\"voice-all\" hidden");
        // Öğrencinin ekranında öğretmen paneli yok, el kaldırma var
        assertThat(page("/goruntulu/" + lesson.getCode(), ali)).contains("id=\"vc-hand\"")
                .doesNotContain("id=\"student-voice\"").doesNotContain("id=\"vc-mic\"");
    }

    @Test
    void teacherAndStudentCanTestMicrophone() throws Exception {
        for (User viewer : List.of(teacher, ali)) {
            assertThat(page("/goruntulu", viewer)).contains("/goruntulu/mikrofon");
            assertThat(page("/goruntulu/mikrofon", viewer)).contains("id=\"mic-start\"", "/js/mic.js");
        }
    }

    @Test
    void groupPanelHasButtonsForEveryone() throws Exception {
        VideoLesson lesson = lessons.start(teacher.getId(), List.of(ali.getId(), ayse.getId()));
        String html = page("/goruntulu/" + lesson.getCode(), teacher);
        assertThat(html).contains("id=\"student-voice\" hidden", "Herkesi sessize al", "Herkesin sesini aç",
                "Öğrencilerin mikrofonu hep açık");
    }

    private String page(String url, User viewer) throws Exception {
        return mvc.perform(get(url).with(user(new AppUserDetails(viewer)))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private User newUser(Role role, String name, User teacherOf) {
        User user = new User();
        user.setFullName(name);
        user.setEmail("panel-" + System.nanoTime() + "@example.test");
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
