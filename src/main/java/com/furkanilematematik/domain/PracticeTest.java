package com.furkanilematematik.domain;

import jakarta.persistence.CascadeType;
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

/** Öğrencinin çözdüğü bir tekrar testi. Doğru/yanlış sadece test bitince gösterilir. */
@Entity
@Table(name = "practice_tests")
public class PracticeTest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PracticeTestStatus status;

    @Column(name = "total_count", nullable = false)
    private int totalCount;

    @Column(name = "correct_count")
    private Integer correctCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    /** "Bu soruya özel test" ise kaynak soru (veli ekranında "soruya özel test çözüldü mü" için). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_question_id")
    private Question sourceQuestion;

    @OneToMany(mappedBy = "test", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<PracticeTestItem> items = new ArrayList<>();

    protected PracticeTest() {
    }

    public PracticeTest(User student, String title, List<ReviewItem> reviewItems) {
        this.student = student;
        this.title = title;
        this.status = PracticeTestStatus.IN_PROGRESS;
        for (int i = 0; i < reviewItems.size(); i++) {
            items.add(new PracticeTestItem(this, i + 1, reviewItems.get(i)));
        }
        this.totalCount = items.size();
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public void setSourceQuestion(Question sourceQuestion) {
        this.sourceQuestion = sourceQuestion;
    }

    public Question getSourceQuestion() {
        return sourceQuestion;
    }

    public PracticeTestItem itemAt(int position) {
        return items.stream().filter(i -> i.getPosition() == position).findFirst().orElse(null);
    }

    public long getAnsweredCount() {
        return items.stream().filter(PracticeTestItem::isAnswered).count();
    }

    /** İlk cevaplanmamış soru; hepsi cevaplandıysa null. */
    public PracticeTestItem firstUnanswered() {
        return items.stream().filter(i -> !i.isAnswered()).findFirst().orElse(null);
    }

    public List<PracticeTestItem> getUnmarkedItems() {
        return items.stream().filter(i -> i.getResult() == null).toList();
    }

    public void startGrading() {
        status = PracticeTestStatus.GRADING;
    }

    /** Sonuçlanmış maddelere göre puanı hesaplar ve testi bitirir. */
    public void finish(Instant now) {
        correctCount = (int) items.stream().filter(PracticeTestItem::isCorrect).count();
        status = PracticeTestStatus.FINISHED;
        if (finishedAt == null) {
            finishedAt = now;
        }
    }

    public boolean isInProgress() {
        return status == PracticeTestStatus.IN_PROGRESS;
    }

    public boolean isGrading() {
        return status == PracticeTestStatus.GRADING;
    }

    public boolean isFinished() {
        return status == PracticeTestStatus.FINISHED;
    }

    public int getScorePercent() {
        return correctCount == null || totalCount == 0 ? 0 : Math.round(100f * correctCount / totalCount);
    }

    public String getCreatedAtLabel() {
        return TimeLabels.relative(createdAt);
    }

    public Long getId() {
        return id;
    }

    public User getStudent() {
        return student;
    }

    public String getTitle() {
        return title;
    }

    public PracticeTestStatus getStatus() {
        return status;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public Integer getCorrectCount() {
        return correctCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public List<PracticeTestItem> getItems() {
        return items;
    }
}
