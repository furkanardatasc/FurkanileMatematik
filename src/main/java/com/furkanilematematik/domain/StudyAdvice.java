package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Yapay zekanın öğrenciye yazdığı son çalışma önerisi. */
@Entity
@Table(name = "study_advice")
public class StudyAdvice {

    @Id
    @Column(name = "student_id")
    private Long studentId;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StudyAdvice() {
    }

    public StudyAdvice(Long studentId, String body) {
        this.studentId = studentId;
        update(body);
    }

    public void update(String body) {
        this.body = body;
        this.createdAt = Instant.now();
    }

    public String getCreatedAtLabel() {
        return TimeLabels.relative(createdAt);
    }

    public Long getStudentId() {
        return studentId;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
