package com.furkanilematematik.service;

import com.furkanilematematik.domain.LessonChange;
import com.furkanilematematik.domain.TimeLabels;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.WeeklyLesson;

import java.time.Instant;
import java.time.LocalDate;

/** Haftalık dersin belirli bir haftadaki hâli: normal, iptal ya da taşınmış. */
public class LessonOccurrence {

    private final WeeklyLesson lesson;
    private final LocalDate plannedDate;
    private final Instant plannedStart;
    private final Instant plannedEnd;
    private final LessonChange change;

    public LessonOccurrence(WeeklyLesson lesson, LocalDate plannedDate, Instant plannedStart, Instant plannedEnd,
                            LessonChange change) {
        this.lesson = lesson;
        this.plannedDate = plannedDate;
        this.plannedStart = plannedStart;
        this.plannedEnd = plannedEnd;
        this.change = change;
    }

    public boolean isCancelled() {
        return change != null && change.isCancelled();
    }

    public boolean isMoved() {
        return change != null && !change.isCancelled();
    }

    public boolean isChanged() {
        return change != null;
    }

    /** Dersin gerçekleşeceği başlangıç (taşındıysa yeni saat). */
    public Instant getStart() {
        return isMoved() ? change.getNewStartsAt() : plannedStart;
    }

    public Instant getEnd() {
        return isMoved() ? change.getNewEndsAt() : plannedEnd;
    }

    public String getDayLabel() {
        return TimeLabels.day(getStart());
    }

    public String getTimeLabel() {
        return TimeLabels.hour(getStart()) + "–" + TimeLabels.hour(getEnd());
    }

    /** Taşınan dersin eski zamanı: "14 Ekim Salı 17:00" */
    public String getPlannedLabel() {
        return TimeLabels.day(plannedStart) + " " + TimeLabels.hour(plannedStart);
    }

    /** Formlarda hangi haftanın değiştirileceğini taşır (yyyy-MM-dd). */
    public String getDateKey() {
        return plannedDate.toString();
    }

    public WeeklyLesson getLesson() {
        return lesson;
    }

    public User getStudent() {
        return lesson.getStudent();
    }

    public User getTeacher() {
        return lesson.getTeacher();
    }

    public LocalDate getPlannedDate() {
        return plannedDate;
    }
}
