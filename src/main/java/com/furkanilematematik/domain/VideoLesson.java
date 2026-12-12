package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;

/**
 * Görüntülü ders: öğretmen başlatır, öğrenci 6 haneli kodla ya da bildirime dokunarak katılır.
 * Görüntü kendi Jitsi sunucumuzdan geçer; oda adı tahmin edilemez, kod sadece bizim uygulamada geçerlidir.
 */
@Entity
@Table(name = "video_lessons")
public class VideoLesson {

    /** Bu kadar süre sonra bitirilmemiş ders de kapanmış sayılır. */
    public static final Duration MAX_LENGTH = Duration.ofHours(6);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(nullable = false, length = 6)
    private String code;

    @Column(nullable = false, unique = true, length = 40)
    private String room;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected VideoLesson() {
    }

    public VideoLesson(User teacher, User student, String code, String room) {
        this.teacher = teacher;
        this.student = student;
        this.code = code;
        this.room = room;
    }

    @PrePersist
    void onCreate() {
        startedAt = Instant.now();
    }

    public void end() {
        if (endedAt == null) {
            endedAt = Instant.now();
        }
    }

    public boolean isActive() {
        return endedAt == null && startedAt.isAfter(Instant.now().minus(MAX_LENGTH));
    }

    public boolean isParticipant(Long userId) {
        return teacher.getId().equals(userId) || student.getId().equals(userId);
    }

    public boolean isTeacher(Long userId) {
        return teacher.getId().equals(userId);
    }

    /** "482 913" gibi okunması kolay kod. */
    public String getCodeLabel() {
        return code.substring(0, 3) + " " + code.substring(3);
    }

    public String getStartedAtLabel() {
        return TimeLabels.relative(startedAt);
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

    public String getCode() {
        return code;
    }

    public String getRoom() {
        return room;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
