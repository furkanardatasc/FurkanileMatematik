package com.furkanilematematik.repository;

import com.furkanilematematik.domain.EmailCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface EmailCodeRepository extends JpaRepository<EmailCode, Long> {

    /** Kullanıcının bu amaçla aldığı en son kod (sadece en son kod geçerlidir). */
    Optional<EmailCode> findFirstByUserIdAndPurposeOrderByCreatedAtDescIdDesc(Long userId, EmailCode.Purpose purpose);

    long countByUserIdAndPurposeAndCreatedAtAfter(Long userId, EmailCode.Purpose purpose, Instant after);

    @Modifying
    @Query("delete from EmailCode c where c.createdAt < :before")
    int deleteCreatedBefore(@Param("before") Instant before);
}
