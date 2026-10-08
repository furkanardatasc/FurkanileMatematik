package com.furkanilematematik.repository;

import com.furkanilematematik.domain.LessonSession;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LessonSessionRepository extends JpaRepository<LessonSession, Long> {

    @Query("select s.lessonDate from LessonSession s where s.weeklyLesson.id = :lessonId")
    List<LocalDate> findLessonDates(@Param("lessonId") Long weeklyLessonId);

    List<LessonSession> findByTeacherIdAndStudentIdOrderByStartsAtDesc(Long teacherId, Long studentId);

    @EntityGraph(attributePaths = "teacher")
    List<LessonSession> findTop20ByStudentIdOrderByStartsAtDesc(Long studentId);

    /** Öğretmenin henüz not yazmadığı son dersler. */
    @EntityGraph(attributePaths = "student")
    List<LessonSession> findByTeacherIdAndNoteAddedAtIsNullAndStatusAndStartsAtAfterOrderByStartsAtDesc(
            Long teacherId, LessonSession.Status status, Instant after);

    @EntityGraph(attributePaths = "teacher")
    Optional<LessonSession> findFirstByStudentIdAndHomeworkIsNotNullOrderByStartsAtDesc(Long studentId);

    long countByStudentIdAndStatusAndStartsAtAfter(Long studentId, LessonSession.Status status, Instant after);

    /** Ücret girilmeden yapılmış derslere ücreti uygula. */
    @Modifying
    @Query("update LessonSession s set s.fee = :fee where s.teacher.id = :teacherId and s.student.id = :studentId and s.fee is null")
    int fillMissingFees(@Param("teacherId") Long teacherId, @Param("studentId") Long studentId, @Param("fee") BigDecimal fee);
}
