package com.furkanilematematik.repository;

import com.furkanilematematik.domain.QuestionReply;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionReplyRepository extends JpaRepository<QuestionReply, Long> {

    boolean existsByQuestionIdAndAuthorId(Long questionId, Long authorId);
}
