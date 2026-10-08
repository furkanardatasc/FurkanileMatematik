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

import java.time.Instant;
import java.util.List;

/** Yapay zekanın öğrencinin sorusuna benzer olarak ürettiği soru. Öğretmen onaylarsa öğrenci görür. */
@Entity
@Table(name = "generated_questions")
public class GeneratedQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_question_id")
    private Question sourceQuestion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id")
    private Topic topic;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Column(nullable = false, columnDefinition = "text")
    private String answer;

    @Column(columnDefinition = "text")
    private String solution;

    /** Doğru şık (A-E). Şıksız soruda null. */
    @Column(name = "answer_choice", length = 1)
    private String answerChoice;

    @Column(name = "choice_count")
    private Integer choiceCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GeneratedQuestionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected GeneratedQuestion() {
    }

    public GeneratedQuestion(Question sourceQuestion, Topic topic, String body, String answer, String solution,
                             Integer choiceCount, String answerChoice) {
        this.sourceQuestion = sourceQuestion;
        this.topic = topic;
        this.body = body;
        this.answer = answer;
        this.solution = solution;
        this.choiceCount = AnswerKey.normalizeCount(choiceCount);
        this.answerChoice = AnswerKey.normalizeChoice(answerChoice, this.choiceCount);
        this.status = GeneratedQuestionStatus.PENDING_REVIEW;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /** Öğretmen metni düzeltip onaylayabilir. */
    public void approve(String body, String answer, String solution, Integer choiceCount, String answerChoice) {
        this.body = body;
        this.answer = answer;
        this.solution = solution;
        this.choiceCount = AnswerKey.normalizeCount(choiceCount);
        this.answerChoice = AnswerKey.normalizeChoice(answerChoice, this.choiceCount);
        this.status = GeneratedQuestionStatus.APPROVED;
        this.reviewedAt = Instant.now();
    }

    public void reject() {
        this.status = GeneratedQuestionStatus.REJECTED;
        this.reviewedAt = Instant.now();
    }

    public boolean isPendingReview() {
        return status == GeneratedQuestionStatus.PENDING_REVIEW;
    }

    public boolean isApproved() {
        return status == GeneratedQuestionStatus.APPROVED;
    }

    public boolean isMultipleChoice() {
        return choiceCount != null;
    }

    public List<String> getChoiceLetters() {
        return AnswerKey.letters(choiceCount);
    }

    public String getAnswerChoice() {
        return answerChoice;
    }

    public Integer getChoiceCount() {
        return choiceCount;
    }

    public Long getId() {
        return id;
    }

    public Question getSourceQuestion() {
        return sourceQuestion;
    }

    public Topic getTopic() {
        return topic;
    }

    public String getBody() {
        return body;
    }

    public String getAnswer() {
        return answer;
    }

    public String getSolution() {
        return solution;
    }

    public GeneratedQuestionStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
