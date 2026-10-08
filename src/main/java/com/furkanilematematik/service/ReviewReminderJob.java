package com.furkanilematematik.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Her akşam tekrar zamanı gelen sorusu olan öğrencilere hatırlatma gönderir. */
@Component
public class ReviewReminderJob {

    private static final Logger log = LoggerFactory.getLogger(ReviewReminderJob.class);

    private final ReviewService reviews;

    public ReviewReminderJob(ReviewService reviews) {
        this.reviews = reviews;
    }

    @Scheduled(cron = "${app.reminder.cron}", zone = "Europe/Istanbul")
    public void remind() {
        int sent = reviews.sendDailyReminders();
        log.info("Günlük tekrar hatırlatması: {} öğrenciye gönderildi", sent);
    }
}
