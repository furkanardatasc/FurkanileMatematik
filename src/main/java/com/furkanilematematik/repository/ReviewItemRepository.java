package com.furkanilematematik.repository;

import com.furkanilematematik.domain.ReviewItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReviewItemRepository extends JpaRepository<ReviewItem, Long> {

    /** Öğrencinin bütün tekrar kartları, konu bilgileriyle birlikte. */
    @EntityGraph(attributePaths = {"question", "question.topic", "generatedQuestion", "generatedQuestion.topic",
            "generatedQuestion.sourceQuestion", "generatedQuestion.sourceQuestion.topic"})
    List<ReviewItem> findByStudentIdOrderByDueAtAsc(Long studentId);

    /** Bir soruya özel test: asıl soru ve onun onaylı benzer soruları. */
    @Query("""
            select r from ReviewItem r
            left join r.question q
            left join r.generatedQuestion g
            where r.student.id = :studentId and (q.id = :questionId or g.sourceQuestion.id = :questionId)
            order by r.id""")
    List<ReviewItem> findForQuestion(@Param("studentId") Long studentId, @Param("questionId") Long questionId);

    long countByStudentIdAndMasteredFalseAndDueAtLessThanEqual(Long studentId, Instant now);

    /** Günlük hatırlatma için: [öğrenci id, tekrar zamanı gelen soru sayısı] */
    @Query("select r.student.id, count(r) from ReviewItem r where r.mastered = false and r.dueAt <= :now group by r.student.id")
    List<Object[]> countDueByStudent(@Param("now") Instant now);

    boolean existsByStudentIdAndQuestionId(Long studentId, Long questionId);

    /** Veli ekranı: asıl sorunun tekrar kartı. */
    Optional<ReviewItem> findByStudentIdAndQuestionId(Long studentId, Long questionId);

    /** Veli ekranı: soruya ait onaylı benzer soruların tekrar kartları. */
    List<ReviewItem> findByStudentIdAndGeneratedQuestionSourceQuestionId(Long studentId, Long questionId);

    boolean existsByStudentIdAndGeneratedQuestionId(Long studentId, Long generatedQuestionId);
}
