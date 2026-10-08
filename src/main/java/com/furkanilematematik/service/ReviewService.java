package com.furkanilematematik.service;

import com.furkanilematematik.ai.AiException;
import com.furkanilematematik.ai.GradeRequest;
import com.furkanilematematik.ai.GradeResult;
import com.furkanilematematik.ai.MathAssistant;
import com.furkanilematematik.domain.GeneratedQuestion;
import com.furkanilematematik.domain.GradeLevels;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.PracticeTest;
import com.furkanilematematik.domain.PracticeTestItem;
import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.ReviewItem;
import com.furkanilematematik.domain.StudyAdvice;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.Topic;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.PracticeTestRepository;
import com.furkanilematematik.repository.ReviewItemRepository;
import com.furkanilematematik.repository.StudyAdviceRepository;
import com.furkanilematematik.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Öğrencinin "Tekrar" bölümü: yapamadığı soruların konu konu analizi, tekrar testleri ve aralıklı tekrar.
 * Test sırasında doğru/yanlış gösterilmez; şıklı sorular test bitince hemen, açık uçlu cevaplar yapay zekayla
 * değerlendirilir.
 */
@Service
public class ReviewService {

    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);
    public static final int MAX_TEST_SIZE = 20;
    private static final int MAX_ANSWER_LENGTH = 1000;
    private static final String UNKNOWN_TOPIC = "Konusu belirlenmemiş";

    private final ReviewItemRepository items;
    private final PracticeTestRepository tests;
    private final StudyAdviceRepository adviceRepository;
    private final UserRepository users;
    private final MathAssistant assistant;
    private final FileStorageService storage;
    private final TransactionTemplate tx;
    private final NotificationService notifications;

    public ReviewService(ReviewItemRepository items, PracticeTestRepository tests, StudyAdviceRepository adviceRepository,
                         UserRepository users, MathAssistant assistant, FileStorageService storage,
                         PlatformTransactionManager transactionManager, NotificationService notifications) {
        this.notifications = notifications;
        this.items = items;
        this.tests = tests;
        this.adviceRepository = adviceRepository;
        this.users = users;
        this.assistant = assistant;
        this.storage = storage;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public boolean isAiEnabled() {
        return assistant.isConfigured();
    }

    /** Yapay zeka ayarlı mı ve bu öğrenci için (yaşı ya da veli onayıyla) izin var mı? */
    public boolean isAiEnabledFor(Long studentId) {
        return assistant.isConfigured() && users.findById(studentId).map(User::isAiAllowed).orElse(false);
    }

    // ---------- Tekrar listesine ekleme ----------

    @Transactional
    public void addQuestion(User student, Question question) {
        if (!items.existsByStudentIdAndQuestionId(student.getId(), question.getId())) {
            items.save(ReviewItem.forQuestion(student, question));
        }
    }

    @Transactional
    public void addGenerated(User student, GeneratedQuestion generatedQuestion) {
        if (!items.existsByStudentIdAndGeneratedQuestionId(student.getId(), generatedQuestion.getId())) {
            items.save(ReviewItem.forGenerated(student, generatedQuestion));
        }
    }

    // ---------- Analiz ----------

    public long dueCount(Long studentId) {
        return items.countByStudentIdAndMasteredFalseAndDueAtLessThanEqual(studentId, Instant.now());
    }

    @Transactional(readOnly = true)
    public ReviewOverview overview(Long studentId) {
        List<ReviewItem> all = items.findByStudentIdOrderByDueAtAsc(studentId);
        Instant now = Instant.now();
        Map<Long, TopicStat> byTopic = new LinkedHashMap<>();
        int due = 0;
        int mastered = 0;
        for (ReviewItem item : all) {
            Topic topic = item.getTopic();
            long key = topic == null ? 0 : topic.getId();
            byTopic.computeIfAbsent(key, k -> new TopicStat(topic == null ? null : topic.getId(),
                    topic == null ? UNKNOWN_TOPIC : topic.getName())).add(item, now);
            if (item.isDue(now)) {
                due++;
            }
            if (item.isMastered()) {
                mastered++;
            }
        }
        List<TopicStat> topics = new ArrayList<>(byTopic.values());
        // En çok zorlanılan konu üstte: önce bitmemiş soru sayısı, sonra yanlış sayısı
        topics.sort(Comparator.comparingInt(TopicStat::getOpen).reversed()
                .thenComparing(Comparator.comparingInt(TopicStat::getWrong).reversed())
                .thenComparing(TopicStat::getName));
        return new ReviewOverview(all.size(), due, all.size() - mastered, mastered, topics,
                tests.findTop10ByStudentIdOrderByCreatedAtDesc(studentId));
    }

    // ---------- Test oluşturma ----------

    /** Tekrar zamanı gelen sorulardan test. */
    @Transactional
    public PracticeTest startReviewTest(Long studentId) {
        Instant now = Instant.now();
        List<ReviewItem> due = new ArrayList<>(items.findByStudentIdOrderByDueAtAsc(studentId).stream()
                .filter(i -> i.isDue(now))
                .limit(MAX_TEST_SIZE)
                .toList());
        if (due.isEmpty()) {
            throw new BusinessException("Şu an tekrar zamanı gelen soru yok. Harika gidiyorsun!");
        }
        Collections.shuffle(due);
        return create(studentId, "Tekrar testi", due);
    }

    /** Bir konudaki henüz öğrenilmemiş sorulardan test. topicKey 0 ise konusu belirlenmemiş sorular. */
    @Transactional
    public PracticeTest startTopicTest(Long studentId, long topicKey) {
        List<ReviewItem> open = new ArrayList<>(items.findByStudentIdOrderByDueAtAsc(studentId).stream()
                .filter(i -> !i.isMastered())
                .filter(i -> topicKey == 0 ? i.getTopic() == null : i.getTopic() != null && i.getTopic().getId() == topicKey)
                .limit(MAX_TEST_SIZE)
                .toList());
        if (open.isEmpty()) {
            throw new BusinessException("Bu konuda tekrar edilecek soru kalmadı.");
        }
        String name = open.get(0).getTopic() == null ? UNKNOWN_TOPIC : open.get(0).getTopic().getName();
        Collections.shuffle(open);
        return create(studentId, "Konu testi: " + name, open);
    }

    /** Bir soruya özel test: asıl soru ve öğretmenin onayladığı benzer sorular. */
    @Transactional
    public PracticeTest startQuestionTest(Long studentId, Long questionId) {
        List<ReviewItem> related = items.findForQuestion(studentId, questionId);
        if (related.isEmpty()) {
            throw new BusinessException("Bu soru için test hazırlanamadı.");
        }
        PracticeTest test = create(studentId, "Soruya özel test", related);
        test.setSourceQuestion(related.get(0).getSourceQuestion());
        return test;
    }

    private PracticeTest create(Long studentId, String title, List<ReviewItem> selected) {
        return tests.save(new PracticeTest(users.getReferenceById(studentId), title, selected));
    }

    public PracticeTest getTest(Long testId, Long studentId) {
        return tests.findById(testId)
                .filter(t -> t.getStudent().getId().equals(studentId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // ---------- Test çözme ----------

    @Transactional
    public void answer(Long testId, Long studentId, int position, String choice, String text, boolean skip) {
        PracticeTest test = getTest(testId, studentId);
        if (!test.isInProgress()) {
            throw new BusinessException("Bu test bitti.");
        }
        PracticeTestItem item = Optional.ofNullable(test.itemAt(position))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (skip) {
            item.skip();
            return;
        }
        ReviewItem question = item.getReviewItem();
        if (question.isMultipleChoice()) {
            if (choice == null || !question.getChoiceLetters().contains(choice)) {
                throw new BusinessException("Bir şık seç ya da \"Boş bırak\"a bas.");
            }
            item.answer(choice, null);
        } else {
            String answer = text == null ? "" : text.strip();
            if (answer.isEmpty()) {
                throw new BusinessException("Cevabını yaz ya da \"Boş bırak\"a bas.");
            }
            if (answer.length() > MAX_ANSWER_LENGTH) {
                throw new BusinessException("Cevap en fazla " + MAX_ANSWER_LENGTH + " karakter olabilir.");
            }
            item.answer(null, answer);
        }
    }

    /**
     * Testi bitirir. Şıklı sorular hemen puanlanır. Açık uçlu cevap varsa ve yapay zeka açıksa true döner;
     * çağıran {@link #gradeInBackground(Long)} ile değerlendirmeyi başlatır.
     */
    @Transactional
    public boolean finish(Long testId, Long studentId) {
        PracticeTest test = getTest(testId, studentId);
        if (!test.isInProgress()) {
            return false;
        }
        Instant now = Instant.now();
        boolean needsAi = false;
        for (PracticeTestItem item : test.getItems()) {
            ReviewItem question = item.getReviewItem();
            if (item.isBlank()) {
                mark(item, false, null, now);
            } else if (item.getGivenChoice() != null && question.getAnswerChoice() != null) {
                mark(item, question.getAnswerChoice().equals(item.getGivenChoice()), null, now);
            } else {
                needsAi = true; // açık uçlu cevap ya da cevap anahtarı olmayan şıklı soru
            }
        }
        // Veli onayı yoksa cevaplar yurt dışındaki yapay zekaya gönderilmez; öğrenci kendisi işaretler
        if (needsAi && isAiEnabledFor(studentId)) {
            test.startGrading();
            return true;
        }
        // Yapay zeka yoksa kalan maddeleri öğrenci sonuç sayfasında kendisi işaretler
        test.finish(now);
        return false;
    }

    /** Açık uçlu cevapları yapay zekaya değerlendirtir; değerlendirilemeyenleri öğrenci kendisi işaretler. */
    @Async
    public void gradeInBackground(Long testId) {
        List<GradeRequest> requests = tx.execute(status -> buildGradeRequests(testId));
        List<GradeResult> results = List.of();
        try {
            results = assistant.grade(requests);
        } catch (AiException e) {
            log.warn("Test {} yapay zekayla değerlendirilemedi: {}", testId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Test {} değerlendirilirken beklenmeyen hata", testId, e);
        }
        List<GradeResult> finalResults = results;
        tx.executeWithoutResult(status -> {
            PracticeTest test = tests.findById(testId).orElseThrow();
            Instant now = Instant.now();
            for (GradeResult result : finalResults) {
                PracticeTestItem item = test.itemAt(result.index());
                if (item != null && item.getResult() == null) {
                    mark(item, result.correct(), result.feedback(), now);
                }
            }
            test.finish(now);
        });
    }

    private List<GradeRequest> buildGradeRequests(Long testId) {
        PracticeTest test = tests.findById(testId).orElseThrow();
        List<GradeRequest> requests = new ArrayList<>();
        for (PracticeTestItem item : test.getUnmarkedItems()) {
            ReviewItem question = item.getReviewItem();
            String text = question.getQuestionText();
            byte[] image = null;
            String mimeType = null;
            if (text == null && question.isOriginal()) {
                String path = question.getQuestion().getImagePath();
                try {
                    image = Files.readAllBytes(storage.resolve(path));
                    mimeType = FileStorageService.mediaTypeOf(path).toString();
                } catch (IOException e) {
                    log.warn("Soru fotoğrafı okunamadı: {}", path);
                }
            }
            String studentAnswer = item.getGivenChoice() != null ? item.getGivenChoice() + " şıkkı" : item.getGivenText();
            requests.add(new GradeRequest(item.getPosition(), text, image, mimeType,
                    question.getReferenceAnswer(), studentAnswer));
        }
        return requests;
    }

    /** Yapay zekanın değerlendiremediği cevabı öğrenci doğru cevaba bakıp kendisi işaretler. */
    @Transactional
    public void selfMark(Long testId, Long studentId, Long itemId, boolean correct) {
        PracticeTest test = getTest(testId, studentId);
        PracticeTestItem item = test.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!test.isFinished() || item.getResult() != null) {
            throw new BusinessException("Bu soru zaten değerlendirildi.");
        }
        Instant now = Instant.now();
        mark(item, correct, null, now);
        test.finish(now);
    }

    /** Sonucu kaydeder ve aralıklı tekrar takvimini günceller. */
    private static void mark(PracticeTestItem item, boolean correct, String feedback, Instant now) {
        item.mark(correct, feedback);
        item.getReviewItem().record(correct, now);
    }

    // ---------- Günlük hatırlatma ----------

    /** Tekrar zamanı gelmiş sorusu olan her öğrenciye günde en fazla bir hatırlatma gönderir. */
    @Transactional
    public int sendDailyReminders() {
        LocalDate today = LocalDate.now(TimeLabels.ZONE);
        int sent = 0;
        for (Object[] row : items.countDueByStudent(Instant.now())) {
            Long studentId = (Long) row[0];
            long due = (Long) row[1];
            User student = users.findById(studentId).orElse(null);
            if (student == null || today.equals(student.getReviewRemindedOn())) {
                continue;
            }
            notifications.notify(studentId, NotificationType.REVIEW_DUE, "Tekrar zamanı 🔁",
                    due + " soru seni bekliyor. Birkaç dakikanı ayır, unutmadan tekrar et!", "/ogrenci/tekrar");
            student.setReviewRemindedOn(today);
            sent++;
        }
        return sent;
    }

    // ---------- Yapay zeka çalışma önerisi ----------

    public Optional<StudyAdvice> advice(Long studentId) {
        return adviceRepository.findById(studentId);
    }

    public StudyAdvice generateAdvice(Long studentId) {
        if (!isAiEnabledFor(studentId)) {
            throw new BusinessException("Yapay zeka önerisi için veli onayı gerekiyor.");
        }
        ReviewOverview overview = overview(studentId);
        if (overview.getTotal() == 0) {
            throw new BusinessException("Öneri için önce birkaç soru gönder ya da test çöz.");
        }
        String summary = summarize(users.findById(studentId).orElseThrow(), overview);
        String body;
        try {
            body = assistant.studyAdvice(summary);
        } catch (AiException e) {
            throw new BusinessException(e.getMessage());
        }
        return tx.execute(status -> {
            StudyAdvice advice = adviceRepository.findById(studentId).orElse(null);
            if (advice == null) {
                return adviceRepository.save(new StudyAdvice(studentId, body));
            }
            advice.update(body);
            return advice;
        });
    }

    private static String summarize(User student, ReviewOverview overview) {
        StringBuilder text = new StringBuilder();
        if (student.getGradeLevel() != null) {
            text.append("Sınıf: ").append(GradeLevels.OPTIONS.get(student.getGradeLevel())).append('\n');
        }
        text.append("Toplam tekrar sorusu: ").append(overview.getTotal())
                .append(", öğrenilen: ").append(overview.getMastered())
                .append(", tekrar zamanı gelen: ").append(overview.getDue()).append('\n')
                .append("Konular (en çok zorlanılan önce):\n");
        for (TopicStat topic : overview.getTopics()) {
            text.append("- ").append(topic.getName()).append(": ").append(topic.getTotal()).append(" soru, ")
                    .append(topic.getOpen()).append(" tanesi henüz öğrenilmedi, ")
                    .append(topic.getAttempts()).append(" denemede ").append(topic.getWrong()).append(" yanlış\n");
        }
        return text.toString();
    }
}
