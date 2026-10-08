package com.furkanilematematik.service;

import com.furkanilematematik.domain.GeneratedQuestion;
import com.furkanilematematik.domain.GeneratedQuestionStatus;
import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.repository.GeneratedQuestionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Yapay zekanın ürettiği soruların öğretmen tarafından onaylanması. */
@Service
public class GeneratedQuestionService {

    private static final int MAX_LENGTH = 5000;

    private final GeneratedQuestionRepository generated;
    private final ReviewService reviews;
    private final NotificationService notifications;

    public GeneratedQuestionService(GeneratedQuestionRepository generated, ReviewService reviews,
                                    NotificationService notifications) {
        this.generated = generated;
        this.reviews = reviews;
        this.notifications = notifications;
    }

    public List<GeneratedQuestion> pendingForTeacher(Long teacherId) {
        return generated.findBySourceQuestionTeacherIdAndStatusOrderByIdAsc(teacherId, GeneratedQuestionStatus.PENDING_REVIEW);
    }

    public long pendingCount(Long teacherId) {
        return generated.countBySourceQuestionTeacherIdAndStatus(teacherId, GeneratedQuestionStatus.PENDING_REVIEW);
    }

    /** Onaylanan soru öğrencinin pratik bölümüne ve tekrar listesine eklenir. */
    @Transactional
    public GeneratedQuestion approve(Long id, Long teacherId, String body, String answer, String solution,
                                     Integer choiceCount, String answerChoice) {
        GeneratedQuestion question = ownedPending(id, teacherId);
        question.approve(required(body, "Soru metni boş olamaz."), required(answer, "Cevap boş olamaz."),
                optional(solution), choiceCount, answerChoice);
        reviews.addGenerated(question.getSourceQuestion().getStudent(), question);
        // Aynı soruya art arda onaylanan benzer sorular tek bildirim olarak gider (aynısı okunmamışsa tekrar gitmez)
        notifications.notify(question.getSourceQuestion().getStudent().getId(), NotificationType.PRACTICE_ADDED,
                "Yeni pratik soruları", "Öğretmenin, takıldığın soruya benzer sorular ekledi. Hemen dene!",
                "/sorular/" + question.getSourceQuestion().getId());
        return question;
    }

    @Transactional
    public GeneratedQuestion reject(Long id, Long teacherId) {
        GeneratedQuestion question = ownedPending(id, teacherId);
        question.reject();
        return question;
    }

    private GeneratedQuestion ownedPending(Long id, Long teacherId) {
        GeneratedQuestion question = generated.findById(id)
                .filter(g -> g.getSourceQuestion().isOwnedByTeacher(teacherId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!question.isPendingReview()) {
            throw new BusinessException("Bu soru zaten değerlendirilmiş.");
        }
        return question;
    }

    private static String required(String text, String message) {
        String value = optional(text);
        if (value == null) {
            throw new BusinessException(message);
        }
        return value;
    }

    private static String optional(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (value.length() > MAX_LENGTH) {
            throw new BusinessException("Metin çok uzun (en fazla " + MAX_LENGTH + " karakter).");
        }
        return value;
    }
}
