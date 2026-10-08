package com.furkanilematematik.service;

import com.furkanilematematik.domain.AvailabilityRule;
import com.furkanilematematik.domain.LessonChange;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.domain.WeeklyLessonStatus;
import com.furkanilematematik.repository.AvailabilityRuleRepository;
import com.furkanilematematik.repository.LessonChangeRepository;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.repository.WeeklyLessonRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CalendarServiceTest {

    private static final int TUESDAY = 2;

    private final AvailabilityRuleRepository rules = mock(AvailabilityRuleRepository.class);
    private final WeeklyLessonRepository lessons = mock(WeeklyLessonRepository.class);
    private final LessonChangeRepository changes = mock(LessonChangeRepository.class);
    private final CalendarService calendar =
            new CalendarService(mock(UserRepository.class), rules, lessons, changes, mock(NotificationService.class));

    private User teacher;
    private User student;

    @BeforeEach
    void setUp() {
        teacher = user(1L, "Öğretmen");
        teacher.setGivesLessons(true);
        teacher.setLessonMinutes(60);
        student = user(2L, "Öğrenci");

        when(rules.findByTeacherIdOrderByDayOfWeekAscStartTimeAsc(1L)).thenReturn(List.of(
                new AvailabilityRule(teacher, TUESDAY, LocalTime.of(17, 0), LocalTime.of(20, 0))));
        when(lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(anyLong(), any())).thenReturn(List.of());
        when(changes.findByWeeklyLessonIdInAndLessonDateBetween(any(), any(), any())).thenReturn(List.of());
    }

    // ---------- Boş haftalık saatler ----------

    @Test
    void splitsAvailabilityIntoWeeklySlots() {
        assertThat(freeStartsOn(TUESDAY)).containsExactly("17:00", "18:00", "19:00");
    }

    @Test
    void lastSlotMustFitBeforeAvailabilityEnds() {
        teacher.setLessonMinutes(90);
        assertThat(freeStartsOn(TUESDAY)).containsExactly("17:00", "18:30");
    }

    @Test
    void weeklyLessonOfAnotherStudentHidesItsSlot() {
        when(lessons.findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(anyLong(), any())).thenReturn(List.of(
                lesson(TUESDAY, 18, WeeklyLessonStatus.ACTIVE)));
        assertThat(freeStartsOn(TUESDAY)).containsExactly("17:00", "19:00");
    }

    @Test
    void teacherWhoDoesNotGiveLessonsHasNoFreeSlots() {
        teacher.setGivesLessons(false);
        assertThat(calendar.freeWeeklySlots(teacher)).isEmpty();
    }

    // ---------- Yaklaşan dersler ----------

    @Test
    void activeWeeklyLessonRepeatsEveryWeek() {
        WeeklyLesson lesson = lessonTomorrow();
        List<LessonOccurrence> upcoming = calendar.occurrences(List.of(lesson));

        assertThat(upcoming).hasSize(CalendarService.WEEKS_AHEAD);
        assertThat(upcoming).extracting(LessonOccurrence::getPlannedDate)
                .containsExactly(tomorrow(), tomorrow().plusWeeks(1), tomorrow().plusWeeks(2), tomorrow().plusWeeks(3));
        assertThat(upcoming).noneMatch(LessonOccurrence::isChanged);
    }

    @Test
    void cancellingOneWeekKeepsTheOthers() {
        WeeklyLesson lesson = lessonTomorrow();
        when(changes.findByWeeklyLessonIdInAndLessonDateBetween(any(), any(), any())).thenReturn(List.of(
                LessonChange.cancelled(lesson, tomorrow().plusWeeks(1))));

        List<LessonOccurrence> upcoming = calendar.occurrences(List.of(lesson));

        assertThat(upcoming).extracting(LessonOccurrence::isCancelled).containsExactly(false, true, false, false);
    }

    @Test
    void movedWeekUsesTheNewTime() {
        WeeklyLesson lesson = lessonTomorrow();
        Instant newStart = tomorrow().plusDays(1).atTime(10, 0).atZone(TimeLabels.ZONE).toInstant();
        when(changes.findByWeeklyLessonIdInAndLessonDateBetween(any(), any(), any())).thenReturn(List.of(
                LessonChange.moved(lesson, tomorrow(), newStart, newStart.plusSeconds(3600))));

        LessonOccurrence first = calendar.occurrences(List.of(lesson)).get(0);

        assertThat(first.isMoved()).isTrue();
        assertThat(first.getStart()).isEqualTo(newStart);
        assertThat(first.getTimeLabel()).isEqualTo("10:00–11:00");
    }

    // ---------- Yardımcılar ----------

    private List<String> freeStartsOn(int day) {
        return calendar.freeWeeklySlots(teacher).stream()
                .filter(d -> d.getDayOfWeek() == day)
                .flatMap(d -> d.getSlots().stream())
                .map(WeeklySlot::getStartLabel)
                .toList();
    }

    private static LocalDate tomorrow() {
        return LocalDate.now(TimeLabels.ZONE).plusDays(1);
    }

    private WeeklyLesson lessonTomorrow() {
        return lesson(tomorrow().getDayOfWeek().getValue(), 17, WeeklyLessonStatus.ACTIVE);
    }

    private WeeklyLesson lesson(int day, int hour, WeeklyLessonStatus status) {
        WeeklyLesson lesson = new WeeklyLesson(teacher, student, day, LocalTime.of(hour, 0), LocalTime.of(hour + 1, 0),
                status, null);
        ReflectionTestUtils.setField(lesson, "id", 10L + day * 100 + hour);
        return lesson;
    }

    private static User user(Long id, String name) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName(name);
        return user;
    }
}
