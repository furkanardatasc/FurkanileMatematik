package com.furkanilematematik.service;

/** Son 7 günün özeti (veli paneli ve Pazar akşamı bildirimi). */
public class WeekStats {

    private final long questions;
    private final long tests;
    private final Integer averageScore;
    private final long lessons;

    WeekStats(long questions, long tests, Integer averageScore, long lessons) {
        this.questions = questions;
        this.tests = tests;
        this.averageScore = averageScore;
        this.lessons = lessons;
    }

    /** "4 soru sordu · 2 test çözdü (ortalama %75) · 1 ders" */
    public String getSummary() {
        String testPart = tests == 0 ? "test çözmedi"
                : tests + " test çözdü" + (averageScore != null ? " (ortalama %" + averageScore + ")" : "");
        return (questions == 0 ? "soru sormadı" : questions + " soru sordu") + " · " + testPart + " · "
                + (lessons == 0 ? "ders yok" : lessons + " ders");
    }

    public boolean isEmpty() {
        return questions == 0 && tests == 0 && lessons == 0;
    }

    public long getQuestions() {
        return questions;
    }

    public long getTests() {
        return tests;
    }

    public Integer getAverageScore() {
        return averageScore;
    }

    public long getLessons() {
        return lessons;
    }
}
