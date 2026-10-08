package com.furkanilematematik.service;

import com.furkanilematematik.domain.ReviewItem;

import java.time.Instant;

/** Öğrencinin bir konudaki tekrar durumu. topicId null ise "konusu belirlenmemiş" sorular. */
public class TopicStat {

    private final Long topicId;
    private final String name;
    private int total;
    private int open;
    private int due;
    private int mastered;
    private int attempts;
    private int wrong;

    TopicStat(Long topicId, String name) {
        this.topicId = topicId;
        this.name = name;
    }

    void add(ReviewItem item, Instant now) {
        total++;
        if (item.isMastered()) {
            mastered++;
        } else {
            open++;
        }
        if (item.isDue(now)) {
            due++;
        }
        attempts += item.getAttempts();
        wrong += item.getWrongCount();
    }

    /** Doğru yapma oranı (%); hiç denenmediyse null. */
    public Integer getAccuracyPercent() {
        return attempts == 0 ? null : Math.round(100f * (attempts - wrong) / attempts);
    }

    /** İlerleme çubuğu için: öğrenilen soruların oranı (%). */
    public int getProgressPercent() {
        return total == 0 ? 0 : Math.round(100f * mastered / total);
    }

    /** Linklerde kullanılan konu anahtarı (konusuzlar için 0). */
    public long getKey() {
        return topicId == null ? 0 : topicId;
    }

    public Long getTopicId() {
        return topicId;
    }

    public String getName() {
        return name;
    }

    public int getTotal() {
        return total;
    }

    public int getOpen() {
        return open;
    }

    public int getDue() {
        return due;
    }

    public int getMastered() {
        return mastered;
    }

    public int getAttempts() {
        return attempts;
    }

    public int getWrong() {
        return wrong;
    }
}
