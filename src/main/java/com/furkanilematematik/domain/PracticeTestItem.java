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
import jakarta.persistence.Table;

/** Testteki bir soru ve öğrencinin cevabı. */
@Entity
@Table(name = "practice_test_items")
public class PracticeTestItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "test_id")
    private PracticeTest test;

    @Column(nullable = false)
    private int position;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "review_item_id")
    private ReviewItem reviewItem;

    @Column(nullable = false)
    private boolean answered;

    @Column(name = "given_choice", length = 1)
    private String givenChoice;

    @Column(name = "given_text", columnDefinition = "text")
    private String givenText;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private ReviewResult result;

    /** Yapay zekanın açık uçlu cevap için açıklaması. */
    @Column(columnDefinition = "text")
    private String feedback;

    protected PracticeTestItem() {
    }

    PracticeTestItem(PracticeTest test, int position, ReviewItem reviewItem) {
        this.test = test;
        this.position = position;
        this.reviewItem = reviewItem;
    }

    public void answer(String choice, String text) {
        this.answered = true;
        this.givenChoice = choice;
        this.givenText = text;
    }

    public void skip() {
        this.answered = true;
        this.givenChoice = null;
        this.givenText = null;
    }

    public void mark(boolean correct, String feedback) {
        this.result = correct ? ReviewResult.CORRECT : ReviewResult.WRONG;
        this.feedback = feedback;
    }

    public boolean isBlank() {
        return givenChoice == null && (givenText == null || givenText.isBlank());
    }

    public boolean isCorrect() {
        return result == ReviewResult.CORRECT;
    }

    public boolean isWrong() {
        return result == ReviewResult.WRONG;
    }

    /** Sonuçta gösterilecek öğrenci cevabı. */
    public String getGivenAnswerLabel() {
        if (givenChoice != null) {
            return givenChoice + " şıkkı";
        }
        return givenText == null || givenText.isBlank() ? "Boş bırakıldı" : givenText;
    }

    public Long getId() {
        return id;
    }

    public PracticeTest getTest() {
        return test;
    }

    public int getPosition() {
        return position;
    }

    public ReviewItem getReviewItem() {
        return reviewItem;
    }

    public boolean isAnswered() {
        return answered;
    }

    public String getGivenChoice() {
        return givenChoice;
    }

    public String getGivenText() {
        return givenText;
    }

    public ReviewResult getResult() {
        return result;
    }

    public String getFeedback() {
        return feedback;
    }
}
