package com.furkanilematematik.repository;

import com.furkanilematematik.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByTeacherIdAndStudentIdOrderByPaidOnDescIdDesc(Long teacherId, Long studentId);

    long countByTeacherIdAndStatus(Long teacherId, Payment.Status status);

    long countByReportedByIdAndStatus(Long reportedById, Payment.Status status);
}
