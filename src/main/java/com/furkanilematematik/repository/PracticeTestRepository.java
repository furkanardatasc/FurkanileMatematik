package com.furkanilematematik.repository;

import com.furkanilematematik.domain.PracticeTest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PracticeTestRepository extends JpaRepository<PracticeTest, Long> {

    List<PracticeTest> findTop10ByStudentIdOrderByCreatedAtDesc(Long studentId);
}
