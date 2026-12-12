package com.furkanilematematik.repository;

import com.furkanilematematik.domain.VideoLesson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface VideoLessonRepository extends JpaRepository<VideoLesson, Long> {

    Optional<VideoLesson> findByCodeAndEndedAtIsNull(String code);

    boolean existsByCodeAndEndedAtIsNull(String code);

    Optional<VideoLesson> findFirstByTeacherIdAndStudentIdAndEndedAtIsNullAndStartedAtAfterOrderByStartedAtDesc(
            Long teacherId, Long studentId, Instant after);

    @Query("""
            select v from VideoLesson v
            where (v.teacher.id = :userId or v.student.id = :userId)
              and v.endedAt is null and v.startedAt > :after
            order by v.startedAt desc""")
    List<VideoLesson> findActiveFor(@Param("userId") Long userId, @Param("after") Instant after);

    /** Unutulup bitirilmemiş eski dersleri kapatır (kodları yeniden kullanılabilsin). */
    @Modifying
    @Query("update VideoLesson v set v.endedAt = :now where v.endedAt is null and v.startedAt <= :before")
    int endStale(@Param("before") Instant before, @Param("now") Instant now);
}
