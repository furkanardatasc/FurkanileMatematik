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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Öğrencinin öğretmenine fotoğrafla gönderdiği soru. */
@Entity
@Table(name = "questions")
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id")
    private Topic topic;

    @Column(columnDefinition = "text")
    private String note;

    @Column(name = "image_path", nullable = false)
    private String imagePath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solved_by_id")
    private User solvedBy;

    @Column(name = "solved_at")
    private Instant solvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "question")
    @OrderBy("createdAt ASC")
    private List<QuestionReply> replies = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_status", length = 20)
    private AiStatus aiStatus;

    /** Yapay zekanın fotoğraftan okuduğu soru metni (LaTeX içerebilir). */
    @Column(name = "ai_transcription", columnDefinition = "text")
    private String aiTranscription;

    /** Yapay zekanın çözümü. Sadece öğretmen görür. */
    @Column(name = "ai_solution", columnDefinition = "text")
    private String aiSolution;

    @Column(name = "ai_error", length = 500)
    private String aiError;

    @OneToMany(mappedBy = "sourceQuestion")
    @OrderBy("id ASC")
    private List<GeneratedQuestion> generatedQuestions = new ArrayList<>();

    // Cevap anahtarı: tekrar testinde otomatik değerlendirme için

    /** Doğru şık (A-E). Şıksız soruda null. */
    @Column(name = "answer_choice", length = 1)
    private String answerChoice;

    /** Şık sayısı (2-5). Şıksız soruda null. */
    @Column(name = "choice_count")
    private Integer choiceCount;

    /** Kısa doğru cevap, ör. "B) 4" ya da "$x = 3$". */
    @Column(name = "answer_text", columnDefinition = "text")
    private String answerText;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    /** Listelerde en son hareket görenin üstte çıkması için. */
    public void touch() {
        updatedAt = Instant.now();
    }

    public boolean isOwnedByTeacher(Long userId) {
        return teacher.getId().equals(userId);
    }

    public boolean isOwnedByStudent(Long userId) {
        return student.getId().equals(userId);
    }

    public void markSolved(User by) {
        status = QuestionStatus.SOLVED;
        solvedBy = by;
        solvedAt = Instant.now();
    }

    public void reopen(boolean teacherHasReplied) {
        status = teacherHasReplied ? QuestionStatus.ANSWERED : QuestionStatus.WAITING;
        solvedBy = null;
        solvedAt = null;
    }

    public String getCreatedAtLabel() {
        return TimeLabels.full(createdAt);
    }

    public String getUpdatedAtLabel() {
        return TimeLabels.relative(updatedAt);
    }

    public String getSolvedAtLabel() {
        return TimeLabels.full(solvedAt);
    }

    public Long getId() {
        return id;
    }

    public User getStudent() {
        return student;
    }

    public void setStudent(User student) {
        this.student = student;
    }

    public User getTeacher() {
        return teacher;
    }

    public void setTeacher(User teacher) {
        this.teacher = teacher;
    }

    public Topic getTopic() {
        return topic;
    }

    public void setTopic(Topic topic) {
        this.topic = topic;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public QuestionStatus getStatus() {
        return status;
    }

    public void setStatus(QuestionStatus status) {
        this.status = status;
    }

    public User getSolvedBy() {
        return solvedBy;
    }

    public Instant getSolvedAt() {
        return solvedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<QuestionReply> getReplies() {
        return replies;
    }

    public void startAiAnalysis() {
        aiStatus = AiStatus.PENDING;
        aiError = null;
    }

    public void aiFinished(String transcription, String solution) {
        aiStatus = AiStatus.DONE;
        aiTranscription = transcription;
        aiSolution = solution;
        aiError = null;
    }

    public void aiUnreadable() {
        aiStatus = AiStatus.UNREADABLE;
        aiTranscription = null;
        aiSolution = null;
    }

    public void aiFailed(String error) {
        aiStatus = AiStatus.FAILED;
        aiError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
    }

    public List<GeneratedQuestion> getPendingGeneratedQuestions() {
        return generatedQuestions.stream().filter(GeneratedQuestion::isPendingReview).toList();
    }

    public List<GeneratedQuestion> getApprovedGeneratedQuestions() {
        return generatedQuestions.stream().filter(GeneratedQuestion::isApproved).toList();
    }

    public void setAnswerKey(Integer choiceCount, String answerChoice, String answerText) {
        this.choiceCount = AnswerKey.normalizeCount(choiceCount);
        this.answerChoice = AnswerKey.normalizeChoice(answerChoice, this.choiceCount);
        this.answerText = answerText == null || answerText.isBlank() ? null : answerText.strip();
    }

    public boolean hasAnswerKey() {
        return answerChoice != null || answerText != null;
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

    public String getAnswerText() {
        return answerText;
    }

    public boolean isAiPending() {
        return aiStatus == AiStatus.PENDING;
    }

    public boolean isAiDone() {
        return aiStatus == AiStatus.DONE;
    }

    public boolean isAiFailed() {
        return aiStatus == AiStatus.FAILED;
    }

    public boolean isAiUnreadable() {
        return aiStatus == AiStatus.UNREADABLE;
    }

    public AiStatus getAiStatus() {
        return aiStatus;
    }

    public String getAiTranscription() {
        return aiTranscription;
    }

    public String getAiSolution() {
        return aiSolution;
    }

    public String getAiError() {
        return aiError;
    }

    public List<GeneratedQuestion> getGeneratedQuestions() {
        return generatedQuestions;
    }
}
