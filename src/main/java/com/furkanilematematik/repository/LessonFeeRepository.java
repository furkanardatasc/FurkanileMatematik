package com.furkanilematematik.repository;

import com.furkanilematematik.domain.LessonFee;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonFeeRepository extends JpaRepository<LessonFee, LessonFee.Key> {
}
