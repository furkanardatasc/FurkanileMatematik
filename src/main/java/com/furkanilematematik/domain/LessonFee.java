package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Öğretmenin bir öğrenci için ders başı ücreti. */
@Entity
@Table(name = "lesson_fees")
@IdClass(LessonFee.Key.class)
public class LessonFee {

    @Id
    @Column(name = "teacher_id")
    private Long teacherId;

    @Id
    @Column(name = "student_id")
    private Long studentId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LessonFee() {
    }

    public LessonFee(Long teacherId, Long studentId, BigDecimal amount) {
        this.teacherId = teacherId;
        this.studentId = studentId;
        setAmount(amount);
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
        this.updatedAt = Instant.now();
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Long getTeacherId() {
        return teacherId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public static class Key implements Serializable {
        private Long teacherId;
        private Long studentId;

        public Key() {
        }

        public Key(Long teacherId, Long studentId) {
            this.teacherId = teacherId;
            this.studentId = studentId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key other && Objects.equals(teacherId, other.teacherId)
                    && Objects.equals(studentId, other.studentId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(teacherId, studentId);
        }
    }
}
