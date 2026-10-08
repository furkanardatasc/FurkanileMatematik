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
import java.time.LocalTime;

/** Her hafta aynı gün ve saatte tekrarlanan özel ders: "Her salı 17:00–18:00". */
@Entity
@Table(name = "weekly_lessons")
public class WeeklyLesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    /** 1 = Pazartesi ... 7 = Pazar */
    @Column(name = "day_of_week", nullable = false)
    private int dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WeeklyLessonStatus status;

    @Column(columnDefinition = "text")
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Dersin başladığı an (onaylandı ya da atandı). Bundan önceki haftalar sayılmaz. */
    @Column(name = "active_from")
    private Instant activeFrom;

    /** Öğretmen haftalık dersi bitirdiyse. Bundan sonraki haftalar sayılmaz. */
    @Column(name = "ended_at")
    private Instant endedAt;

    protected WeeklyLesson() {
    }

    public WeeklyLesson(User teacher, User student, int dayOfWeek, LocalTime startTime, LocalTime endTime,
                        WeeklyLessonStatus status, String note) {
        this.teacher = teacher;
        this.student = student;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = status;
        this.note = note;
        if (status == WeeklyLessonStatus.ACTIVE) {
            this.activeFrom = Instant.now();
        }
    }

    public void activate() {
        status = WeeklyLessonStatus.ACTIVE;
        activeFrom = Instant.now();
    }

    public void end() {
        status = WeeklyLessonStatus.ENDED;
        endedAt = Instant.now();
    }

    public Instant getActiveFrom() {
        return activeFrom;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /** Aynı gün ve saat aralığı çakışıyor mu? */
    public boolean overlaps(int day, LocalTime start, LocalTime end) {
        return dayOfWeek == day && startTime.isBefore(end) && start.isBefore(endTime);
    }

    public boolean isActive() {
        return status == WeeklyLessonStatus.ACTIVE;
    }

    public boolean isRequested() {
        return status == WeeklyLessonStatus.REQUESTED;
    }

    public String getDayLabel() {
        return TimeLabels.dayName(dayOfWeek);
    }

    public String getTimeLabel() {
        return TimeLabels.hour(startTime) + "–" + TimeLabels.hour(endTime);
    }

    /** "Her Salı 17:00–18:00" */
    public String getScheduleLabel() {
        return "Her " + getDayLabel() + " " + getTimeLabel();
    }

    public Long getId() {
        return id;
    }

    public User getTeacher() {
        return teacher;
    }

    public User getStudent() {
        return student;
    }

    public int getDayOfWeek() {
        return dayOfWeek;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public WeeklyLessonStatus getStatus() {
        return status;
    }

    public void setStatus(WeeklyLessonStatus status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
