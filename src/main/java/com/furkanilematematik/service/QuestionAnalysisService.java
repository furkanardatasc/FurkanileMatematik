package com.furkanilematematik.service;

import com.furkanilematematik.ai.AiAnalysis;
import com.furkanilematematik.ai.AiException;
import com.furkanilematematik.ai.AnalysisRequest;
import com.furkanilematematik.ai.MathAssistant;
import com.furkanilematematik.domain.AiStatus;
import com.furkanilematematik.domain.GeneratedQuestion;
import com.furkanilematematik.domain.GeneratedQuestionStatus;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.Topic;
import com.furkanilematematik.repository.GeneratedQuestionRepository;
import com.furkanilematematik.repository.QuestionRepository;
import com.furkanilematematik.repository.TopicRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Soru fotoğrafını yapay zekaya inceletir: metne çevirir, konu tahmin eder, öğretmene çözüm önerir ve
 * öğretmen onayına benzer sorular üretir. Arka planda çalışır; öğrenci beklemez.
 */
@Service
public class QuestionAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(QuestionAnalysisService.class);
    private static final int MAX_SIMILAR = 5;

    private final MathAssistant analyzer;
    private final QuestionRepository questions;
    private final GeneratedQuestionRepository generated;
    private final TopicRepository topics;
    private final FileStorageService storage;
    private final TransactionTemplate tx;
    private final NotificationService notifications;

    public QuestionAnalysisService(MathAssistant analyzer, QuestionRepository questions,
                                   GeneratedQuestionRepository generated, TopicRepository topics,
                                   FileStorageService storage, PlatformTransactionManager transactionManager,
                                   NotificationService notifications) {
        this.notifications = notifications;
        this.analyzer = analyzer;
        this.questions = questions;
        this.generated = generated;
        this.topics = topics;
        this.storage = storage;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public boolean isEnabled() {
        return analyzer.isConfigured();
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQuestionCreated(QuestionCreatedEvent event) {
        // Reşit olmayan öğrencinin fotoğrafı veli onayı olmadan yurt dışındaki yapay zekaya gitmez
        Boolean allowed = tx.execute(status -> questions.findById(event.questionId())
                .map(q -> q.getStudent().isAiAllowed()).orElse(false));
        if (analyzer.isConfigured() && Boolean.TRUE.equals(allowed)) {
            analyze(event.questionId());
        }
    }

    /** Veli onay verdi: o güne kadar bekleyen soruları sırayla incele. */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onConsentGiven(ConsentGivenEvent event) {
        if (!analyzer.isConfigured()) {
            return;
        }
        List<Long> pending = tx.execute(status -> questions
                .findByStudentIdAndAiStatusIsNullOrderByCreatedAtAsc(event.studentId()).stream()
                .map(Question::getId).toList());
        log.info("Veli onayı geldi: öğrenci {} için {} soru incelenecek", event.studentId(), pending.size());
        pending.forEach(this::analyze);
    }

    /** Öğretmen "yeniden üret" dediğinde: durumu hemen "inceleniyor" yapar, analizi arka planda başlatır. */
    public void markPending(Long questionId, Long teacherId) {
        if (!analyzer.isConfigured()) {
            throw new BusinessException("Yapay zeka ayarlanmamış (GEMINI_API_KEY).");
        }
        tx.executeWithoutResult(status -> {
            Question question = questions.findById(questionId)
                    .filter(q -> q.isOwnedByTeacher(teacherId))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            if (!question.getStudent().isAiAllowed()) {
                throw new BusinessException("Bu öğrenci için veli onayı bekleniyor. Yapay zeka onaydan sonra çalışır.");
            }
            if (question.getAiStatus() == AiStatus.PENDING) {
                throw new BusinessException("Yapay zeka bu soruyu zaten inceliyor.");
            }
            question.startAiAnalysis();
        });
    }

    @Async
    public void analyzeInBackground(Long questionId) {
        analyze(questionId);
    }

    void analyze(Long questionId) {
        AnalysisRequest request;
        try {
            request = tx.execute(status -> prepare(questionId));
        } catch (RuntimeException e) {
            log.error("Soru {} analize hazırlanamadı", questionId, e);
            fail(questionId, "Soru fotoğrafı okunamadı.");
            return;
        }
        try {
            AiAnalysis analysis = analyzer.analyze(request);
            tx.executeWithoutResult(status -> save(questionId, analysis, request.topics()));
            log.info("Soru {} analiz edildi ({} benzer soru)", questionId, analysis.similarQuestionsOrEmpty().size());
        } catch (AiException e) {
            fail(questionId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Soru {} analiz edilirken beklenmeyen hata", questionId, e);
            fail(questionId, "Beklenmeyen bir hata oluştu. Tekrar dene.");
        }
    }

    private AnalysisRequest prepare(Long questionId) {
        Question question = questions.findById(questionId).orElseThrow();
        question.startAiAnalysis();
        Integer grade = question.getStudent().getGradeLevel();
        Map<Long, String> topicOptions = new LinkedHashMap<>();
        if (grade != null) {
            for (Topic topic : topics.findByGradeLevelOrderBySortOrderAscNameAsc(grade)) {
                topicOptions.put(topic.getId(), topic.getName());
            }
        }
        byte[] image;
        try {
            image = Files.readAllBytes(storage.resolve(question.getImagePath()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        String mimeType = FileStorageService.mediaTypeOf(question.getImagePath()).toString();
        return new AnalysisRequest(image, mimeType, grade, question.getNote(), topicOptions);
    }

    private void save(Long questionId, AiAnalysis analysis, Map<Long, String> topicOptions) {
        Question question = questions.findById(questionId).orElseThrow();
        if (!analysis.readable()) {
            question.aiUnreadable();
            return;
        }
        question.aiFinished(blankToNull(analysis.transcription()), blankToNull(analysis.solution()));
        // Cevap anahtarını öğretmen elle girdiyse yapay zeka üzerine yazmaz
        if (!question.hasAnswerKey()) {
            question.setAnswerKey(analysis.choiceCount(), analysis.correctChoice(), analysis.answer());
        }
        // Öğrenci konu seçmediyse yapay zekanın tahminini kullan (öğretmen sonradan değiştirebilir)
        if (question.getTopic() == null && analysis.topicId() != null && topicOptions.containsKey(analysis.topicId())) {
            question.setTopic(topics.getReferenceById(analysis.topicId()));
        }
        // Yeniden üretimde onaylanmamış eski öneriler silinir, onaylananlar kalır
        generated.deleteBySourceQuestionIdAndStatus(questionId, GeneratedQuestionStatus.PENDING_REVIEW);
        long saved = analysis.similarQuestionsOrEmpty().stream()
                .filter(s -> s.question() != null && !s.question().isBlank() && s.answer() != null && !s.answer().isBlank())
                .limit(MAX_SIMILAR)
                .map(s -> generated.save(new GeneratedQuestion(question, question.getTopic(),
                        s.question().strip(), s.answer().strip(), blankToNull(s.solution()),
                        s.choiceCount(), s.correctChoice())))
                .count();
        if (saved > 0) {
            notifications.notify(question.getTeacher().getId(), NotificationType.AI_READY, "Benzer sorular hazır",
                    "Yapay zeka " + question.getStudent().getFullName() + " için " + saved
                            + " benzer soru hazırladı. Onayını bekliyor.",
                    "/sorular/" + questionId + "#yapay-zeka");
        }
    }

    private void fail(Long questionId, String message) {
        try {
            tx.executeWithoutResult(status -> questions.findById(questionId).ifPresent(q -> q.aiFailed(message)));
        } catch (RuntimeException e) {
            log.error("Soru {} için hata durumu kaydedilemedi", questionId, e);
        }
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
