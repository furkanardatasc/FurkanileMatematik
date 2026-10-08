package com.furkanilematematik.repository;

import com.furkanilematematik.domain.LessonChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LessonChangeRepository extends JpaRepository<LessonChange, Long> {

    List<LessonChange> findByWeeklyLessonIdInAndLessonDateBetween(Collection<Long> lessonIds, LocalDate from, LocalDate to);

    Optional<LessonChange> findByWeeklyLessonIdAndLessonDate(Long lessonId, LocalDate lessonDate);
}
