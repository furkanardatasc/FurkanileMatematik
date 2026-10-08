package com.furkanilematematik.service;

import com.furkanilematematik.domain.PracticeTest;
import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.QuestionStatus;
import com.furkanilematematik.domain.ReviewResult;
import com.furkanilematematik.domain.TimeLabels;

/**
 * Veli ekranında bir sorunun "üzerinde çalışıldı mı?" özeti. Sorunun içeriği (fotoğraf, mesajlar) veliye
 * gösterilmez; sadece tarih, konu ve çalışma durumu.
 */
public class QuestionProgress {

    private final Question question;
    private final int reviewAttempts;
    private final ReviewResult reviewLastResult;
    private final PracticeTest questionTest;
    private final long similarTotal;
    private final long similarAttempted;

    QuestionProgress(Question question, int reviewAttempts, ReviewResult reviewLastResult, PracticeTest questionTest,
                     long similarTotal, long similarAttempted) {
        this.question = question;
        this.reviewAttempts = reviewAttempts;
        this.reviewLastResult = reviewLastResult;
        this.questionTest = questionTest;
        this.similarTotal = similarTotal;
        this.similarAttempted = similarAttempted;
    }

    public String getDateLabel() {
        return TimeLabels.day(question.getCreatedAt());
    }

    public String getTopicLabel() {
        return question.getTopic() != null ? question.getTopic().getName() : "Konusu belirlenmemiş";
    }

    public String getTeacherName() {
        return question.getTeacher().getFullName();
    }

    public boolean isTeacherAnswered() {
        return question.getStatus() != QuestionStatus.WAITING;
    }

    public boolean isSolved() {
        return question.getStatus() == QuestionStatus.SOLVED;
    }

    public int getReviewAttempts() {
        return reviewAttempts;
    }

    public boolean isReviewLastCorrect() {
        return reviewLastResult == ReviewResult.CORRECT;
    }

    public boolean isQuestionTestDone() {
        return questionTest != null;
    }

    /** "3/4" */
    public String getQuestionTestScore() {
        return questionTest == null ? "" : questionTest.getCorrectCount() + "/" + questionTest.getTotalCount();
    }

    public long getSimilarTotal() {
        return similarTotal;
    }

    public long getSimilarAttempted() {
        return similarAttempted;
    }
}
