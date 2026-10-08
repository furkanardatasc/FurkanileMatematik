package com.furkanilematematik.repository;

import com.furkanilematematik.domain.PracticeTest;
import com.furkanilematematik.domain.PracticeTestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PracticeTestRepository extends JpaRepository<PracticeTest, Long> {

    List<PracticeTest> findTop10ByStudentIdOrderByCreatedAtDesc(Long studentId);

    /** Bir sorudan oluşturulan en son bitmiş "soruya özel test". */
    Optional<PracticeTest> findFirstBySourceQuestionIdAndStatusOrderByFinishedAtDesc(Long questionId, PracticeTestStatus status);

    /** Haftalık özet için. */
    List<PracticeTest> findByStudentIdAndStatusAndFinishedAtAfter(Long studentId, PracticeTestStatus status, Instant after);
}
