package com.furkanilematematik.repository;

import com.furkanilematematik.domain.SharedFile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SharedFileRepository extends JpaRepository<SharedFile, Long> {

    @EntityGraph(attributePaths = {"recipients"})
    List<SharedFile> findByTeacherIdOrderByCreatedAtDesc(Long teacherId);

    @EntityGraph(attributePaths = {"teacher"})
    @Query("select f from SharedFile f join f.recipients r where r.id = :studentId order by f.createdAt desc")
    List<SharedFile> findForStudent(@Param("studentId") Long studentId);
}
