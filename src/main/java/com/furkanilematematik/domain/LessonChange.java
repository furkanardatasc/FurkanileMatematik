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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/** Haftalık dersin tek bir haftasına özel değişiklik: o hafta iptal ya da başka saate taşındı. */
@Entity
@Table(name = "lesson_changes")
public class LessonChange {

    public enum Kind {
        CANCELLED,
        MOVED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "weekly_lesson_id")
    private WeeklyLesson weeklyLesson;

    /** Dersin normalde olacağı gün. */
    @Column(name = "lesson_date", nullable = false)
    private LocalDate lessonDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Kind kind;

    @Column(name = "new_starts_at")
    private Instant newStartsAt;

    @Column(name = "new_ends_at")
    private Instant newEndsAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LessonChange() {
    }

    public static LessonChange cancelled(WeeklyLesson lesson, LocalDate date) {
        LessonChange change = new LessonChange();
        change.weeklyLesson = lesson;
        change.lessonDate = date;
        change.kind = Kind.CANCELLED;
        return change;
    }

    public static LessonChange moved(WeeklyLesson lesson, LocalDate date, Instant newStart, Instant newEnd) {
        LessonChange change = new LessonChange();
        change.weeklyLesson = lesson;
        change.lessonDate = date;
        change.kind = Kind.MOVED;
        change.newStartsAt = newStart;
        change.newEndsAt = newEnd;
        return change;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isCancelled() {
        return kind == Kind.CANCELLED;
    }

    public Long getId() {
        return id;
    }

    public WeeklyLesson getWeeklyLesson() {
        return weeklyLesson;
    }

    public LocalDate getLessonDate() {
        return lessonDate;
    }

    public Kind getKind() {
        return kind;
    }

    public Instant getNewStartsAt() {
        return newStartsAt;
    }

    public Instant getNewEndsAt() {
        return newEndsAt;
    }
}
