package com.furkanilematematik.repository;

import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.QuestionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    // Öğretmen tarafı: bekleyenler en eskiden yeniye (sırayla cevaplansın), diğerleri son hareketten geriye

    @EntityGraph(attributePaths = {"student", "topic"})
    List<Question> findByTeacherIdAndStatusOrderByCreatedAtAsc(Long teacherId, QuestionStatus status);

    @EntityGraph(attributePaths = {"student", "topic"})
    List<Question> findByTeacherIdAndStatusOrderByUpdatedAtDesc(Long teacherId, QuestionStatus status);

    @EntityGraph(attributePaths = {"student", "topic"})
    List<Question> findByTeacherIdOrderByUpdatedAtDesc(Long teacherId);

    // Öğrenci tarafı

    @EntityGraph(attributePaths = {"teacher", "topic"})
    List<Question> findByStudentIdAndStatusOrderByUpdatedAtDesc(Long studentId, QuestionStatus status);

    @EntityGraph(attributePaths = {"teacher", "topic"})
    List<Question> findByStudentIdOrderByUpdatedAtDesc(Long studentId);

    /** Veli ekranındaki soru takibi. */
    @EntityGraph(attributePaths = {"teacher", "topic"})
    List<Question> findByStudentIdAndCreatedAtAfterOrderByCreatedAtDesc(Long studentId, Instant after);

    long countByStudentIdAndCreatedAtAfter(Long studentId, Instant after);

    /** Veli onayı gelince yapay zekaya gönderilecek, hiç incelenmemiş sorular. */
    List<Question> findByStudentIdAndAiStatusIsNullOrderByCreatedAtAsc(Long studentId);

    long countByTeacherIdAndStatus(Long teacherId, QuestionStatus status);

    long countByStudentIdAndStatus(Long studentId, QuestionStatus status);

    long countByTeacherIdAndStudentId(Long teacherId, Long studentId);

    long countByTeacherIdAndStudentIdAndStatus(Long teacherId, Long studentId, QuestionStatus status);

    /**
     * Soruyu siler. Cevaplar, benzer sorular, tekrar listesi ve testlerdeki maddeler veritabanında
     * ON DELETE CASCADE ile birlikte silinir; testin "hangi sorudan" bağı boşalır (SET NULL).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from questions where id = :id", nativeQuery = true)
    int deleteWithDependents(@Param("id") Long questionId);
}
