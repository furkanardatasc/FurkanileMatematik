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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Yapılmış bir ders. Haftalık programdan, dersin saati geçince otomatik oluşur. Öğretmen "bugün ne yaptık" ve
 * ödev yazar (öğrenci ve veli görür), gerekirse "gelmedi" işaretler (ücretlendirilmez).
 */
@Entity
@Table(name = "lesson_sessions")
public class LessonSession {

    public enum Status {
        DONE,
        ABSENT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "weekly_lesson_id")
    private WeeklyLesson weeklyLesson;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(name = "lesson_date", nullable = false)
    private LocalDate lessonDate;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status;

    @Column(columnDefinition = "text")
    private String summary;

    @Column(columnDefinition = "text")
    private String homework;

    /** Bu dersin ücreti (ders oluştuğu andaki ücret). Ücret henüz girilmediyse null. */
    @Column(precision = 10, scale = 2)
    private BigDecimal fee;

    @Column(name = "note_added_at")
    private Instant noteAddedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LessonSession() {
    }

    public LessonSession(WeeklyLesson weeklyLesson, LocalDate lessonDate, Instant startsAt, Instant endsAt, BigDecimal fee) {
        this.weeklyLesson = weeklyLesson;
        this.teacher = weeklyLesson.getTeacher();
        this.student = weeklyLesson.getStudent();
        this.lessonDate = lessonDate;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.fee = fee;
        this.status = Status.DONE;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /** @return not ilk kez mi eklendi (bildirim göndermek için) */
    public boolean writeNote(String summary, String homework) {
        boolean first = noteAddedAt == null;
        this.summary = summary;
        this.homework = homework;
        if (summary != null || homework != null) {
            noteAddedAt = Instant.now();
        }
        return first && noteAddedAt != null;
    }

    public boolean isDone() {
        return status == Status.DONE;
    }

    public boolean isAbsent() {
        return status == Status.ABSENT;
    }

    public boolean hasNote() {
        return summary != null || homework != null;
    }

    /** Bakiyeye yansıyan tutar: gelmediyse ya da ücret girilmediyse 0. */
    public BigDecimal getChargedAmount() {
        return isDone() && fee != null ? fee : BigDecimal.ZERO;
    }

    public String getDayLabel() {
        return TimeLabels.day(startsAt);
    }

    public String getTimeLabel() {
        return TimeLabels.hour(startsAt) + "–" + TimeLabels.hour(endsAt);
    }

    public String getFeeLabel() {
        return Money.format(fee);
    }

    public Long getId() {
        return id;
    }

    public WeeklyLesson getWeeklyLesson() {
        return weeklyLesson;
    }

    public User getTeacher() {
        return teacher;
    }

    public User getStudent() {
        return student;
    }

    public LocalDate getLessonDate() {
        return lessonDate;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getSummary() {
        return summary;
    }

    public String getHomework() {
        return homework;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public void setFee(BigDecimal fee) {
        this.fee = fee;
    }

    public Instant getNoteAddedAt() {
        return noteAddedAt;
    }
}
