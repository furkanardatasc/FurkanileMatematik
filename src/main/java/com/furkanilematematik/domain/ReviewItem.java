package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Öğrencinin tekrar etmesi gereken bir soru: ya kendi gönderdiği soru ya da onun için onaylanmış benzer soru.
 * Aralıklı tekrar: doğru yaptıkça 1, 3, 7, 14, 30 gün sonra tekrar gelir; yanlış yaparsa ertesi gün.
 */
@Entity
@Table(name = "review_items")
public class ReviewItem {

    /** Üst üste doğru sayısına göre bir sonraki tekrar aralığı (gün). */
    static final int[] INTERVAL_DAYS = {1, 3, 7, 14, 30};

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private Question question;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generated_question_id")
    private GeneratedQuestion generatedQuestion;

    @Column(nullable = false)
    private int box;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "wrong_count", nullable = false)
    private int wrongCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_result", length = 10)
    private ReviewResult lastResult;

    @Column(nullable = false)
    private boolean mastered;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReviewItem() {
    }

    public static ReviewItem forQuestion(User student, Question question) {
        ReviewItem item = new ReviewItem();
        item.student = student;
        item.question = question;
        return item;
    }

    public static ReviewItem forGenerated(User student, GeneratedQuestion generatedQuestion) {
        ReviewItem item = new ReviewItem();
        item.student = student;
        item.generatedQuestion = generatedQuestion;
        return item;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        if (dueAt == null) {
            dueAt = createdAt; // yeni eklenen soru hemen tekrar listesine girer
        }
    }

    /** Test sonucunu işler ve bir sonraki tekrar zamanını belirler. */
    public void record(boolean correct, Instant now) {
        attempts++;
        if (correct) {
            lastResult = ReviewResult.CORRECT;
            if (box >= INTERVAL_DAYS.length) {
                mastered = true;
            } else {
                dueAt = now.plus(Duration.ofDays(INTERVAL_DAYS[box]));
                box++;
            }
        } else {
            lastResult = ReviewResult.WRONG;
            wrongCount++;
            box = 0;
            mastered = false;
            dueAt = now.plus(Duration.ofDays(1));
        }
    }

    public boolean isDue(Instant now) {
        return !mastered && !dueAt.isAfter(now);
    }

    // ---------- Soru içeriği (asıl soru ya da benzer soru) ----------

    /** Öğrencinin kendi gönderdiği fotoğraflı soru mu? */
    public boolean isOriginal() {
        return question != null;
    }

    public Question getSourceQuestion() {
        return isOriginal() ? question : generatedQuestion.getSourceQuestion();
    }

    public Topic getTopic() {
        if (isOriginal()) {
            return question.getTopic();
        }
        return generatedQuestion.getTopic() != null ? generatedQuestion.getTopic() : getSourceQuestion().getTopic();
    }

    /** Soru metni: benzer sorunun metni ya da yapay zekanın okuduğu metin (yoksa null; fotoğraf gösterilir). */
    public String getQuestionText() {
        return isOriginal() ? question.getAiTranscription() : generatedQuestion.getBody();
    }

    public boolean isMultipleChoice() {
        return isOriginal() ? question.isMultipleChoice() : generatedQuestion.isMultipleChoice();
    }

    public List<String> getChoiceLetters() {
        return isOriginal() ? question.getChoiceLetters() : generatedQuestion.getChoiceLetters();
    }

    public String getAnswerChoice() {
        return isOriginal() ? question.getAnswerChoice() : generatedQuestion.getAnswerChoice();
    }

    /** Öğrenciye sonuçta gösterilecek doğru cevap. */
    public String getReferenceAnswer() {
        if (!isOriginal()) {
            return generatedQuestion.getAnswer();
        }
        if (question.getAnswerText() != null) {
            return question.getAnswerText();
        }
        return question.getAnswerChoice();
    }

    /** Benzer sorunun çözümü. Asıl sorular için öğretmenin cevapları ayrıca gösterilir. */
    public String getSolution() {
        return isOriginal() ? null : generatedQuestion.getSolution();
    }

    public int getBox() {
        return box;
    }

    public Long getId() {
        return id;
    }

    public User getStudent() {
        return student;
    }

    public Question getQuestion() {
        return question;
    }

    public GeneratedQuestion getGeneratedQuestion() {
        return generatedQuestion;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public int getWrongCount() {
        return wrongCount;
    }

    public ReviewResult getLastResult() {
        return lastResult;
    }

    public boolean isMastered() {
        return mastered;
    }
}
