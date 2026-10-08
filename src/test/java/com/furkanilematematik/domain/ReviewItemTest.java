package com.furkanilematematik.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Aralıklı tekrar: doğru yaptıkça 1, 3, 7, 14, 30 gün; yanlışta ertesi gün ve baştan. */
class ReviewItemTest {

    private final Instant now = Instant.parse("2026-10-06T10:00:00Z");

    @Test
    void correctAnswersPushTheNextReviewFurther() {
        ReviewItem item = ReviewItem.forQuestion(new User(), new Question());

        int[] expectedDays = {1, 3, 7, 14, 30};
        for (int days : expectedDays) {
            item.record(true, now);
            assertThat(item.getDueAt()).isEqualTo(now.plus(Duration.ofDays(days)));
            assertThat(item.isMastered()).isFalse();
        }

        item.record(true, now);
        assertThat(item.isMastered()).isTrue();
        assertThat(item.isDue(now.plus(Duration.ofDays(365)))).isFalse();
    }

    @Test
    void wrongAnswerBringsQuestionBackTomorrowAndResetsProgress() {
        ReviewItem item = ReviewItem.forQuestion(new User(), new Question());
        item.record(true, now);
        item.record(true, now);

        item.record(false, now);

        assertThat(item.getBox()).isZero();
        assertThat(item.getWrongCount()).isEqualTo(1);
        assertThat(item.getAttempts()).isEqualTo(3);
        assertThat(item.getLastResult()).isEqualTo(ReviewResult.WRONG);
        assertThat(item.getDueAt()).isEqualTo(now.plus(Duration.ofDays(1)));
        assertThat(item.isDue(now)).isFalse();
        assertThat(item.isDue(now.plus(Duration.ofDays(1)))).isTrue();
    }
}
