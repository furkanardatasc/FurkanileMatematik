package com.furkanilematematik.repository;

import com.furkanilematematik.domain.TeacherSubscriptionPayment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TeacherSubscriptionPaymentRepository extends JpaRepository<TeacherSubscriptionPayment, Long> {

    List<TeacherSubscriptionPayment> findByTeacherIdAndPeriodOrderByReportedAtDesc(Long teacherId, String period);

    List<TeacherSubscriptionPayment> findByTeacherIdOrderByReportedAtDesc(Long teacherId);

    List<TeacherSubscriptionPayment> findByPeriodOrderByReportedAtDesc(String period);

    @EntityGraph(attributePaths = "teacher")
    List<TeacherSubscriptionPayment> findByStatusOrderByReportedAtAsc(TeacherSubscriptionPayment.Status status);

    boolean existsByTeacherIdAndPeriodAndStatusIn(Long teacherId, String period,
                                                  Collection<TeacherSubscriptionPayment.Status> statuses);

    long countByStatus(TeacherSubscriptionPayment.Status status);
}
