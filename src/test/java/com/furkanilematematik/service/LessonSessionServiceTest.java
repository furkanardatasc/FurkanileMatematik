package com.furkanilematematik.service;

import com.furkanilematematik.domain.LessonChange;
import com.furkanilematematik.domain.LessonFee;
import com.furkanilematematik.domain.LessonSession;
import com.furkanilematematik.domain.Money;
import com.furkanilematematik.domain.Payment;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.domain.WeeklyLessonStatus;
import com.furkanilematematik.repository.LessonChangeRepository;
import com.furkanilematematik.repository.LessonFeeRepository;
import com.furkanilematematik.repository.LessonSessionRepository;
import com.furkanilematematik.repository.PaymentRepository;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.repository.WeeklyLessonRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LessonSessionServiceTest {

    private final LessonChangeRepository changes = mock(LessonChangeRepository.class);
    private final LessonSessionRepository sessions = mock(LessonSessionRepository.class);
    private final LessonFeeRepository fees = mock(LessonFeeRepository.class);
    private final LessonSessionService service = new LessonSessionService(mock(WeeklyLessonRepository.class), changes,
            sessions, fees, mock(PaymentRepository.class), mock(UserRepository.class), mock(NotificationService.class));

    private final LocalDate today = LocalDate.now(TimeLabels.ZONE);
    private WeeklyLesson lesson;

    @BeforeEach
    void setUp() {
        User teacher = user(1L);
        User student = user(2L);
        // Dün ile aynı gün, 17:00-18:00; 22 gün önce başladı → son 4 hafta: -22, -15, -8, -1. günler
        lesson = new WeeklyLesson(teacher, student, today.minusDays(1).getDayOfWeek().getValue(),
                LocalTime.of(17, 0), LocalTime.of(18, 0), WeeklyLessonStatus.ACTIVE, null);
        ReflectionTestUtils.setField(lesson, "id", 10L);
        ReflectionTestUtils.setField(lesson, "activeFrom", startOf(today.minusDays(22)));

        when(sessions.findLessonDates(10L)).thenReturn(List.of());
        when(changes.findByWeeklyLessonIdInAndLessonDateBetween(any(), any(), any())).thenReturn(List.of());
        when(fees.findById(any())).thenReturn(Optional.of(new LessonFee(1L, 2L, new BigDecimal("750.00"))));
    }

    @Test
    void everyPastWeekBecomesALessonWithTheCurrentFee() {
        List<LessonSession> saved = sync();

        assertThat(saved).extracting(LessonSession::getLessonDate)
                .containsExactly(today.minusDays(22), today.minusDays(15), today.minusDays(8), today.minusDays(1));
        assertThat(saved).allSatisfy(s -> {
            assertThat(s.getFee()).isEqualByComparingTo("750");
            assertThat(s.isDone()).isTrue();
        });
    }

    @Test
    void cancelledWeekIsSkippedAndMovedWeekUsesNewTime() {
        Instant movedStart = today.minusDays(7).atTime(10, 0).atZone(TimeLabels.ZONE).toInstant();
        when(changes.findByWeeklyLessonIdInAndLessonDateBetween(any(), any(), any())).thenReturn(List.of(
                LessonChange.cancelled(lesson, today.minusDays(15)),
                LessonChange.moved(lesson, today.minusDays(8), movedStart, movedStart.plusSeconds(3600))));

        List<LessonSession> saved = sync();

        assertThat(saved).extracting(LessonSession::getLessonDate)
                .containsExactly(today.minusDays(22), today.minusDays(8), today.minusDays(1));
        assertThat(saved.get(1).getStartsAt()).isEqualTo(movedStart);
    }

    @Test
    void alreadyRecordedLessonsAreNotDuplicated() {
        when(sessions.findLessonDates(10L)).thenReturn(List.of(today.minusDays(22), today.minusDays(15)));

        assertThat(sync()).extracting(LessonSession::getLessonDate)
                .containsExactly(today.minusDays(8), today.minusDays(1));
    }

    @Test
    void weekBeforeLessonStartedIsNotCounted() {
        // Ders o gün 18:30'da onaylandı: aynı günün 17:00 dersi sayılmaz
        ReflectionTestUtils.setField(lesson, "activeFrom",
                today.minusDays(22).atTime(18, 30).atZone(TimeLabels.ZONE).toInstant());

        assertThat(sync()).extracting(LessonSession::getLessonDate).doesNotContain(today.minusDays(22));
    }

    @Test
    void lessonWithoutStartDateIsIgnored() {
        ReflectionTestUtils.setField(lesson, "activeFrom", null);

        service.sync(List.of(lesson));

        verify(sessions, never()).save(any());
    }

    @Test
    void balanceCountsOnlyAttendedPricedLessonsMinusPayments() {
        User teacher = user(1L);
        User student = user(2L);
        LessonSession attended1 = session(new BigDecimal("750"));
        LessonSession attended2 = session(new BigDecimal("750"));
        LessonSession absent = session(new BigDecimal("750"));
        absent.setStatus(LessonSession.Status.ABSENT);
        LessonSession unpriced = session(null);
        Payment payment = new Payment(teacher, student, new BigDecimal("1000"), today, null);

        LessonAccount account = new LessonAccount(teacher, student, new BigDecimal("750"),
                List.of(attended1, attended2, absent, unpriced), List.of(payment));

        assertThat(account.getCharged()).isEqualByComparingTo("1500");
        assertThat(account.getBalance()).isEqualByComparingTo("500");
        assertThat(account.isInDebt()).isTrue();
        assertThat(account.getDoneCount()).isEqualTo(3);
        assertThat(account.getAbsentCount()).isEqualTo(1);
        assertThat(account.getUnpricedCount()).isEqualTo(1);
        assertThat(account.getBalanceLabel()).isEqualTo("500 ₺");
    }

    @Test
    void moneyIsFormattedTheTurkishWay() {
        assertThat(Money.format(new BigDecimal("1500"))).isEqualTo("1.500 ₺");
        assertThat(Money.format(new BigDecimal("1250.5"))).isEqualTo("1.250,50 ₺");
        assertThat(Money.format(null)).isEqualTo("—");
    }

    private List<LessonSession> sync() {
        service.sync(List.of(lesson));
        ArgumentCaptor<LessonSession> captor = ArgumentCaptor.forClass(LessonSession.class);
        verify(sessions, atLeast(0)).save(captor.capture());
        return captor.getAllValues();
    }

    private LessonSession session(BigDecimal fee) {
        return new LessonSession(lesson, today.minusDays(1), Instant.now().minusSeconds(7200),
                Instant.now().minusSeconds(3600), fee);
    }

    private static Instant startOf(LocalDate date) {
        return date.atStartOfDay(TimeLabels.ZONE).toInstant();
    }

    private static User user(Long id) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName("Kullanıcı " + id);
        return user;
    }
}
