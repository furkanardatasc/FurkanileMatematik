package com.furkanilematematik.service;

import com.furkanilematematik.domain.PracticeTest;

import java.util.List;

/** Öğrencinin "Tekrar" sayfasındaki özet: zayıf konular, bekleyen tekrarlar ve son testler. */
public class ReviewOverview {

    private final int total;
    private final int due;
    private final int open;
    private final int mastered;
    /** En çok zorlanılan konu en üstte. */
    private final List<TopicStat> topics;
    private final List<PracticeTest> recentTests;

    ReviewOverview(int total, int due, int open, int mastered, List<TopicStat> topics, List<PracticeTest> recentTests) {
        this.total = total;
        this.due = due;
        this.open = open;
        this.mastered = mastered;
        this.topics = topics;
        this.recentTests = recentTests;
    }

    public int getTotal() {
        return total;
    }

    public int getDue() {
        return due;
    }

    public int getOpen() {
        return open;
    }

    public int getMastered() {
        return mastered;
    }

    public List<TopicStat> getTopics() {
        return topics;
    }

    public List<PracticeTest> getRecentTests() {
        return recentTests;
    }
}
