package com.furkanilematematik.repository;

import com.furkanilematematik.domain.WeeklyLesson;
import com.furkanilematematik.domain.WeeklyLessonStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface WeeklyLessonRepository extends JpaRepository<WeeklyLesson, Long> {

    @EntityGraph(attributePaths = {"student", "teacher"})
    List<WeeklyLesson> findByTeacherIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(
            Long teacherId, Collection<WeeklyLessonStatus> statuses);

    @EntityGraph(attributePaths = {"student", "teacher"})
    List<WeeklyLesson> findByStudentIdAndStatusInOrderByDayOfWeekAscStartTimeAsc(
            Long studentId, Collection<WeeklyLessonStatus> statuses);

    long countByTeacherIdAndStatus(Long teacherId, WeeklyLessonStatus status);

    /** Yapılan dersleri kaydetmek için: aktif ve bitmiş haftalık dersler. */
    @EntityGraph(attributePaths = {"student", "teacher"})
    List<WeeklyLesson> findByStatusIn(Collection<WeeklyLessonStatus> statuses);

    @EntityGraph(attributePaths = {"student", "teacher"})
    List<WeeklyLesson> findByTeacherIdAndStatusIn(Long teacherId, Collection<WeeklyLessonStatus> statuses);

    @EntityGraph(attributePaths = {"student", "teacher"})
    List<WeeklyLesson> findByStudentIdAndStatusIn(Long studentId, Collection<WeeklyLessonStatus> statuses);
}
