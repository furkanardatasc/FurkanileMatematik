package com.furkanilematematik.repository;

import com.furkanilematematik.domain.GeneratedQuestion;
import com.furkanilematematik.domain.GeneratedQuestionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GeneratedQuestionRepository extends JpaRepository<GeneratedQuestion, Long> {

    @EntityGraph(attributePaths = {"sourceQuestion", "sourceQuestion.student", "topic"})
    List<GeneratedQuestion> findBySourceQuestionTeacherIdAndStatusOrderByIdAsc(Long teacherId, GeneratedQuestionStatus status);

    long countBySourceQuestionTeacherIdAndStatus(Long teacherId, GeneratedQuestionStatus status);

    void deleteBySourceQuestionIdAndStatus(Long questionId, GeneratedQuestionStatus status);
}
