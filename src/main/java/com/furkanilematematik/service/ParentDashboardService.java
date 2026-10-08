package com.furkanilematematik.service;

import com.furkanilematematik.domain.LessonSession;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.ParentLink;
import com.furkanilematematik.domain.PracticeTest;
import com.furkanilematematik.domain.PracticeTestStatus;
import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.ReviewItem;
import com.furkanilematematik.repository.LessonSessionRepository;
import com.furkanilematematik.repository.ParentLinkRepository;
import com.furkanilematematik.repository.PracticeTestRepository;
import com.furkanilematematik.repository.QuestionRepository;
import com.furkanilematematik.repository.ReviewItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Veli panelindeki özetler ve Pazar akşamı haftalık özet bildirimi. */
@Service
public class ParentDashboardService {

    private static final Logger log = LoggerFactory.getLogger(ParentDashboardService.class);
    private static final Duration QUESTION_WINDOW = Duration.ofDays(30);

    private final QuestionRepository questions;
    private final ReviewItemRepository reviewItems;
    private final PracticeTestRepository tests;
    private final LessonSessionRepository sessions;
    private final ParentLinkRepository parentLinks;
    private final LessonSessionService lessonSessions;
    private final NotificationService notifications;

    public ParentDashboardService(QuestionRepository questions, ReviewItemRepository reviewItems,
                                  PracticeTestRepository tests, LessonSessionRepository sessions,
                                  ParentLinkRepository parentLinks, LessonSessionService lessonSessions,
                                  NotificationService notifications) {
        this.questions = questions;
        this.reviewItems = reviewItems;
        this.tests = tests;
        this.sessions = sessions;
        this.parentLinks = parentLinks;
        this.lessonSessions = lessonSessions;
        this.notifications = notifications;
    }

    /** Son 30 günün soruları ve her biri üzerinde ne kadar çalışıldığı. */
    @Transactional(readOnly = true)
    public List<QuestionProgress> questionProgress(Long studentId) {
        return questions.findByStudentIdAndCreatedAtAfterOrderByCreatedAtDesc(studentId, Instant.now().minus(QUESTION_WINDOW))
                .stream()
                .map(question -> progressOf(studentId, question))
                .toList();
    }

    private QuestionProgress progressOf(Long studentId, Question question) {
        Optional<ReviewItem> original = reviewItems.findByStudentIdAndQuestionId(studentId, question.getId());
        List<ReviewItem> similar = reviewItems.findByStudentIdAndGeneratedQuestionSourceQuestionId(studentId, question.getId());
        PracticeTest questionTest = tests
                .findFirstBySourceQuestionIdAndStatusOrderByFinishedAtDesc(question.getId(), PracticeTestStatus.FINISHED)
                .orElse(null);
        return new QuestionProgress(question,
                original.map(ReviewItem::getAttempts).orElse(0),
                original.map(ReviewItem::getLastResult).orElse(null),
                questionTest,
                similar.size(),
                similar.stream().filter(item -> item.getAttempts() > 0).count());
    }

    /** Son 7 gün: sorulan soru, çözülen test ve ortalaması, yapılan ders. */
    @Transactional(readOnly = true)
    public WeekStats weekStats(Long studentId) {
        Instant weekAgo = Instant.now().minus(Duration.ofDays(7));
        List<PracticeTest> finished = tests.findByStudentIdAndStatusAndFinishedAtAfter(studentId, PracticeTestStatus.FINISHED, weekAgo);
        Integer average = finished.isEmpty() ? null
                : (int) Math.round(finished.stream().mapToInt(PracticeTest::getScorePercent).average().orElse(0));
        return new WeekStats(
                questions.countByStudentIdAndCreatedAtAfter(studentId, weekAgo),
                finished.size(),
                average,
                sessions.countByStudentIdAndStatusAndStartsAtAfter(studentId, LessonSession.Status.DONE, weekAgo));
    }

    /** Her Pazar 20:00'de velilere çocuklarının haftası. */
    @Scheduled(cron = "${app.weekly-summary.cron}", zone = "Europe/Istanbul")
    @Transactional
    public void sendWeeklySummaries() {
        lessonSessions.syncAll();
        int sent = 0;
        for (ParentLink link : parentLinks.findAllByOrderByIdAsc()) {
            Long studentId = link.getStudent().getId();
            WeekStats stats = weekStats(studentId);
            notifications.notify(link.getParent().getId(), NotificationType.WEEKLY_SUMMARY,
                    link.getStudent().getFullName() + " bu hafta",
                    stats.isEmpty() ? "Bu hafta uygulamada etkinlik olmadı." : stats.getSummary(),
                    "/veli/cocuk/" + studentId);
            sent++;
        }
        log.info("Haftalık veli özeti: {} veliye gönderildi", sent);
    }
}
