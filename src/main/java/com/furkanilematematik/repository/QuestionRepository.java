package com.furkanilematematik.repository;

import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.QuestionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
