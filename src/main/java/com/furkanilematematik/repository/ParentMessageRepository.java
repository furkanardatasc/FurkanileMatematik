package com.furkanilematematik.repository;

import com.furkanilematematik.domain.ParentMessage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParentMessageRepository extends JpaRepository<ParentMessage, Long> {

    @EntityGraph(attributePaths = "author")
    List<ParentMessage> findByTeacherIdAndStudentIdOrderByCreatedAtAsc(Long teacherId, Long studentId);
}
