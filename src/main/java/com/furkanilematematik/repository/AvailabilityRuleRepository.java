package com.furkanilematematik.repository;

import com.furkanilematematik.domain.AvailabilityRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AvailabilityRuleRepository extends JpaRepository<AvailabilityRule, Long> {

    List<AvailabilityRule> findByTeacherIdOrderByDayOfWeekAscStartTimeAsc(Long teacherId);
}
