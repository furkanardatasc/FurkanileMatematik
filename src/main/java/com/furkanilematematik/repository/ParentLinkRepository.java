package com.furkanilematematik.repository;

import com.furkanilematematik.domain.ParentLink;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParentLinkRepository extends JpaRepository<ParentLink, Long> {

    boolean existsByParentIdAndStudentId(Long parentId, Long studentId);

    @EntityGraph(attributePaths = "student")
    List<ParentLink> findByParentIdOrderByStudentFullNameAsc(Long parentId);

    @EntityGraph(attributePaths = "parent")
    List<ParentLink> findByStudentIdOrderByCreatedAtAsc(Long studentId);

    @EntityGraph(attributePaths = {"parent", "student"})
    List<ParentLink> findAllByOrderByIdAsc();
}
